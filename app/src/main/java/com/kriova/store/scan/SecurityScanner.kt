package com.kriova.store.scan

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import com.kriova.store.core.ApkFile
import com.kriova.store.core.Http
import com.kriova.store.core.HttpError
import com.kriova.store.core.at
import com.kriova.store.core.hex
import com.kriova.store.core.long
import com.kriova.store.core.parseJson
import java.io.File
import java.security.MessageDigest

enum class Level { SAFE, CAUTION, DANGER }

data class Finding(val level: Int, val title: String, val detail: String)

data class ScanReport(
    val findings: List<Finding>,
    val sha256: String,
    val packageName: String? = null,
    val versionName: String = "",
    val versionCode: Long = 0,
    val signer: String = "",
    /** true: berkas tidak boleh dipasang sama sekali (rusak atau tidak sesuai sumber). */
    val blocked: Boolean = false,
) {
    val level: Level
        get() = when (findings.maxOfOrNull { it.level } ?: 0) {
            2 -> Level.DANGER
            1 -> Level.CAUTION
            else -> Level.SAFE
        }
}

fun sha256Of(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            digest.update(buf, 0, n)
        }
    }
    return digest.digest().hex()
}

@Suppress("DEPRECATION")
fun signersOf(info: PackageInfo?): List<String> {
    val signing = info?.signingInfo ?: return emptyList()
    val certs = if (signing.hasMultipleSigners()) signing.apkContentsSigners else signing.signingCertificateHistory
    return certs?.map { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).hex() }.orEmpty()
}

/**
 * Pemeriksaan sebelum memasang: keaslian berkas, tanda tangan, izin, isi (Rust), dan VirusTotal bila ada kunci.
 */
class SecurityScanner(private val context: Context) {

    @Suppress("DEPRECATION")
    fun scan(
        apks: List<File>,
        sha256: String,
        expected: ApkFile?,
        expectedPackage: String?,
        isGame: Boolean,
        virusTotalKey: String,
    ): ScanReport {
        val out = ArrayList<Finding>()
        var blocked = false
        fun block(title: String, detail: String) {
            out += Finding(2, title, detail)
            blocked = true
        }

        val promised = expected?.sha256
        when {
            promised == null -> out += Finding(0, "Sumber tidak memberi sidik jari", "Keutuhan unduhan tidak bisa dicocokkan.")
            promised.equals(sha256, true) -> out += Finding(0, "Berkas utuh", "SHA-256 sama dengan yang dicatat sumber.")
            else -> block("Berkas tidak sesuai sumber", "SHA-256 berbeda. Unduhan rusak atau sudah diubah di jalan.")
        }

        val pm = context.packageManager
        val flags = PackageManager.GET_PERMISSIONS or PackageManager.GET_SIGNING_CERTIFICATES or
            PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS
        val info = pm.getPackageArchiveInfo(apks.first().absolutePath, flags)
        var signer = ""
        var packageName: String? = null
        var versionName = ""
        var versionCode = 0L

        if (info == null) {
            block("APK tidak bisa dibaca", "Android tidak mengenali berkas ini sebagai aplikasi.")
        } else {
            packageName = info.packageName
            versionName = info.versionName.orEmpty()
            versionCode = info.longVersionCode
            val signers = signersOf(info)
            signer = signers.firstOrNull().orEmpty()

            if (expectedPackage != null && info.packageName != expectedPackage) {
                block("Nama paket berbeda", "Dijanjikan $expectedPackage, isinya ${info.packageName}.")
            }
            if (signers.isEmpty()) {
                out += Finding(1, "Tanda tangan tidak terbaca", "Android tidak memberi data penanda tangan untuk berkas ini.")
            } else if (!expected?.signers.isNullOrEmpty() && expected!!.signers.none { it in signers }) {
                block("Penanda tangan berbeda", "Sertifikatnya bukan yang dicatat repo. Jangan dipasang.")
            }

            val installed = runCatching { pm.getPackageInfo(info.packageName, PackageManager.GET_SIGNING_CERTIFICATES) }.getOrNull()
            if (installed != null) {
                val old = signersOf(installed)
                if (old.isNotEmpty() && signers.isNotEmpty() && old.none { it in signers }) {
                    out += Finding(
                        2, "Beda pembuat dengan yang terpasang",
                        "Aplikasi dengan nama paket ini sudah ada, tapi ditandatangani kunci lain. Bisa tiruan, bisa juga versi dari sumber lain.",
                    )
                }
                if (installed.longVersionCode > info.longVersionCode) {
                    out += Finding(1, "Lebih lama dari yang terpasang", "Android akan menolak menurunkan versi.")
                }
            }
            permissionFindings(info, isGame, out)

            val app = info.applicationInfo
            if (app != null) {
                if (app.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
                    out += Finding(1, "Versi debug", "Data aplikasi lebih mudah diintip. Rilis resmi biasanya tidak begini.")
                }
                if (app.targetSdkVersion < 29) {
                    out += Finding(1, "Dibuat untuk Android lama", "Target API ${app.targetSdkVersion}, sehingga lolos dari pembatasan privasi terbaru.")
                }
            }
        }

        for (apk in apks) {
            val report = NativeScanner.scanOrNull(apk.absolutePath)
            if (report == null) {
                out += Finding(1, "Pemindai isi tidak tersedia", "Pustaka pemindai tidak ada di versi Kriova Store ini.")
                break
            }
            report.lineSequence().filter { it.isNotBlank() }.forEach { line ->
                val parts = line.split('|', limit = 3)
                if (parts.size == 3) {
                    // split APK tidak membawa kode; jangan dilaporkan sebagai temuan
                    val splitNoise = apk != apks.first() && parts[1] == "Tidak ada kode Java/Kotlin"
                    val finding = Finding(parts[0].toIntOrNull() ?: 1, parts[1], parts[2])
                    if (!splitNoise && out.none { it.title == finding.title }) out += finding
                }
            }
        }

        if (virusTotalKey.isNotBlank()) out += virusTotal(sha256, virusTotalKey)

        return ScanReport(
            findings = out.sortedByDescending { it.level },
            sha256 = sha256,
            packageName = packageName,
            versionName = versionName,
            versionCode = versionCode,
            signer = signer,
            blocked = blocked,
        )
    }

