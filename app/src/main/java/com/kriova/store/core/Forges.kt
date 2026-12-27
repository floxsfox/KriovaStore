package com.kriova.store.core

import java.net.URLEncoder

/** GitHub, GitLab, dan Codeberg: cari repo lalu ambil berkas APK dari halaman rilisnya. */
object Forges {
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    fun headers(source: SourceId, githubToken: String): Map<String, String> =
        if (source == SourceId.GITHUB) {
            buildMap {
                put("Accept", "application/vnd.github+json")
                if (githubToken.isNotBlank()) put("Authorization", "Bearer $githubToken")
            }
        } else {
            mapOf("Accept" to "application/json")
        }

    // ---------------------------------------------------------------- pencarian

    fun search(source: SourceId, query: String, githubToken: String = ""): List<StoreApp> {
        val q = query.trim()
        if (q.isBlank()) return emptyList()
        val url = when (source) {
            SourceId.GITHUB -> "https://api.github.com/search/repositories?per_page=20&q=" + enc("$q android in:name,description,topics")
            SourceId.GITLAB -> "https://gitlab.com/api/v4/projects?per_page=20&order_by=star_count&search=" + enc(q)
            SourceId.CODEBERG -> "https://codeberg.org/api/v1/repos/search?limit=20&sort=stars&order=desc&q=" + enc(q)
            else -> return emptyList()
        }
        return parseSearch(source, parseJson(Http.text(url, headers(source, githubToken))))
    }

    fun parseSearch(source: SourceId, json: Any?): List<StoreApp> {
        val items = when (source) {
            SourceId.GITHUB -> json.at("items").list()
            SourceId.CODEBERG -> json.at("data").list()
            else -> json.list()
        }
        return items.mapNotNull { parseRepo(source, it) }
    }

    fun parseRepo(source: SourceId, json: Any?): StoreApp? {
        val r = json.obj()
        val path = if (source == SourceId.GITLAB) r["path_with_namespace"].str() else r["full_name"].str()
        if (path.isBlank()) return null
        val name = r["name"].str().ifBlank { path.substringAfterLast('/') }
        val description = r["description"].str()
        val topics = r["topics"].list().map { it.str() }
        val owner = if (source == SourceId.GITLAB) path.substringBeforeLast('/') else r.at("owner", "login").str()
        val icon = when (source) {
            SourceId.GITLAB -> r["avatar_url"].str()
            SourceId.CODEBERG -> r["avatar_url"].str().ifBlank { r.at("owner", "avatar_url").str() }
            else -> r.at("owner", "avatar_url").str()
        }
        val web = if (source == SourceId.GITLAB) r["web_url"].str() else r["html_url"].str()
        return StoreApp(
            key = "${source.name.lowercase()}:$path",
            source = source,
            name = name,
            summary = description,
            description = description,
            author = owner,
            iconUrl = icon.ifBlank { null },
            isGame = Rules.looksLikeGame(name, description, topics),
            categories = topics.take(5),
            pageUrl = web,
            sourceUrl = web,
            license = r.at("license", "spdx_id").str().takeIf { it != "NOASSERTION" }.orEmpty(),
            stars = (r["stargazers_count"] ?: r["star_count"] ?: r["stars_count"]).long().toInt(),
            updated = Rules.isoTime((r["pushed_at"] ?: r["last_activity_at"] ?: r["updated_at"]).str()),
        )
    }

    /** Ubah tautan repo menjadi (sumber, "pemilik/repo"). null bila bukan tautan yang didukung. */
    fun fromUrl(url: String): Pair<SourceId, String>? {
        val m = Regex("^(?:https?://)?(?:www\\.)?(github\\.com|gitlab\\.com|codeberg\\.org)/([^?#]+)", RegexOption.IGNORE_CASE)
            .find(url.trim()) ?: return null
        val source = when (m.groupValues[1].lowercase()) {
            "github.com" -> SourceId.GITHUB
            "gitlab.com" -> SourceId.GITLAB
            else -> SourceId.CODEBERG
        }
        val segments = m.groupValues[2].substringBefore("/-/").split('/').filter { it.isNotBlank() }
        if (segments.size < 2) return null
        val path = if (source == SourceId.GITLAB) segments.joinToString("/") else segments.take(2).joinToString("/")
        return source to path.removeSuffix(".git")
    }

