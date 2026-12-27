package com.kriova.store.data

import android.content.Context
import android.os.Build
import android.util.JsonReader
import com.kriova.store.core.Curated
import com.kriova.store.core.FdroidRepo
import com.kriova.store.core.Http
import com.kriova.store.core.Itch
import com.kriova.store.core.RepoConfig
import com.kriova.store.core.StoreApp
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class CatalogState(
    /** Semua aplikasi dari repo F-Droid yang aktif, tanpa paket ganda. */
    val repoApps: List<StoreApp> = emptyList(),
    val itch: Map<Itch.Feed, List<StoreApp>> = emptyMap(),
    /** Teks kemajuan saat memperbarui, null bila diam. */
    val busy: String? = null,
    val problems: List<String> = emptyList(),
)

class Catalog(private val context: Context, private val prefs: Prefs, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(CatalogState())
    val state = _state.asStateFlow()

    private val dir = File(context.filesDir, "catalog").apply { mkdirs() }
    private val perRepo = ConcurrentHashMap<String, List<StoreApp>>()
    private val known = ConcurrentHashMap<String, StoreApp>()
    private val lock = Mutex()

    init {
        remember(Curated.apps + Curated.games)
        scope.launch(Dispatchers.IO) {
            for (repo in prefs.value.repos.filter { it.enabled }) {
                CatalogCache.read(cacheFile(repo))?.let { perRepo[repo.id] = it.apps }
            }
            publish()
            refresh(force = false)
        }
    }

    private fun cacheFile(repo: RepoConfig) = File(dir, "${repo.id}.bin")

    /** Simpan aplikasi hasil pencarian supaya halaman detail bisa menemukannya lewat kunci. */
    fun remember(apps: List<StoreApp>) = apps.forEach { known[it.key] = it }

    fun find(key: String): StoreApp? = known[key]

    private fun publish() {
        val enabled = prefs.value.repos.filter { it.enabled }
        // repo resmi didahulukan bila paket yang sama ada di beberapa repo
        val merged = enabled.flatMap { perRepo[it.id].orEmpty() }.distinctBy { it.packageName }
        enabled.forEach { repo -> remember(perRepo[repo.id].orEmpty()) }
        _state.update { it.copy(repoApps = merged) }
    }

    fun refresh(force: Boolean) {
        scope.launch(Dispatchers.IO) {
            lock.withLock {
                val problems = ArrayList<String>()
                publish()
                if (prefs.value.itch) loadItch(problems)
                for (repo in prefs.value.repos.filter { it.enabled }) {
                    try {
                        refreshRepo(repo, force)
                    } catch (e: Exception) {
                        problems += "${repo.name}: ${e.message ?: e.javaClass.simpleName}"
                    }
                    publish()
                }
                _state.update { it.copy(busy = null, problems = problems) }
            }
        }
    }

    private fun loadItch(problems: MutableList<String>) {
        _state.update { it.copy(busy = "Memuat itch.io") }
        for (feed in Itch.Feed.entries) {
            try {
                val games = Itch.load(feed)
                remember(games)
                _state.update { it.copy(itch = it.itch + (feed to games)) }
            } catch (e: Exception) {
                problems += "itch.io: ${e.message}"
                break
            }
        }
    }

    private fun refreshRepo(repo: RepoConfig, force: Boolean) {
        val cache = cacheFile(repo)
        val fresh = cache.exists() && System.currentTimeMillis() - cache.lastModified() < 12 * 3600_000L
        if (!force && fresh && perRepo.containsKey(repo.id)) return

        _state.update { it.copy(busy = "Memeriksa ${repo.name}") }
        val jar = File(context.cacheDir, "${repo.id}-entry.jar")
        val index = File(context.cacheDir, "${repo.id}-index.json")
        try {
            val c = Http.open(repo.url + "/entry.jar")
            try {
                c.inputStream.use { Http.save(it, jar, -1, 4L * 1024 * 1024) }
            } finally {
                c.disconnect()
            }
            val info = FdroidRepo.readEntry(jar, repo.fingerprint)
            if (repo.fingerprint.isBlank()) prefs.pin(repo.id, info.fingerprint)

            val old = CatalogCache.read(cache)
            if (old != null && old.timestamp == info.timestamp) {
                perRepo[repo.id] = old.apps
                cache.setLastModified(System.currentTimeMillis())
                return
            }
            // indeks lama yang diputar ulang oleh cermin nakal tidak diterima
            if (old != null && info.timestamp < old.timestamp) throw SecurityException("Indeks lebih lama dari yang sudah ada. Ditolak.")

            val download = Http.open(repo.url + info.indexPath)
            val sha = try {
                download.inputStream.use { input ->
                    var shown = 0L
                    Http.save(input, index, -1, 300L * 1024 * 1024) { done, _ ->
                        if (done - shown > 2L * 1024 * 1024) {
                            shown = done
                            val total = if (info.size > 0) " dari %.0f MB".format(info.size / 1048576.0) else ""
                            _state.update { it.copy(busy = "Mengunduh katalog ${repo.name}: %.0f MB".format(done / 1048576.0) + total) }
                        }
                    }
                }
            } finally {
                download.disconnect()
            }
            if (!sha.equals(info.sha256, true)) throw SecurityException("Hash indeks tidak cocok. Ditolak.")

            _state.update { it.copy(busy = "Menyusun katalog ${repo.name}") }
            val apps = JsonReader(index.bufferedReader()).use {
                FdroidRepo.parseIndex(it, repo, Build.SUPPORTED_ABIS.toList(), Build.VERSION.SDK_INT)
            }
            perRepo[repo.id] = apps
            CatalogCache.write(cache, info.timestamp, apps)
        } finally {
            jar.delete()
            index.delete()
        }
    }

    fun forget(repoId: String) {
        perRepo.remove(repoId)
        File(dir, "$repoId.bin").delete()
        publish()
    }
}