    private fun permissionFindings(info: PackageInfo, isGame: Boolean, out: MutableList<Finding>) {
        val asked = info.requestedPermissions?.toSet().orEmpty()
        fun has(name: String) = "android.permission.$name" in asked
        val accessibility = info.services?.any { it.permission == "android.permission.BIND_ACCESSIBILITY_SERVICE" } == true
        val notifications = info.services?.any { it.permission == "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE" } == true
        val deviceAdmin = info.receivers?.any { it.permission == "android.permission.BIND_DEVICE_ADMIN" } == true
        val sms = has("RECEIVE_SMS") || has("READ_SMS") || has("SEND_SMS")
        val overlay = has("SYSTEM_ALERT_WINDOW")

        if (accessibility && sms && overlay) {
            out += Finding(2, "Kombinasi izin pencuri", "Aksesibilitas, SMS, dan tampil di atas aplikasi lain sekaligus. Pola ini khas pencuri akun bank.")
        } else if (isGame && (accessibility || sms || deviceAdmin)) {
            out += Finding(2, "Game meminta kendali berlebihan", "Game tidak butuh aksesibilitas, SMS, atau admin perangkat.")
        }
        if (accessibility) out += Finding(1, "Layanan aksesibilitas", "Bisa membaca layar dan menekan tombol atas namamu.")
        if (deviceAdmin) out += Finding(1, "Admin perangkat", "Bisa mengunci layar atau mempersulit penghapusan.")
        if (notifications) out += Finding(1, "Membaca notifikasi", "Termasuk kode OTP yang muncul di notifikasi.")
        if (sms) out += Finding(1, "Akses SMS", "Bisa membaca atau mengirim pesan.")
        if (has("REQUEST_INSTALL_PACKAGES")) out += Finding(1, "Bisa memasang aplikasi lain", "Wajar untuk toko atau pengelola berkas, aneh untuk yang lain.")

        val sensitive = listOfNotNull(
            "kamera".takeIf { has("CAMERA") },
            "mikrofon".takeIf { has("RECORD_AUDIO") },
            "lokasi".takeIf { has("ACCESS_FINE_LOCATION") || has("ACCESS_COARSE_LOCATION") },
            "kontak".takeIf { has("READ_CONTACTS") },
            "riwayat panggilan".takeIf { has("READ_CALL_LOG") },
            "semua berkas".takeIf { has("MANAGE_EXTERNAL_STORAGE") },
            "tampil di atas aplikasi".takeIf { overlay },
        )
        if (sensitive.isNotEmpty()) out += Finding(0, "Izin sensitif", sensitive.joinToString(", "))
    }

    private fun virusTotal(sha256: String, key: String): Finding =
        try {
            val json = parseJson(Http.text("https://www.virustotal.com/api/v3/files/$sha256", mapOf("x-apikey" to key)))
            val bad = json.at("data", "attributes", "last_analysis_stats", "malicious").long()
            val odd = json.at("data", "attributes", "last_analysis_stats", "suspicious").long()
            when {
                bad >= 4 -> Finding(2, "VirusTotal: berbahaya", "$bad mesin antivirus menandai berkas ini.")
                bad + odd > 0 -> Finding(1, "VirusTotal: ada peringatan", "${bad + odd} mesin menandai. Bisa salah deteksi.")
                else -> Finding(0, "VirusTotal: tidak ada deteksi", "Tidak ada mesin yang menandai berkas ini.")
            }
        } catch (e: HttpError) {
            if (e.code == 404) {
                Finding(0, "VirusTotal belum mengenal berkas ini", "Belum pernah ada yang mengunggahnya.")
            } else {
                Finding(0, "VirusTotal gagal", e.message.orEmpty())
            }
        } catch (e: Exception) {
            Finding(0, "VirusTotal gagal", e.message.orEmpty())
        }
}
