package com.kriova.store.scan;

/** Jembatan ke pemindai isi APK yang ditulis dengan Rust (rust/kriova-scan). */
public final class NativeScanner {
    private static final boolean LOADED = load();

    private NativeScanner() {}

    private static boolean load() {
        try {
            System.loadLibrary("kriovascan");
            return true;
        } catch (UnsatisfiedLinkError e) {
            return false;
        }
    }

    private static native String scan(String path);

    /** Baris "tingkat|judul|rincian", atau null bila pustaka native tidak tersedia. */
    public static String scanOrNull(String path) {
        return LOADED ? scan(path) : null;
    }
}
