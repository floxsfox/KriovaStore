//! Pemindai isi APK untuk Kriova Store.
//!
//! Ini pemeriksaan heuristik: ia menandai hal yang patut dicurigai, bukan membuktikan sebuah aplikasi aman.
//! Keluaran: satu temuan per baris, "tingkat|judul|rincian" (2 = bahaya, 1 = waspada, 0 = info).

use std::fs::File;
use std::io::{Read, Seek};
use std::panic::{catch_unwind, AssertUnwindSafe};

use jni::objects::{JClass, JString};
use jni::sys::jstring;
use jni::JNIEnv;
use memchr::memmem;
use zip::ZipArchive;

/// Batas baca satu entri dan total, supaya zip bom tidak menghabiskan memori atau waktu.
const MAX_ENTRY: u64 = 64 * 1024 * 1024;
const MAX_TOTAL: u64 = 768 * 1024 * 1024;
const MAX_ENTRIES: usize = 60_000;

#[derive(Debug, PartialEq)]
pub struct Finding {
    pub level: u8,
    pub title: String,
    pub detail: String,
}

fn finding(level: u8, title: &str, detail: impl Into<String>) -> Finding {
    Finding { level, title: title.to_string(), detail: detail.into() }
}

struct Pattern {
    needle: &'static str,
    level: u8,
    title: &'static str,
    detail: &'static str,
}

/// Dicari di dalam classes*.dex. Nama kelas di DEX berbentuk "Lpaket/Kelas;".
const CODE_PATTERNS: &[Pattern] = &[
    Pattern { needle: "api.telegram.org/bot", level: 1, title: "Mengirim data ke bot Telegram", detail: "Alamat API bot Telegram tertanam di kode. Sering dipakai pencuri data, tapi ada juga pemakaian yang sah." },
    Pattern { needle: "stratum+tcp://", level: 1, title: "Jejak penambang kripto", detail: "Ada alamat protokol pool penambangan." },
    Pattern { needle: "coinhive", level: 1, title: "Jejak penambang kripto", detail: "Menyebut Coinhive, skrip penambang yang dikenal." },
    Pattern { needle: "Ldalvik/system/DexClassLoader;", level: 0, title: "Bisa memuat kode tambahan", detail: "Aplikasi dapat menjalankan kode yang tidak ada di dalam APK ini." },
    Pattern { needle: "Ldalvik/system/InMemoryDexClassLoader;", level: 0, title: "Bisa memuat kode dari memori", detail: "Aplikasi dapat menjalankan kode tanpa menyimpannya sebagai berkas." },
    Pattern { needle: "/system/xbin/su", level: 0, title: "Menyentuh akses root", detail: "Mencari biner su. Bisa untuk mendeteksi root atau memakainya." },
];

const TRACKERS: &[(&str, &str)] = &[
    ("Lcom/google/android/gms/ads/", "Google AdMob"),
    ("Lcom/google/firebase/analytics/", "Firebase Analytics"),
    ("Lcom/facebook/ads/", "Facebook Ads"),
    ("Lcom/facebook/appevents/", "Facebook App Events"),
    ("Lcom/appsflyer/", "AppsFlyer"),
    ("Lcom/adjust/sdk/", "Adjust"),
    ("Lcom/applovin/", "AppLovin"),
    ("Lcom/unity3d/ads/", "Unity Ads"),
    ("Lcom/ironsource/", "ironSource"),
    ("Lcom/mbridge/", "Mintegral"),
    ("Lcom/bytedance/sdk/", "Pangle"),
    ("Lcom/vungle/", "Vungle"),
    ("Lcom/flurry/", "Flurry"),
    ("Lcom/startapp/", "StartApp"),
    ("Lio/branch/referral/", "Branch"),
];

fn unsafe_path(name: &str) -> bool {
    name.starts_with('/') || name.contains('\\') || name.split('/').any(|p| p == "..")
}

fn is_root_dex(name: &str) -> bool {
    !name.contains('/') && name.starts_with("classes") && name.ends_with(".dex")
}

