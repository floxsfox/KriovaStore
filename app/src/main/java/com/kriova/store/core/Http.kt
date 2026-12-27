package com.kriova.store.core

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class HttpError(val code: Int, message: String) : IOException(message)

object Http {
    const val USER_AGENT = "KriovaStore/1.0 (+open source Android app store)"
    private const val MAX_REDIRECTS = 8

    /**
     * Buka GET dan ikuti pengalihan sendiri. Header sensitif (token, cookie) hanya dikirim ke host asal,
     * tidak ikut ke host tujuan pengalihan. Hanya https.
     */
    fun open(url: String, headers: Map<String, String> = emptyMap()): HttpURLConnection {
        var current = URL(url)
        val origin = current.host
        repeat(MAX_REDIRECTS) {
            if (current.protocol != "https") throw IOException("Ditolak: tautan tidak memakai https")
            val c = current.openConnection() as HttpURLConnection
            c.connectTimeout = 20_000
            c.readTimeout = 45_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", headers["User-Agent"] ?: USER_AGENT)
            val sameHost = current.host == origin
            for ((k, v) in headers) {
                val secret = k.equals("Authorization", true) || k.equals("Cookie", true) || k.equals("x-apikey", true)
                if (v.isNotBlank() && (sameHost || !secret)) c.setRequestProperty(k, v)
            }
            val code = c.responseCode
            if (code in 300..399) {
                val location = c.getHeaderField("Location") ?: throw HttpError(code, "Pengalihan tanpa tujuan")
                c.disconnect()
                current = URL(current, location)
                return@repeat
            }
            if (code !in 200..299) {
                val limited = code == 429 || (code == 403 && c.getHeaderField("X-RateLimit-Remaining") == "0")
                c.disconnect()
                throw HttpError(code, if (limited) "Batas permintaan ${current.host} habis. Coba lagi nanti atau isi token di Setelan." else "${current.host} menjawab $code")
            }
            return c
        }
        throw IOException("Terlalu banyak pengalihan")
    }

    fun text(url: String, headers: Map<String, String> = emptyMap(), maxBytes: Int = 8 * 1024 * 1024): String {
        val c = open(url, headers)
        try {
            c.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > maxBytes) throw IOException("Jawaban terlalu besar")
                }
                return out.toString("UTF-8")
            }
        } finally {
            c.disconnect()
        }
    }

    /** Simpan ke berkas sambil menghitung SHA-256. [progress] menerima (terunduh, total atau -1). */
    fun save(input: InputStream, target: File, total: Long, maxBytes: Long = 4L * 1024 * 1024 * 1024, progress: (Long, Long) -> Unit = { _, _ -> }): String {
        val digest = MessageDigest.getInstance("SHA-256")
        target.parentFile?.mkdirs()
        target.outputStream().use { out ->
            val buf = ByteArray(64 * 1024)
            var done = 0L
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                digest.update(buf, 0, n)
                done += n
                if (done > maxBytes) throw IOException("Berkas melebihi batas ukuran")
                progress(done, total)
            }
            if (total > 0 && done < total) throw IOException("Unduhan terputus")
        }
        return digest.digest().hex()
    }
}

fun ByteArray.hex(): String = joinToString("") { "%02x".format(it) }
