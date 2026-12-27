package com.kriova.store.data

import com.kriova.store.core.ApkFile
import com.kriova.store.core.Release
import com.kriova.store.core.SourceId
import com.kriova.store.core.StoreApp
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/** Ringkasan katalog repo di disk, supaya beranda langsung tampil tanpa mengurai indeks puluhan MB lagi. */
object CatalogCache {
    private const val VERSION = 1

    class Cached(val timestamp: Long, val apps: List<StoreApp>)

    fun write(file: File, timestamp: Long, apps: List<StoreApp>) {
        val tmp = File(file.path + ".tmp")
        DataOutputStream(tmp.outputStream().buffered()).use { o ->
            fun s(v: String) = o.writeUTF(v.take(16_000))
            fun l(v: List<String>) {
                o.writeInt(v.size)
                v.forEach(::s)
            }
            o.writeInt(VERSION)
            o.writeLong(timestamp)
            o.writeInt(apps.size)
            for (a in apps) {
                s(a.key); s(a.source.name); s(a.name); s(a.summary); s(a.author)
                s(a.iconUrl.orEmpty()); s(a.bannerUrl.orEmpty()); o.writeBoolean(a.isGame)
                l(a.categories); s(a.packageName.orEmpty()); s(a.pageUrl); s(a.description.take(5000))
                l(a.screenshots); s(a.license); s(a.sourceUrl); o.writeLong(a.added); o.writeLong(a.updated)
                l(a.antiFeatures); l(a.permissions); s(a.repoName)
                val r = a.release
                o.writeBoolean(r != null)
                if (r != null) {
                    val f = r.files.first()
                    s(r.version); o.writeLong(r.versionCode); s(r.notes.take(3000)); o.writeLong(r.date)
                    s(f.name); s(f.url); o.writeLong(f.size); s(f.sha256.orEmpty()); l(f.signers)
                }
            }
        }
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    fun read(file: File): Cached? = runCatching {
        DataInputStream(file.inputStream().buffered()).use { i ->
            fun s(): String = i.readUTF()
            fun l(): List<String> = List(i.readInt()) { s() }
            if (i.readInt() != VERSION) return@runCatching null
            val time = i.readLong()
            val apps = List(i.readInt()) {
                val key = s(); val source = SourceId.valueOf(s()); val name = s(); val summary = s(); val author = s()
                val icon = s(); val banner = s(); val game = i.readBoolean()
                val categories = l(); val pkg = s(); val page = s(); val description = s()
                val shots = l(); val license = s(); val sourceUrl = s(); val added = i.readLong(); val updated = i.readLong()
                val anti = l(); val permissions = l(); val repoName = s()
                val release = if (!i.readBoolean()) null else {
                    val version = s(); val code = i.readLong(); val notes = s(); val date = i.readLong()
                    val file1 = ApkFile(name = s(), url = s(), size = i.readLong(), sha256 = s().ifBlank { null }, signers = l())
                    Release(version, code, listOf(file1), notes, date)
                }
                StoreApp(
                    key = key, source = source, name = name, summary = summary, author = author,
                    iconUrl = icon.ifBlank { null }, bannerUrl = banner.ifBlank { null }, isGame = game,
                    categories = categories, packageName = pkg.ifBlank { null }, pageUrl = page, description = description,
                    screenshots = shots, license = license, sourceUrl = sourceUrl, added = added, updated = updated,
                    antiFeatures = anti, permissions = permissions, repoName = repoName, release = release,
                )
            }
            Cached(time, apps)
        }
    }.getOrNull()
}
