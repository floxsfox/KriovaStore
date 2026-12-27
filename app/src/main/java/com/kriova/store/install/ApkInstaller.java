package com.kriova.store.install;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/** Memasang satu APK atau sekumpulan split APK lewat PackageInstaller resmi Android. */
public final class ApkInstaller {
    public static final String EXTRA_KEY = "com.kriova.store.KEY";

    private ApkInstaller() {}

    public static void install(Context context, List<File> apks, String key) throws IOException {
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        if (Build.VERSION.SDK_INT >= 33) {
            params.setPackageSource(PackageInstaller.PACKAGE_SOURCE_STORE);
        }
        int id = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            for (int i = 0; i < apks.size(); i++) {
                File apk = apks.get(i);
                try (InputStream in = new FileInputStream(apk);
                     OutputStream out = session.openWrite("part" + i + ".apk", 0, apk.length())) {
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = in.read(buffer)) > 0) {
                        out.write(buffer, 0, read);
                    }
                    session.fsync(out);
                }
            }
            // eksplisit ke penerima milik sendiri; harus mutable karena sistem menambahkan status
            Intent intent = new Intent(context, InstallReceiver.class).putExtra(EXTRA_KEY, key);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 31) {
                flags |= PendingIntent.FLAG_MUTABLE;
            }
            PendingIntent pending = PendingIntent.getBroadcast(context, id, intent, flags);
            session.commit(pending.getIntentSender());
        } catch (IOException | RuntimeException e) {
            try {
                installer.abandonSession(id);
            } catch (RuntimeException ignored) {
                // sesi sudah tertutup
            }
            throw e;
        }
    }
}
