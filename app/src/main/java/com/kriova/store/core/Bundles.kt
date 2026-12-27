package com.kriova.store.core

import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/** Membuka .apks / .xapk / .apkm / .zip menjadi daftar APK yang perlu dipasang (APK utama paling depan). */
object Bundles {
    private const val MAX_PART = 2L * 1024 * 1024 * 1024
    private val abiTokens = mapOf("arm64_v8a" to "arm64-v8a", "armeabi_v7a" to "armeabi-v7a", "x86_64" to "x86_64", "x86" to "x86")

    class Result(val apks: List<File>, val hasObb: Boolean)

    fun unpack(file: File, outDir: File, abis: List<String>): Result {
        ZipFile(file).use { zip ->
            // APK biasa punya manifest di akar
            if (zip.getEntry("AndroidManifest.xml") != null) return Result(listOf(file), false)
            val entries = zip.entries().asSequence().filter { !it.isDirectory }.toList()
            val apks = entries.filter { it.name.endsWith(".apk", true) }
            if (apks.isEmpty()) throw IOException("Tidak ada APK di dalam berkas ini")

            fun baseName(n: String) = n.substringAfterLast('/').lowercase()
            fun isSplit(n: String) = baseName(n).let { it.startsWith("config.") || it.startsWith("split_") }

            val main = apks.filter { !isSplit(it.name) }.let { mains ->
                mains.firstOrNull { baseName(it.name) == "base.apk" } ?: mains.maxByOrNull { it.size }
            } ?: throw IOException("APK utama tidak ditemukan")

            val splits = apks.filter { isSplit(it.name) }.filter { e ->
                val n = baseName(e.name)
                val abi = abiTokens.entries.firstOrNull { n.contains(it.key) }?.value
                abi == null || abi in abis
            }

            outDir.deleteRecursively()
            outDir.mkdirs()
            val out = (listOf(main) + splits).mapIndexed { i, entry ->
                // nama buatan sendiri: nama dari dalam zip tidak pernah dipakai sebagai jalur
                val target = File(outDir, "part$i.apk")
                zip.getInputStream(entry).use { input -> Http.save(input, target, -1, MAX_PART) }
                target
            }
            return Result(out, entries.any { it.name.endsWith(".obb", true) })
        }
    }

    fun safeName(name: String): String {
        val clean = name.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.', '_')
        return clean.takeLast(80).ifBlank { "unduhan.apk" }
    }
}