pub fn scan_archive<R: Read + Seek>(reader: R) -> Vec<Finding> {
    let mut out = Vec::new();
    let mut zip = match ZipArchive::new(reader) {
        Ok(z) => z,
        Err(e) => return vec![finding(2, "Berkas rusak", format!("Tidak bisa dibuka sebagai APK: {e}"))],
    };
    if zip.len() > MAX_ENTRIES {
        return vec![finding(2, "Isi tidak wajar", format!("{} entri di dalam satu APK.", zip.len()))];
    }

    let mut total: u64 = 0;
    let mut hit = vec![false; CODE_PATTERNS.len()];
    let mut trackers = vec![false; TRACKERS.len()];
    let (mut hidden_dex, mut hidden_apk, mut hidden_elf, mut bad_paths) = (Vec::new(), Vec::new(), Vec::new(), Vec::new());
    let (mut has_manifest, mut dex_count, mut skipped) = (false, 0usize, 0usize);

    for i in 0..zip.len() {
        let mut entry = match zip.by_index(i) {
            Ok(e) => e,
            Err(_) => {
                skipped += 1;
                continue;
            }
        };
        let name = entry.name().to_string();
        if unsafe_path(&name) {
            bad_paths.push(name.clone());
        }
        if name == "AndroidManifest.xml" {
            has_manifest = true;
        }
        if entry.is_dir() {
            continue;
        }

        let dex = is_root_dex(&name);
        let in_lib = name.starts_with("lib/");
        // baca kepala berkas dulu; isi penuh hanya untuk kode
        let mut head = [0u8; 4];
        let mut got = 0;
        while got < 4 {
            match entry.read(&mut head[got..]) {
                Ok(0) | Err(_) => break,
                Ok(n) => got += n,
            }
        }
        if !dex {
            if got == 4 && &head == b"dex\n" {
                hidden_dex.push(name.clone());
            } else if got == 4 && &head == b"\x7fELF" && !in_lib {
                hidden_elf.push(name.clone());
            } else if got == 4 && &head == b"PK\x03\x04" && name.to_ascii_lowercase().ends_with(".apk") {
                hidden_apk.push(name.clone());
            }
            continue;
        }

        dex_count += 1;
        if entry.size() > MAX_ENTRY || total + entry.size() > MAX_TOTAL {
            skipped += 1;
            continue;
        }
        let mut data = head[..got].to_vec();
        if (&mut entry).take(MAX_ENTRY).read_to_end(&mut data).is_err() {
            skipped += 1;
            continue;
        }
        total += data.len() as u64;
        for (j, p) in CODE_PATTERNS.iter().enumerate() {
            if !hit[j] && memmem::find(&data, p.needle.as_bytes()).is_some() {
                hit[j] = true;
            }
        }
        for (j, (needle, _)) in TRACKERS.iter().enumerate() {
            if !trackers[j] && memmem::find(&data, needle.as_bytes()).is_some() {
                trackers[j] = true;
            }
        }
    }

    let sample = |v: &[String]| v.iter().take(3).cloned().collect::<Vec<_>>().join(", ");
    if !has_manifest {
        out.push(finding(2, "Bukan APK yang sah", "AndroidManifest.xml tidak ada."));
    }
    if !bad_paths.is_empty() {
        out.push(finding(2, "Nama berkas berbahaya", format!("Mencoba keluar dari folder: {}", sample(&bad_paths))));
    }
    if !hidden_dex.is_empty() {
        out.push(finding(1, "Kode tersembunyi", format!("Berkas DEX disimpan di luar tempat biasa: {}", sample(&hidden_dex))));
    }
    if !hidden_apk.is_empty() {
        out.push(finding(1, "APK di dalam APK", format!("Bisa dipakai untuk memasang aplikasi lain: {}", sample(&hidden_apk))));
    }
    if !hidden_elf.is_empty() {
        out.push(finding(1, "Program native tersembunyi", format!("Di luar folder lib/: {}", sample(&hidden_elf))));
    }
    for (j, p) in CODE_PATTERNS.iter().enumerate() {
        if hit[j] && !out.iter().any(|f| f.title == p.title) {
            out.push(finding(p.level, p.title, p.detail));
        }
    }
    let found: Vec<&str> = TRACKERS.iter().zip(&trackers).filter(|(_, h)| **h).map(|((_, n), _)| *n).collect();
    if !found.is_empty() {
        out.push(finding(0, &format!("{} pelacak atau iklan", found.len()), found.join(", ")));
    }
    if skipped > 0 {
        out.push(finding(1, "Sebagian isi tidak terperiksa", format!("{skipped} entri terlalu besar atau tidak bisa dibaca.")));
    }
    if has_manifest && dex_count == 0 {
        out.push(finding(0, "Tidak ada kode Java/Kotlin", "APK ini tidak membawa classes.dex."));
    }
    out
}

