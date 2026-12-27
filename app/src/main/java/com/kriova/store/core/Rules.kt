package com.kriova.store.core

/** Aturan kecil yang dipakai bersama: memisah game dari aplikasi, memilih berkas, membandingkan versi. */
object Rules {
    // Sejak 2026 F-Droid memecah kategori "Games" menjadi banyak kategori bergaya "Puzzle Game".
    fun isGameCategory(name: String): Boolean =
        name.equals("Games", true) || name.equals("Game", true) || name.equals("Visual Novel", true) || name.endsWith(" Game", true)

    private val gameWords = Regex("\\b(games?|permainan|roguelike|platformer|rpg)\\b", RegexOption.IGNORE_CASE)
    private val toolWords = Regex("\\b(launcher|emulator|engine|booster|controller|remote|library|sdk|mod manager|tool)\\b", RegexOption.IGNORE_CASE)

    /** Tebakan untuk repo GitHub dan sejenisnya, yang tidak punya kategori resmi. */
    fun looksLikeGame(name: String, description: String, topics: List<String>): Boolean {
        val gameTopics = setOf("game", "games", "android-game", "mobile-game", "video-game", "puzzle-game", "roguelike", "rpg")
        val topicHit = topics.any { it.lowercase() in gameTopics }
        val text = "$name $description"
        if (toolWords.containsMatchIn(text) && !topics.any { it.equals("android-game", true) }) return false
        return topicHit || gameWords.containsMatchIn(text)
    }

    private val installable = listOf(".apk", ".apks", ".xapk", ".apkm")

    fun isInstallable(fileName: String): Boolean = installable.any { fileName.lowercase().endsWith(it) }

    private fun abiOf(fileName: String): String? {
        val n = fileName.lowercase()
        return when {
            "arm64" in n || "aarch64" in n -> "arm64-v8a"
            "armeabi" in n || "armv7" in n || "arm32" in n || "armhf" in n -> "armeabi-v7a"
            "x86_64" in n || "x86-64" in n || "amd64" in n -> "x86_64"
            "x86" in n -> "x86"
            else -> null
        }
    }

    /**
     * Pilih berkas yang cocok dengan ponsel. [abis] urut dari yang paling disukai (Build.SUPPORTED_ABIS).
     * Berkas yang jelas untuk arsitektur lain dibuang; versi debug hanya dipakai bila tidak ada pilihan lain.
     */
    fun pickFile(files: List<ApkFile>, abis: List<String>): ApkFile? {
        val usable = files.filter { isInstallable(it.name) && abiOf(it.name).let { a -> a == null || a in abis } }
        return usable.minWithOrNull(
            compareBy<ApkFile>(
                { if (it.name.contains("debug", true)) 1 else 0 },
                { if (it.name.endsWith(".apk", true)) 0 else 1 },
                { abiOf(it.name)?.let { a -> abis.indexOf(a) } ?: abis.size },
                { it.name.length },
            ),
        )
    }

    /** Negatif bila [a] lebih lama dari [b]. Membandingkan potongan angka: "v1.10" lebih baru dari "v1.9". */
    fun compareVersions(a: String, b: String): Int {
        fun parts(v: String) = Regex("\\d+").findAll(v.substringBefore('+')).map { it.value.toLongOrNull() ?: Long.MAX_VALUE }.toList()
        val x = parts(a)
        val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0L }.compareTo(y.getOrElse(i) { 0L })
            if (d != 0) return d
        }
        // angka sama: versi rilis lebih baru daripada beta / rc
        fun pre(v: String) = Regex("(?i)(alpha|beta|rc|pre|nightly|dev)").containsMatchIn(v)
        return when {
            pre(a) && !pre(b) -> -1
            !pre(a) && pre(b) -> 1
            else -> 0
        }
    }

    /** Buang tag HTML dan entitas umum dari deskripsi. */
    fun plainText(html: String): String =
        html.replace(Regex("(?i)<br\\s*/?>|</p>|</li>|</h\\d>"), "\n")
            .replace(Regex("(?i)<li[^>]*>"), "• ")
            .replace(Regex("<[^>]*>"), "")
            .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()

    /** "2026-09-30T10:00:00Z" -> milidetik. 0 bila tidak terbaca. */
    fun isoTime(s: String): Long = runCatching { java.time.OffsetDateTime.parse(s).toInstant().toEpochMilli() }.getOrDefault(0L)
}
