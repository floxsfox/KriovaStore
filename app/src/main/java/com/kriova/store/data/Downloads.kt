package com.kriova.store.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.kriova.store.core.ApkFile
import com.kriova.store.core.Bundles
import com.kriova.store.core.Http
import com.kriova.store.core.Release
import com.kriova.store.core.SourceId
import com.kriova.store.core.StoreApp
import com.kriova.store.install.ApkInstaller
import com.kriova.store.install.InstallReceiver
import com.kriova.store.scan.ScanReport
import com.kriova.store.scan.SecurityScanner
import com.kriova.store.scan.Level
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job as CoroutineJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

enum class Stage { DOWNLOADING, SCANNING, REVIEW, INSTALLING, CONFIRM, DONE, FAILED }

data class Task(
    val app: StoreApp,
    val stage: Stage,
    val progress: Float = -1f,
    val report: ScanReport? = null,
    val message: String = "",
    /** Hanya pindai berkas dari penyimpanan, tidak untuk dipasang otomatis. */
    val scanOnly: Boolean = false,
) {
    val active: Boolean get() = stage == Stage.DOWNLOADING || stage == Stage.SCANNING || stage == Stage.INSTALLING
}

class Downloads(
    private val context: Context,
    private val prefs: Prefs,
    private val installed: Installed,
    private val scope: CoroutineScope,
) : InstallReceiver.Listener {

    private val _tasks = MutableStateFlow<Map<String, Task>>(emptyMap())
    val tasks = _tasks.asStateFlow()

    /** Kunci tugas yang lembar hasil pindainya harus ditampilkan. */
    private val _review = MutableStateFlow<String?>(null)
    val review = _review.asStateFlow()

    private val jobs = ConcurrentHashMap<String, CoroutineJob>()
    private val files = ConcurrentHashMap<String, List<File>>()
    private val confirms = ConcurrentHashMap<String, Intent>()
    private val releases = ConcurrentHashMap<String, String>()
    private val root = File(context.cacheDir, "apk")

    private fun folder(key: String) = File(root, key.hashCode().toUInt().toString(16))

    private fun put(key: String, change: (Task) -> Task) = _tasks.update { map ->
        val old = map[key] ?: return@update map
        map + (key to change(old))
    }

    fun install(app: StoreApp, release: Release, file: ApkFile, headers: Map<String, String> = emptyMap()) {
        val key = app.key
        if (_tasks.value[key]?.active == true) return
        _tasks.update { it + (key to Task(app, Stage.DOWNLOADING)) }
        releases[key] = release.version
        DownloadService.start(context)
        jobs[key] = scope.launch(Dispatchers.IO) {
            try {
                val dir = folder(key).apply {
                    deleteRecursively()
                    mkdirs()
                }
                val target = File(dir, Bundles.safeName(file.name))
                val connection = Http.open(file.url, headers)
                val scopeContext = coroutineContext
                val sha = try {
                    val total = connection.contentLengthLong.takeIf { it > 0 } ?: file.size.takeIf { it > 0 } ?: -1L
                    var lastPercent = -1
                    connection.inputStream.use { input ->
                        Http.save(input, target, connection.contentLengthLong) { done, _ ->
                            scopeContext.ensureActive()
                            if (total > 0) {
                                val percent = (done * 100 / total).toInt()
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    put(key) { it.copy(progress = (done.toFloat() / total).coerceIn(0f, 1f)) }
                                }
                            }
                        }
                    }
                } finally {
                    connection.disconnect()
                }
                check(key, app, target, sha, file, scanOnly = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(key, e.message ?: "Unduhan gagal")
            }
        }
    }

    /** Pindai APK yang dipilih pengguna dari penyimpanan. */
    fun scanFile(uri: Uri, displayName: String) {
        val app = StoreApp(key = "file:$displayName", source = SourceId.WEB, name = displayName)
        val key = app.key
        if (_tasks.value[key]?.active == true) return
        _tasks.update { it + (key to Task(app, Stage.SCANNING, scanOnly = true)) }
        _review.value = key
        DownloadService.start(context)
        jobs[key] = scope.launch(Dispatchers.IO) {
            try {
                val dir = folder(key).apply {
                    deleteRecursively()
                    mkdirs()
                }
                val target = File(dir, Bundles.safeName(displayName))
                val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Berkas tidak bisa dibuka")
                val sha = input.use { Http.save(it, target, -1) }
                check(key, app, target, sha, null, scanOnly = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(key, e.message ?: "Pemindaian gagal")
            }
        }
    }

    private fun check(key: String, app: StoreApp, target: File, sha: String, expected: ApkFile?, scanOnly: Boolean) {
        put(key) { it.copy(stage = Stage.SCANNING, progress = -1f) }
        val bundle = Bundles.unpack(target, File(target.parentFile, "parts"), Build.SUPPORTED_ABIS.toList())
        var report = SecurityScanner(context).scan(
            apks = bundle.apks,
            sha256 = sha,
            expected = expected,
            // nama paket hanya dijanjikan oleh repo; untuk sumber lain baru diketahui dari APK
            expectedPackage = app.packageName.takeIf { app.source == SourceId.FDROID || app.source == SourceId.REPO },
            isGame = app.isGame,
            virusTotalKey = prefs.value.virusTotalKey,
        )
        if (bundle.hasObb) {
            report = report.copy(findings = report.findings + com.kriova.store.scan.Finding(1, "Data OBB tidak ikut dipasang", "Game mungkin meminta unduhan data tambahan."))
        }
        files[key] = bundle.apks
        if (!scanOnly && report.level == Level.SAFE) {
            put(key) { it.copy(report = report) }
            commit(key)
        } else {
            put(key) { it.copy(stage = Stage.REVIEW, report = report) }
            _review.value = key
        }
    }

    fun showReport(key: String) {
        _review.value = key
    }

    fun closeReport() {
        _review.value = null
    }

    /** Lanjutkan pemasangan setelah pengguna membaca hasil pindai. */
    fun approve(key: String) {
        val report = _tasks.value[key]?.report ?: return
        if (report.blocked) return
        _review.value = null
        jobs[key] = scope.launch(Dispatchers.IO) { commit(key) }
    }

    private fun commit(key: String) {
        val apks = files[key]?.takeIf { list -> list.all { it.exists() } } ?: return fail(key, "Berkas sudah hilang. Unduh ulang.")
        put(key) { it.copy(stage = Stage.INSTALLING, progress = -1f) }
        if (!context.packageManager.canRequestPackageInstalls()) {
            put(key) { it.copy(stage = Stage.REVIEW, message = "Izinkan Kriova Store memasang aplikasi, lalu tekan Pasang lagi.") }
            _review.value = key
            return
        }
        try {
            ApkInstaller.install(context, apks, key)
        } catch (e: Exception) {
            fail(key, e.message ?: "Pemasangan gagal")
        }
    }

    override fun onConfirmNeeded(key: String, confirm: Intent) {
        confirms[key] = confirm
        put(key) { it.copy(stage = Stage.CONFIRM) }
        openConfirm(key)
    }

    /** Buka lagi dialog konfirmasi sistem (mis. bila aplikasi tadi di latar belakang). */
    fun openConfirm(key: String) {
        confirms[key]?.let { runCatching { context.startActivity(Intent(it)) } }
    }

    override fun onFinished(key: String, success: Boolean, message: String) {
        val task = _tasks.value[key] ?: return
        confirms.remove(key)
        if (success) {
            val report = task.report
            if (report?.packageName != null && !task.scanOnly && report.packageName != context.packageName) {
                installed.save(task.app, report.packageName, releases[key].orEmpty().ifBlank { report.versionName })
            }
            folder(key).deleteRecursively()
            files.remove(key)
            put(key) { it.copy(stage = Stage.DONE, message = message) }
            installed.changed()
        } else {
            fail(key, message)
        }
    }

    private fun fail(key: String, message: String) {
        put(key) { it.copy(stage = Stage.FAILED, message = message) }
    }

    fun cancel(key: String) {
        jobs.remove(key)?.cancel()
        confirms.remove(key)
        files.remove(key)
        folder(key).deleteRecursively()
        if (_review.value == key) _review.value = null
        _tasks.update { it - key }
    }

    /** Sisa unduhan lama tidak dipakai lagi setelah aplikasi dimulai ulang. */
    fun cleanUp() {
        root.deleteRecursively()
    }
}