    fun repo(source: SourceId, path: String, githubToken: String = ""): StoreApp? {
        val url = when (source) {
            SourceId.GITHUB -> "https://api.github.com/repos/$path"
            SourceId.GITLAB -> "https://gitlab.com/api/v4/projects/" + enc(path)
            SourceId.CODEBERG -> "https://codeberg.org/api/v1/repos/$path"
            else -> return null
        }
        return parseRepo(source, parseJson(Http.text(url, headers(source, githubToken))))
    }

    // ---------------------------------------------------------------- rilis

    fun latestRelease(source: SourceId, path: String, githubToken: String = ""): Release? {
        val url = when (source) {
            SourceId.GITHUB -> "https://api.github.com/repos/$path/releases?per_page=8"
            SourceId.GITLAB -> "https://gitlab.com/api/v4/projects/" + enc(path) + "/releases?per_page=8"
            SourceId.CODEBERG -> "https://codeberg.org/api/v1/repos/$path/releases?limit=8"
            else -> return null
        }
        return pickRelease(parseReleases(source, path, parseJson(Http.text(url, headers(source, githubToken)))))
    }

    /** Rilis stabil terbaru yang punya APK; kalau tidak ada, pra-rilis terbaru yang punya APK. */
    fun pickRelease(releases: List<Release>): Release? =
        releases.firstOrNull { !it.prerelease && it.files.isNotEmpty() } ?: releases.firstOrNull { it.files.isNotEmpty() }

    fun parseReleases(source: SourceId, path: String, json: Any?): List<Release> =
        json.list().map { it.obj() }.filter { !it["draft"].bool() }.map { r ->
            val body = (r["body"] ?: r["description"]).str()
            val files = if (source == SourceId.GITLAB) gitlabFiles(path, r, body) else {
                r["assets"].list().mapNotNull { a ->
                    val name = a.at("name").str()
                    val link = a.at("browser_download_url").str()
                    if (!Rules.isInstallable(name) || link.isBlank()) return@mapNotNull null
                    val digest = a.at("digest").str()
                    ApkFile(
                        name = name,
                        url = link,
                        size = a.at("size").long(),
                        sha256 = digest.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase(),
                    )
                }
            }
            Release(
                version = r["tag_name"].str(),
                files = files,
                notes = body.take(4000),
                date = Rules.isoTime((r["published_at"] ?: r["released_at"] ?: r["created_at"]).str()),
                prerelease = r["prerelease"].bool() || r["upcoming_release"].bool(),
            )
        }

    private fun gitlabFiles(path: String, r: Map<String, Any?>, body: String): List<ApkFile> {
        val links = r.at("assets", "links").list().mapNotNull { l ->
            val url = l.at("direct_asset_url").str().ifBlank { l.at("url").str() }
            val label = l.at("name").str()
            val fileName = url.substringBefore('?').substringAfterLast('/')
            val name = if (Rules.isInstallable(fileName)) fileName else label
            if (Rules.isInstallable(name) && url.startsWith("https://")) ApkFile(name, url) else null
        }
        // banyak proyek menaruh APK sebagai lampiran di catatan rilis
        val uploads = Regex("\\(/uploads/([0-9a-f]+)/([^)\\s]+)\\)").findAll(body).mapNotNull { m ->
            val name = m.groupValues[2]
            if (Rules.isInstallable(name)) ApkFile(name, "https://gitlab.com/$path/uploads/${m.groupValues[1]}/$name") else null
        }.toList()
        return (links + uploads).distinctBy { it.url }
    }
}
