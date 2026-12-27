package com.kriova.store.core

/** Asal sebuah aplikasi. */
enum class SourceId(val label: String) {
    FDROID("F-Droid"),
    REPO("Repo F-Droid"),
    GITHUB("GitHub"),
    GITLAB("GitLab"),
    CODEBERG("Codeberg"),
    ITCH("itch.io"),
    WEB("Unduhan web"),
}

data class ApkFile(
    val name: String,
    val url: String,
    val size: Long = 0,
    /** SHA-256 yang dijanjikan sumber (huruf kecil), null bila sumber tidak memberikannya. */
    val sha256: String? = null,
    /** SHA-256 sertifikat penanda tangan menurut sumber. */
    val signers: List<String> = emptyList(),
)

data class Release(
    val version: String,
    val versionCode: Long = 0,
    val files: List<ApkFile>,
    val notes: String = "",
    val date: Long = 0,
    val prerelease: Boolean = false,
)

data class StoreApp(
    /** Kunci unik, mis. "fdroid:f-droid:org.videolan.vlc" atau "github:owner/repo". */
    val key: String,
    val source: SourceId,
    val name: String,
    val summary: String = "",
    val author: String = "",
    val iconUrl: String? = null,
    val bannerUrl: String? = null,
    val isGame: Boolean = false,
    val categories: List<String> = emptyList(),
    val packageName: String? = null,
    val pageUrl: String = "",
    val description: String = "",
    val screenshots: List<String> = emptyList(),
    val license: String = "",
    val sourceUrl: String = "",
    val stars: Int = 0,
    val added: Long = 0,
    val updated: Long = 0,
    val antiFeatures: List<String> = emptyList(),
    val permissions: List<String> = emptyList(),
    val repoName: String = "",
    val price: String = "",
    /** Rilis yang sudah diketahui. Untuk GitHub dan sejenisnya baru diisi saat halaman detail dibuka. */
    val release: Release? = null,
) {
    val sourceLabel: String get() = repoName.ifBlank { source.label }
    val isForge: Boolean get() = source == SourceId.GITHUB || source == SourceId.GITLAB || source == SourceId.CODEBERG
}
