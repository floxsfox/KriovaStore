package com.kriova.store.core

/**
 * Pilihan redaksi dari GitHub. Ditulis di sini supaya beranda tidak menghabiskan jatah API GitHub
 * (60 permintaan per jam tanpa token). Rilisnya baru diambil saat halaman detail dibuka.
 */
object Curated {
    private fun gh(path: String, name: String, summary: String, game: Boolean = false): StoreApp {
        val owner = path.substringBefore('/')
        return StoreApp(
            key = "github:$path",
            source = SourceId.GITHUB,
            name = name,
            summary = summary,
            description = summary,
            author = owner,
            iconUrl = "https://github.com/$owner.png?size=192",
            isGame = game,
            pageUrl = "https://github.com/$path",
            sourceUrl = "https://github.com/$path",
        )
    }

    val apps = listOf(
        gh("ImranR98/Obtainium", "Obtainium", "Pasang pembaruan aplikasi langsung dari sumbernya"),
        gh("TeamNewPipe/NewPipe", "NewPipe", "Pemutar video ringan tanpa akun"),
        gh("localsend/localsend", "LocalSend", "Kirim berkas antar perangkat lewat WiFi"),
        gh("Ashinch/ReadYou", "Read You", "Pembaca RSS yang rapi"),
        gh("AntennaPod/AntennaPod", "AntennaPod", "Pemutar podcast"),
        gh("ankidroid/Anki-Android", "AnkiDroid", "Hafalan dengan kartu berulang"),
        gh("beemdevelopment/Aegis", "Aegis", "Penyimpan kode 2FA terenkripsi"),
        gh("Kunzisoft/KeePassDX", "KeePassDX", "Pengelola kata sandi luring"),
        gh("breezy-weather/breezy-weather", "Breezy Weather", "Prakiraan cuaca tanpa iklan"),
        gh("streetcomplete/StreetComplete", "StreetComplete", "Lengkapi peta OpenStreetMap"),
        gh("termux/termux-app", "Termux", "Terminal Linux di ponsel"),
        gh("FossifyOrg/Gallery", "Fossify Gallery", "Galeri foto tanpa pelacak"),
        gh("florisboard/florisboard", "FlorisBoard", "Papan ketik yang menghormati privasi"),
        gh("mpv-android/mpv-android", "mpv", "Pemutar video serba bisa"),
    )

    val games = listOf(
        gh("yairm210/Unciv", "Unciv", "Bangun peradaban, giliran demi giliran", game = true),
        gh("00-Evan/shattered-pixel-dungeon", "Shattered Pixel Dungeon", "Roguelike bawah tanah piksel", game = true),
        gh("supertuxkart/stk-code", "SuperTuxKart", "Balapan kart 3D", game = true),
        gh("diasurgical/devilutionX", "DevilutionX", "Mesin permainan Diablo (butuh berkas game asli)", game = true),
        gh("CleverRaven/Cataclysm-DDA", "Cataclysm: DDA", "Bertahan hidup di dunia yang runtuh", game = true),
    )
}
