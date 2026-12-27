package com.kriova.store.install;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

/** Menerima hasil pemasangan dari sistem dan meneruskannya ke aplikasi. */
public class InstallReceiver extends BroadcastReceiver {
    public interface Listener {
        void onConfirmNeeded(String key, Intent confirm);

        void onFinished(String key, boolean success, String message);
    }

    public static volatile Listener listener;

    @Override
    @SuppressWarnings("deprecation")
    public void onReceive(Context context, Intent intent) {
        Listener target = listener;
        String key = intent.getStringExtra(ApkInstaller.EXTRA_KEY);
        if (target == null || key == null) {
            return;
        }
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                target.onConfirmNeeded(key, confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
            return;
        }
        target.onFinished(key, status == PackageInstaller.STATUS_SUCCESS, explain(status, intent));
    }

    private static String explain(int status, Intent intent) {
        switch (status) {
            case PackageInstaller.STATUS_SUCCESS:
                return "Terpasang";
            case PackageInstaller.STATUS_FAILURE_ABORTED:
                return "Pemasangan dibatalkan";
            case PackageInstaller.STATUS_FAILURE_BLOCKED:
                return "Diblokir sistem. Bisa jadi oleh Play Protect atau aturan verifikasi developer Google.";
            case PackageInstaller.STATUS_FAILURE_CONFLICT:
                return "Bentrok dengan aplikasi yang sudah terpasang (tanda tangan berbeda). Copot dulu yang lama.";
            case PackageInstaller.STATUS_FAILURE_INCOMPATIBLE:
                return "Tidak cocok dengan ponsel ini";
            case PackageInstaller.STATUS_FAILURE_STORAGE:
                return "Ruang penyimpanan tidak cukup";
            default:
                String detail = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                return detail == null ? "Pemasangan gagal" : "Gagal: " + detail;
        }
    }
}
