<p align="center"><img src="docs/icon.png" width="120" alt="Ikon Kriova Store"></p>

# Kriova Store

Toko aplikasi Android sumber terbuka. Game dan aplikasi punya tab sendiri, dan setiap APK dipindai sebelum dipasang.

## Pasang pertama kali (cukup dari ponsel)

Buka github.com lewat browser. Kalau ada tombol yang tidak muncul, aktifkan "Situs desktop" di menu browser.

1. **Buat repo baru**, pilih **Public**. Repo privat membuat fitur pembaruan otomatis tidak bisa membaca halaman Releases.
2. **Isi 4 secret** di Settings, Secrets and variables, Actions, New repository secret:

   | Nama secret | Isinya |
   |---|---|
   | `KEYSTORE_BASE64` | seluruh isi file `KEYSTORE_BASE64.txt` |
   | `KEYSTORE_PASSWORD` | ada di file `Rahasia Kriova.txt` |
   | `KEY_ALIAS` | ada di file `Rahasia Kriova.txt` |
   | `KEY_PASSWORD` | ada di file `Rahasia Kriova.txt` |

3. **Pasang workflow**: Add file, Create new file. Ketik nama `.github/workflows/build.yml`, tempel isi file `build.yml`, lalu Commit.
4. **Unggah source**: Add file, Upload files, pilih `KriovaStore.zip`, lalu Commit.
5. Buka tab **Actions** dan tunggu sampai centang hijau. APK ada di halaman **Releases**.

Kalau build merah, buka job yang gagal, salin beberapa baris di sekitar tulisan `error:` atau `e:`, lalu kirim untuk diperbaiki.

> Simpan `KEYSTORE_BASE64.txt` dan `Rahasia Kriova.txt` baik-baik, dan **jangan pernah diunggah ke repo**. Siapa pun yang memegangnya bisa membuat pembaruan palsu atas namamu. Kalau hilang, pengguna harus copot lalu pasang ulang.

## Memperbarui

Unggah zip baru ke repo. Workflow membukanya, mengganti berkas yang berubah, menghapus zip, lalu build.

Supaya aplikasi yang sudah terpasang menawarkan pembaruan, naikkan `versionName` dan `versionCode` di `app/build.gradle.kts`.

## Sumber

| Sumber | Cara kerja |
|---|---|
| F-Droid | Indeks resmi, tanda tangan dan hash diperiksa |
| IzzyOnDroid | Sama seperti F-Droid. Repo F-Droid lain bisa ditambah sendiri |
| GitHub, GitLab, Codeberg | Pencarian dan APK dari halaman rilis |
| itch.io | Daftar game Android dari umpan RSS. Unduhan lewat halaman itch.io di dalam aplikasi |
| Uptodown | Hanya browser di dalam aplikasi. Uptodown tidak menyediakan API publik |

## Detektor berkas

Sebelum dipasang, setiap berkas diperiksa:

- hash SHA-256 dicocokkan dengan yang dijanjikan sumber,
- nama paket dan tanda tangan dibandingkan dengan katalog serta versi yang sudah terpasang,
- kombinasi izin berbahaya, mode debug, dan target Android yang sudah usang,
- isi APK dipindai oleh modul Rust (`rust/kriova-scan`),
- opsional: hash dicek ke VirusTotal. Berkasnya tidak diunggah.

Ini pemeriksaan heuristik, bukan antivirus. Hasil bersih **bukan jaminan** sebuah aplikasi aman.

## Kunci opsional (diisi di tab Kamu)

- **Token GitHub** tanpa izin apa pun, menaikkan batas 60 permintaan per jam.
- **Kunci API VirusTotal** untuk pemeriksaan hash tambahan.

## Struktur

```
app/src/main/java/com/kriova/store/
  core/     sumber, parser, aturan (Kotlin)
  data/     katalog, unduhan, pembaruan
  scan/     detektor berkas
  install/  pemasang APK (Java)
  ui/       tampilan (Jetpack Compose)
  glass/    navigasi kaca dari Mivio
rust/kriova-scan/   pemindai isi APK (Rust)
```

## Lisensi

GPL-3.0, lihat `LICENSE`. Navigasi kaca diambil dari Mivio, Mochy Music, dan LiquidGlass. Font Figtree memakai lisensi OFL, lihat `FONT-LICENSE-Figtree-OFL.txt`.
