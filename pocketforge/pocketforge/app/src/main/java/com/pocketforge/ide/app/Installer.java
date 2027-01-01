package com.pocketforge.ide.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.core.content.FileProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;

/** Installs / shares the APKs produced by the build engine. */
public final class Installer {

    public static Uri uriFor(Context c, File f) {
        return FileProvider.getUriForFile(c, c.getPackageName() + ".files", f);
    }

    public static void install(final Activity a, final File apk) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !a.getPackageManager().canRequestPackageInstalls()) {
            new MaterialAlertDialogBuilder(a)
                    .setTitle("需要安装权限")
                    .setMessage("请允许「掌上工坊」安装未知来源的应用，然后再次点击安装。")
                    .setPositiveButton("去设置", (d, w) -> {
                        Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + a.getPackageName()));
                        try {
                            a.startActivity(i);
                        } catch (Exception ignored) {
                            a.startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
                        }
                    })
                    .setNegativeButton("取消", null)
                    .show();
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uriFor(a, apk), "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            a.startActivity(i);
        } catch (Exception e) {
            new MaterialAlertDialogBuilder(a)
                    .setTitle("无法启动安装程序")
                    .setMessage(String.valueOf(e.getMessage()))
                    .setPositiveButton("分享安装包", (d, w) -> share(a, apk))
                    .setNegativeButton("关闭", null)
                    .show();
        }
    }

    public static void share(Context c, File f) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("application/vnd.android.package-archive");
            i.putExtra(Intent.EXTRA_STREAM, uriFor(c, f));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            c.startActivity(Intent.createChooser(i, "分享 APK"));
        } catch (Exception e) {
            PfUi.toast(c, "分享失败: " + e.getMessage());
        }
    }

    public static void shareZip(Context c, File f) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("application/zip");
            i.putExtra(Intent.EXTRA_STREAM, uriFor(c, f));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            c.startActivity(Intent.createChooser(i, "分享工程压缩包"));
        } catch (Exception e) {
            PfUi.toast(c, "分享失败: " + e.getMessage());
        }
    }

    private Installer() {
    }
}
