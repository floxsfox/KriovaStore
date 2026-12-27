package com.kriova.store.core

import java.io.ByteArrayInputStream
import java.net.URLEncoder
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/**
 * itch.io lewat umpan RSS resmi (tambahkan .xml di alamat jelajah). Hanya game yang punya versi Android.
 * Unduhan dilakukan pengguna di halaman itch.io sendiri (browser di dalam aplikasi).
 */
object Itch {
    enum class Feed(val title: String, private val path: String) {
        POPULAR("Populer di itch.io", "games/platform-android"),
        FRESH("Baru dan ramai", "games/new-and-popular/platform-android"),
        TOP("Nilai tertinggi", "games/top-rated/platform-android"),
        NEW("Baru terbit", "games/newest/platform-android"),
        ;

        val url: String get() = "https://itch.io/$path.xml"
    }

    fun searchUrl(query: String): String = "https://itch.io/search?q=" + URLEncoder.encode(query, "UTF-8")

    fun load(feed: Feed): List<StoreApp> = parse(Http.text(feed.url))

    fun parse(xml: String): List<StoreApp> {
        // tolak DTD: umpan RSS tidak membutuhkannya
        if (xml.contains("<!DOCTYPE", true)) return emptyList()
        val factory = DocumentBuilderFactory.newInstance()
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
        val items = doc.getElementsByTagName("item")
        return (0 until items.length).mapNotNull { toApp(items.item(it) as Element) }
    }

    private fun Element.text(tag: String): String = getElementsByTagName(tag).item(0)?.textContent?.trim().orEmpty()

    private fun toApp(item: Element): StoreApp? {
        val link = item.text("link")
        if (!link.startsWith("https://")) return null
        if (item.text("android") != "yes") return null
        val full = item.text("title")
        val name = item.text("plainTitle").ifBlank { full.substringBefore(" [") }
        val platforms = setOf("windows", "macos", "linux", "android", "html5")
        val tags = Regex("\\[([^\\]]+)]").findAll(full).map { it.groupValues[1] }
            .filter { it.lowercase() !in platforms && !it.startsWith("$") && !it.equals("Free", true) && !it.endsWith("Off") }
            .toList()
        val author = link.removePrefix("https://").substringBefore(".itch.io")
        val price = item.text("price")
        val summary = Rules.plainText(item.text("description"))
        val cover = item.text("imageurl").ifBlank { null }
        return StoreApp(
            key = "itch:" + link.removePrefix("https://"),
            source = SourceId.ITCH,
            name = name,
            summary = summary,
            description = summary,
            author = author,
            iconUrl = cover,
            bannerUrl = cover,
            isGame = true,
            categories = tags,
            pageUrl = link,
            price = if (price.isBlank() || price.trimStart('$', '0', '.').isBlank()) "" else price,
            updated = rfcTime(item.text("updateDate").ifBlank { item.text("pubDate") }),
        )
    }

    private fun rfcTime(s: String): Long =
        runCatching {
            java.time.ZonedDateTime.parse(s, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
        }.getOrDefault(0L)
}
