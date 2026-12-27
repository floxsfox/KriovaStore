package com.kriova.store.data

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.kriova.store.BuildConfig
import com.kriova.store.core.Forges
import com.kriova.store.core.Release
import com.kriova.store.core.Rules
import com.kriova.store.core.SourceId
import com.kriova.store.core.StoreApp
import com.kriova.store.scan.signersOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Catatan aplikasi yang dipasang lewat Kriova. */
data class Record(
    val key: String,
    val packageName: String,
    val version: String,
    val name: String,
    val iconUrl: String,
    val source: SourceId,
    val isGame: Boolean,
)

data class Update(val app: StoreApp, val release: Release, val installedVersion: String)

class Installed(private val context: Context) {
    private val p = context.getSharedPreferences("kriova_installed", Context.MODE_PRIVATE)

    /** Bertambah setiap ada perubahan pemasangan, supaya layar menghitung ulang statusnya. */
    private val _tick = MutableStateFlow(0)
    val tick = _tick.asStateFlow()

    private val _records = MutableStateFlow(read())
    val records = _records.asStateFlow()

    private val _forgeUpdates = MutableStateFlow<List<Update>>(emptyList())
    val forgeUpdates = _forgeUpdates.asStateFlow()

    fun changed() = _tick.update { it + 1 }

    @Suppress("DEPRECATION")
    fun info(packageName: String?): PackageInfo? =
        packageName?.let { runCatching { context.packageManager.getPackageInfo(it, PackageManager.GET_SIGNING_CERTIFICATES) }.getOrNull() }

    fun recordFor(key: String): Record? = records.value.firstOrNull { it.key == key }

    fun packageFor(app: StoreApp): String? = app.packageName ?: recordFor(app.key)?.packageName

    private fun read(): List<Record> = p.all.values.mapNotNull { value ->
        val f = (value as? String)?.split('\t') ?: return@mapNotNull null
        if (f.size < 7) null else runCatching {
            Record(f[0], f[1], f[2], f[3], f[4], SourceId.valueOf(f[5]), f[6] == "1")
        }.getOrNull()
    }.sortedBy { it.name.lowercase() }

    fun save(app: StoreApp, packageName: String, version: String) {
        fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ')
        val line = listOf(app.key, packageName, version, app.name, app.iconUrl.orEmpty(), app.source.name, if (app.isGame) "1" else "0")
            .joinToString("\t", transform = ::clean)
        p.edit().putString(app.key, line).apply()
        _records.value = read()
        _forgeUpdates.update { list -> list.filter { it.app.key != app.key } }
        changed()
    }

    /** Buang catatan aplikasi yang sudah dicopot. */
    fun prune() {
        val gone = records.value.filter { info(it.packageName) == null }
        if (gone.isNotEmpty()) {
            p.edit().apply { gone.forEach { remove(it.key) } }.apply()
            _records.value = read()
        }
        changed()
    }

    /**
     * Pembaruan dari repo F-Droid: versionCode lebih tinggi DAN penanda tangannya sama dengan yang terpasang,
     * karena Android menolak selain itu.
     */
    fun repoUpdates(apps: List<StoreApp>): List<Update> {
        val mine = installedPackages()
        return apps.mapNotNull { app ->
            val pkg = app.packageName ?: return@mapNotNull null
            val release = app.release ?: return@mapNotNull null
            val code = mine[pkg] ?: return@mapNotNull null
            if (release.versionCode <= code) return@mapNotNull null
            val installed = info(pkg) ?: return@mapNotNull null
            val signers = release.files.first().signers
            if (signers.isNotEmpty() && signersOf(installed).none { it in signers }) return@mapNotNull null
            Update(app, release, installed.versionName.orEmpty())
        }
    }

    @Suppress("DEPRECATION")
    private fun installedPackages(): Map<String, Long> =
        context.packageManager.getInstalledPackages(0).associate { it.packageName to it.longVersionCode }

    /** Tanya rilis terbaru untuk aplikasi GitHub / GitLab / Codeberg yang dipasang lewat Kriova. */
    fun checkForges(catalog: Catalog, githubToken: String) {
        prune()
        val found = ArrayList<Update>()
        for (r in records.value) {
            if (r.source != SourceId.GITHUB && r.source != SourceId.GITLAB && r.source != SourceId.CODEBERG) continue
            val path = r.key.substringAfter(':')
            val release = runCatching { Forges.latestRelease(r.source, path, githubToken) }.getOrNull() ?: continue
            if (Rules.compareVersions(release.version, r.version) <= 0 || Rules.pickFile(release.files, Build.SUPPORTED_ABIS.toList()) == null) continue
            val app = catalog.find(r.key) ?: StoreApp(
                key = r.key, source = r.source, name = r.name, iconUrl = r.iconUrl.ifBlank { null },
                isGame = r.isGame, packageName = r.packageName,
            )
            found += Update(app, release, r.version)
        }
        selfUpdate(githubToken)?.let(found::add)
        _forgeUpdates.value = found
    }

    /** Pembaruan Kriova Store sendiri, dari Releases repo tempat APK ini dibangun. */
    private fun selfUpdate(token: String): Update? {
        if (BuildConfig.REPO.isBlank()) return null
        val release = runCatching { Forges.latestRelease(SourceId.GITHUB, BuildConfig.REPO, token) }.getOrNull() ?: return null
        if (Rules.compareVersions(release.version, BuildConfig.VERSION_NAME) <= 0) return null
        val app = StoreApp(
            key = "github:${BuildConfig.REPO}", source = SourceId.GITHUB, name = "Kriova Store",
            packageName = context.packageName, pageUrl = "https://github.com/${BuildConfig.REPO}",
        )
        return Update(app, release, BuildConfig.VERSION_NAME)
    }
}