pub fn scan_path(path: &str) -> Vec<Finding> {
    match File::open(path) {
        Ok(f) => scan_archive(f),
        Err(e) => vec![finding(2, "Berkas tidak bisa dibaca", e.to_string())],
    }
}

pub fn encode(findings: &[Finding]) -> String {
    let clean = |s: &str| s.replace(['|', '\n', '\r'], " ");
    findings
        .iter()
        .map(|f| format!("{}|{}|{}", f.level, clean(&f.title), clean(&f.detail)))
        .collect::<Vec<_>>()
        .join("\n")
}

/// Dipanggil dari `com.kriova.store.scan.NativeScanner.scan(String)`.
#[no_mangle]
pub extern "system" fn Java_com_kriova_store_scan_NativeScanner_scan<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    path: JString<'local>,
) -> jstring {
    let path: String = match env.get_string(&path) {
        Ok(s) => s.into(),
        Err(_) => return std::ptr::null_mut(),
    };
    let report = catch_unwind(AssertUnwindSafe(|| encode(&scan_path(&path))))
        .unwrap_or_else(|_| "1|Pemindai isi gagal|Berkas ini membuat pemindai berhenti.".to_string());
    env.new_string(report).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::io::{Cursor, Write};
    use zip::write::SimpleFileOptions;

    fn apk(files: &[(&str, &[u8])]) -> Cursor<Vec<u8>> {
        let mut w = zip::ZipWriter::new(Cursor::new(Vec::new()));
        for (name, data) in files {
            w.start_file(*name, SimpleFileOptions::default()).unwrap();
            w.write_all(data).unwrap();
        }
        let mut c = w.finish().unwrap();
        c.set_position(0);
        c
    }

    #[test]
    fn clean_apk_has_no_warnings() {
        let r = scan_archive(apk(&[("AndroidManifest.xml", b"x"), ("classes.dex", b"dex\n035 hello"), ("lib/arm64-v8a/a.so", b"\x7fELF...")]));
        assert!(r.is_empty(), "{r:?}");
    }

    #[test]
    fn flags_hidden_payloads_and_trackers() {
        let r = scan_archive(apk(&[
            ("AndroidManifest.xml", b"x"),
            ("classes.dex", b"dex\n035 https://api.telegram.org/bot123 Lcom/appsflyer/X;"),
            ("assets/a.bin", b"dex\n035"),
            ("assets/inner.apk", b"PK\x03\x04rest"),
            ("assets/run", b"\x7fELFxx"),
        ]));
        let titles: Vec<_> = r.iter().map(|f| f.title.as_str()).collect();
        for t in ["Kode tersembunyi", "APK di dalam APK", "Program native tersembunyi", "Mengirim data ke bot Telegram", "1 pelacak atau iklan"] {
            assert!(titles.contains(&t), "kurang {t}: {titles:?}");
        }
    }

    #[test]
    fn dangerous_inputs() {
        assert_eq!(scan_archive(Cursor::new(b"bukan zip".to_vec()))[0].level, 2);
        assert!(scan_archive(apk(&[("AndroidManifest.xml", b"x"), ("../evil", b"y")])).iter().any(|f| f.level == 2));
        assert!(scan_archive(apk(&[("readme", b"x")])).iter().any(|f| f.level == 2));
    }

    #[test]
    fn encoding_strips_separators() {
        assert_eq!(encode(&[finding(1, "a|b", "c\nd")]), "1|a b|c d");
    }
}
