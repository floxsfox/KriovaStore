package com.kriova.store.core

import android.util.JsonReader
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.jar.JarFile

data class RepoConfig(
    val id: String,
    val name: String,
    /** Alamat repo tanpa garis miring di akhir, mis. https://f-droid.org/repo */
    val url: String,
    /** SHA-256 sertifikat indeks. Kosong = dipercaya saat pertama kali dipakai, lalu dikunci. */
    val fingerprint: String,
    val builtIn: Boolean = false,
    val enabled: Boolean = true,
)

val DEFAULT_REPOS = listOf(
    RepoConfig("f-droid", "F-Droid", "https://f-droid.org/repo", "43238d512c1e5eb2d6569f4a3afbf5523418b82e0a3ed1552770abb9a9c9ccab", builtIn = true),
    RepoConfig("izzy", "IzzyOnDroid", "https://apt.izzysoft.de/fdroid/repo", "3bf0d6abfeae2f401707b6d966be743bf0eee49c2561b9ba39073711f628937a", builtIn = true),
)

class IndexInfo(val timestamp: Long, val indexPath: String, val sha256: String, val size: Long, val fingerprint: String)

object FdroidRepo {
    /**
     * Buka entry.jar, pastikan tanda tangannya sah dan sertifikatnya sama dengan sidik jari yang dikunci.
     * Hanya setelah itu hash indeks di dalamnya dipercaya.
     */
    fun readEntry(jar: File, pinned: String): IndexInfo {
        JarFile(jar, true).use { zip ->
            val entry = zip.getJarEntry("entry.json") ?: throw IOException("entry.json tidak ada di dalam entry.jar")
            // sertifikat baru tersedia setelah isi dibaca habis; isi yang diubah membuat pembacaan gagal
            val bytes = zip.getInputStream(entry).use { it.readBytes() }
            val cert = entry.certificates?.firstOrNull() ?: throw SecurityException("Indeks repo tidak bertanda tangan")
            val print = MessageDigest.getInstance("SHA-256").digest(cert.encoded).hex()
            if (pinned.isNotBlank() && !print.equals(pinned.replace(":", "").replace(" ", ""), true)) {
                throw SecurityException("Sidik jari repo tidak cocok. Indeks ditolak.")
            }
            val json = parseJson(String(bytes, Charsets.UTF_8))
            val path = json.at("index", "name").str()
            val sha = json.at("index", "sha256").str()
            if (path.isBlank() || sha.isBlank()) throw IOException("entry.json tidak lengkap")
            return IndexInfo(json.at("timestamp").long(), path, sha.lowercase(), json.at("index", "size").long(), print)
        }
    }

    private fun localized(value: Any?): String {
        val map = value.obj()
        for (locale in listOf("id", "in-ID", "id-ID", "en-US", "en")) {
            val s = map[locale].str()
            if (s.isNotBlank()) return s
        }
        return map.values.firstOrNull().str()
    }

    private fun localizedFile(value: Any?): String {
        val map = value.obj()
        for (locale in listOf("id", "en-US", "en")) {
            val s = map[locale].at("name").str()
            if (s.isNotBlank()) return s
        }
        return map.values.firstOrNull().at("name").str()
    }

    private fun screenshots(value: Any?): List<String> {
        val phone = value.at("phone").obj()
        val list = phone["id"] ?: phone["en-US"] ?: phone.values.firstOrNull()
        return list.list().mapNotNull { it.at("name").str().ifBlank { null } }.take(8)
    }

    /**
     * Baca index-v2 secara bertahap: satu paket dibaca, diringkas, lalu dibuang, jadi indeks puluhan MB
     * tidak perlu dimuat utuh ke memori.
     */
    fun parseIndex(reader: JsonReader, repo: RepoConfig, abis: List<String>, sdk: Int): List<StoreApp> {
        val out = ArrayList<StoreApp>()
        reader.beginObject()
        while (reader.hasNext()) {
            if (reader.nextName() != "packages") {
                reader.skipValue()
                continue
            }
            reader.beginObject()
            while (reader.hasNext()) {
                val pkg = reader.nextName()
                toApp(pkg, reader.readTree().obj(), repo, abis, sdk)?.let(out::add)
            }
            reader.endObject()
        }
        reader.endObject()
        return out
    }

    private fun toApp(pkg: String, node: Map<String, Any?>, repo: RepoConfig, abis: List<String>, sdk: Int): StoreApp? {
        val meta = node["metadata"].obj()
        val preferred = meta["preferredSigner"].str()
        // versi yang cocok: stabil, arsitektur dan versi Android sesuai, versionCode tertinggi
        val candidates = node["versions"].obj().values.map { it.obj() }.filter { v ->
            val manifest = v["manifest"].obj()
            val native = manifest["nativecode"].list().map { it.str() }
            v["releaseChannels"].list().isEmpty() &&
                manifest.at("usesSdk", "minSdkVersion").long() <= sdk &&
                (native.isEmpty() || native.any { it in abis })
        }
        val signed = candidates.filter { v -> preferred.isBlank() || v.at("manifest", "signer", "sha256").list().any { it.str() == preferred } }
        val best = signed.ifEmpty { candidates }.maxByOrNull { it.at("manifest", "versionCode").long() } ?: return null

        val manifest = best["manifest"].obj()
        val path = best.at("file", "name").str()
        if (path.isBlank()) return null
        val categories = meta["categories"].list().map { it.str() }.filter { it.isNotBlank() }
        val anti = (best["antiFeatures"].obj().keys + meta["antiFeatures"].obj().keys).toList()
        val icon = localizedFile(meta["icon"])
        val banner = localizedFile(meta["featureGraphic"])
        val name = localized(meta["name"]).ifBlank { pkg }
        val release = Release(
            version = manifest["versionName"].str(),
            versionCode = manifest["versionCode"].long(),
            files = listOf(
                ApkFile(
                    name = path.substringAfterLast('/'),
                    url = repo.url + path,
                    size = best.at("file", "size").long(),
                    sha256 = best.at("file", "sha256").str().lowercase().ifBlank { null },
                    signers = manifest.at("signer", "sha256").list().map { it.str().lowercase() },
                ),
            ),
            notes = Rules.plainText(localized(best["whatsNew"])).take(3000),
            date = best["added"].long(),
        )
        val web = if (repo.id == "f-droid") "https://f-droid.org/packages/$pkg/" else repo.url
        return StoreApp(
            key = "fdroid:${repo.id}:$pkg",
            source = if (repo.id == "f-droid") SourceId.FDROID else SourceId.REPO,
            repoName = repo.name,
            name = name,
            summary = Rules.plainText(localized(meta["summary"])),
            author = meta["authorName"].str(),
            iconUrl = if (icon.isBlank()) null else repo.url + icon,
            bannerUrl = if (banner.isBlank()) null else repo.url + banner,
            isGame = categories.any(Rules::isGameCategory),
            categories = categories,
            packageName = pkg,
            pageUrl = web,
            description = Rules.plainText(localized(meta["description"])).take(6000),
            screenshots = screenshots(meta["screenshots"]).map { repo.url + it },
            license = meta["license"].str(),
            sourceUrl = meta["sourceCode"].str(),
            added = meta["added"].long(),
            updated = meta["lastUpdated"].long(),
            antiFeatures = anti,
            permissions = manifest["usesPermission"].list().map { it.at("name").str() }.filter { it.isNotBlank() },
            release = release,
        )
    }
}
