package com.pocketforge.ide.ui;

import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.pocketforge.engine.Io;
import com.pocketforge.engine.ProjectConfig;
import com.pocketforge.engine.SigningKey;
import com.pocketforge.ide.app.PfUi;
import com.pocketforge.ide.app.ProjectStore;
import com.pocketforge.ide.app.Prefs;

import java.io.File;

/** Project + editor + signing settings. */
public class SettingsActivity extends AppCompatActivity {

    public static final String EXTRA_PROJECT = "project";

    private ProjectStore.Project project;
    private Prefs prefs;
    private LinearLayout column;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = Prefs.get(this);
        String path = getIntent().getStringExtra(EXTRA_PROJECT);
        if (path != null) {
            File dir = new File(path);
            if (dir.isDirectory()) {
                project = new ProjectStore(this).byDir(dir);
            }
        }
        setContentView(buildUi());
        rebuild();
    }

    private View buildUi() {
        LinearLayout root = PfUi.column(this);
        root.setBackgroundColor(PfUi.BG);

        LinearLayout bar = PfUi.toolbar(this);
        Button back = PfUi.button(this, "←", PfUi.TEXT);
        back.setOnClickListener(v -> finish());
        bar.addView(back);
        bar.addView(PfUi.hspacer(this, 6));
        TextView t = PfUi.text(this, "设置", 16, PfUi.TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        bar.addView(t);
        root.addView(bar);

        ScrollView scroll = new ScrollView(this);
        column = PfUi.column(this);
        column.setPadding(PfUi.dp(this, 14), PfUi.dp(this, 12), PfUi.dp(this, 14), PfUi.dp(this, 24));
        scroll.addView(column);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return root;
    }

    private void rebuild() {
        column.removeAllViews();
        if (project != null) {
            section("工程");
            row("应用名称", project.cfg.appName, () -> editText("应用名称", project.cfg.appName, value -> {
                project.cfg.appName = value;
                saveProject();
            }));
            row("包名", project.cfg.packageName, () -> editText("包名", project.cfg.packageName, value -> {
                if (value.contains(".") && !value.contains(" ")) {
                    project.cfg.packageName = value;
                    saveProject();
                } else {
                    PfUi.toast(this, "包名需要形如 com.example.app");
                }
            }));
            row("版本名称", project.cfg.versionName, () -> editText("版本名称", project.cfg.versionName, value -> {
                project.cfg.versionName = value;
                saveProject();
            }));
            row("版本号", String.valueOf(project.cfg.versionCode), () -> editNumber("版本号",
                    project.cfg.versionCode, value -> {
                        project.cfg.versionCode = value;
                        saveProject();
                    }));
            row("最低 API", String.valueOf(project.cfg.minSdk), () -> editNumber("最低 API (建议 24+)",
                    project.cfg.minSdk, value -> {
                        project.cfg.minSdk = Math.max(14, value);
                        saveProject();
                    }));
            row("目标 API", String.valueOf(project.cfg.targetSdk), () -> editNumber("目标 API (建议 33/34)",
                    project.cfg.targetSdk, value -> {
                        project.cfg.targetSdk = Math.max(project.cfg.minSdk, value);
                        saveProject();
                    }));
            row("主题", themeTitle(project.cfg.theme), this::pickTheme);
            row("程序类型", "console".equals(project.cfg.type) ? "控制台 (main)" : "界面 (Activity)",
                    () -> pickType());
            if ("console".equals(project.cfg.type)) {
                row("主类", project.cfg.mainClass, () -> editText("启动类全名",
                        project.cfg.mainClass, value -> {
                            project.cfg.mainClass = value;
                            saveProject();
                        }));
            }
        }

        section("编辑器");
        row("字号", prefs.fontSize() + " sp", this::pickFontSize);
        row("显示行号", prefs.lineNumbers() ? "开" : "关", () -> {
            prefs.setLineNumbers(!prefs.lineNumbers());
            rebuild();
        });
        row("自动保存", prefs.autoSave() ? "开" : "关", () -> {
            prefs.setAutoSave(!prefs.autoSave());
            rebuild();
        });

        section("签名");
        row("签名方式", "APK Signature Scheme v2", null);
        row("证书 SHA-256", shortFingerprint(), null);
        row("重置签名密钥", "删除后需要卸载旧版应用", this::resetKey);

        section("关于");
        row("掌上工坊", "v1.0 · 离线编译", null);
        row("构建流程", "ECJ → dx → 二进制清单 → v2 签名", null);
        row("说明", "点这里查看", this::showAbout);

        column.addView(PfUi.spacer(this, 10));
        column.addView(PfUi.text(this, "提示：改完工程设置后需要重新「构建 APK」才会生效。", 11,
                PfUi.TEXT_DIM));
    }

    private String themeTitle(String theme) {
        switch (theme) {
            case "light_noactionbar":
                return "浅色 · 无标题栏";
            case "dark_noactionbar":
                return "深色 · 无标题栏";
            case "device":
                return "跟随系统";
            default:
                return "浅色 · 带标题栏";
        }
    }

    private String shortFingerprint() {
        try {
            File dir = new ProjectStore(this).keyDir();
            File cert = new File(dir, "default.cert");
            if (!cert.isFile()) {
                return "构建后生成";
            }
            byte[] der = Io.read(cert);
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            StringBuilder sb = new StringBuilder();
            byte[] d = md.digest(der);
            for (int i = 0; i < 8; i++) {
                sb.append(String.format("%02x", d[i]));
            }
            return sb.append("…").toString();
        } catch (Exception e) {
            return "未知";
        }
    }

    private void resetKey() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("重置签名密钥")
                .setMessage("删除当前密钥后，新构建的 APK 使用新密钥；已安装的旧版本需要先卸载才能覆盖安装。")
                .setPositiveButton("重置", (d, w) -> {
                    File dir = new ProjectStore(this).keyDir();
                    new File(dir, "default.pk8").delete();
                    new File(dir, "default.cert").delete();
                    new File(dir, "default.pub").delete();
                    PfUi.toast(this, "已重置，下次构建会生成新密钥");
                    rebuild();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void pickTheme() {
        final String[] keys = {"light", "light_noactionbar", "dark_noactionbar", "device"};
        String[] titles = {"浅色 · 带标题栏", "浅色 · 无标题栏", "深色 · 无标题栏", "跟随系统"};
        int checked = 0;
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].equals(project.cfg.theme)) {
                checked = i;
            }
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle("界面主题")
                .setSingleChoiceItems(titles, checked, (d, which) -> {
                    project.cfg.theme = keys[which];
                    saveProject();
                    d.dismiss();
                    rebuild();
                })
                .show();
    }

    private void pickType() {
        final String[] keys = {"app", "console"};
        String[] titles = {"界面程序（Activity + 布局）", "控制台程序（运行 main）"};
        new MaterialAlertDialogBuilder(this)
                .setTitle("程序类型")
                .setItems(titles, (d, which) -> {
                    project.cfg.type = keys[which];
                    if ("console".equals(keys[which]) && (project.cfg.mainClass == null
                            || project.cfg.mainClass.trim().isEmpty())) {
                        project.cfg.mainClass = project.cfg.packageName + ".Main";
                    }
                    saveProject();
                    rebuild();
                })
                .show();
    }

    private void pickFontSize() {
        LinearLayout box = PfUi.column(this);
        int pad = PfUi.dp(this, 16);
        box.setPadding(pad, pad, pad, 0);
        final TextView label = PfUi.text(this, prefs.fontSize() + " sp", 14, PfUi.TEXT);
        box.addView(label);
        SeekBar bar = new SeekBar(this);
        bar.setMax(14);
        bar.setProgress(Math.max(0, Math.min(14, prefs.fontSize() - 10)));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                label.setText((progress + 10) + " sp");
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        box.addView(bar);
        new MaterialAlertDialogBuilder(this)
                .setTitle("编辑器字号")
                .setView(box)
                .setPositiveButton("确定", (d, w) -> {
                    prefs.setFontSize(bar.getProgress() + 10);
                    rebuild();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private interface ValueSink {
        void accept(String value);
    }

    private interface IntSink {
        void accept(int value);
    }

    private void editText(String title, String current, final ValueSink sink) {
        final EditText input = new EditText(this);
        input.setText(current);
        input.setSelection(input.getText().length());
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setView(input)
                .setPositiveButton("保存", (d, w) -> sink.accept(input.getText().toString().trim()))
                .setNegativeButton("取消", null)
                .show();
    }

    private void editNumber(String title, int current, final IntSink sink) {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(current));
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setView(input)
                .setPositiveButton("保存", (d, w) -> {
                    try {
                        sink.accept(Integer.parseInt(input.getText().toString().trim()));
                    } catch (NumberFormatException e) {
                        PfUi.toast(this, "请输入数字");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void saveProject() {
        try {
            project.cfg.save(project.dir);
            project.reload();
            rebuild();
        } catch (Exception e) {
            PfUi.toast(this, "保存失败: " + e.getMessage());
        }
    }

    /* ------------------------------- widgets ------------------------------- */

    private void section(String title) {
        TextView t = PfUi.text(this, title, 12, PfUi.ACCENT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(PfUi.dp(this, 2), PfUi.dp(this, 16), 0, PfUi.dp(this, 6));
        column.addView(t);
    }

    private void row(String label, String value, final Runnable onClick) {
        LinearLayout r = PfUi.row(this);
        r.setPadding(PfUi.dp(this, 12), PfUi.dp(this, 12), PfUi.dp(this, 12), PfUi.dp(this, 12));
        r.setBackground(PfUi.round(this, PfUi.SURFACE, 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = PfUi.dp(this, 6);
        r.setLayoutParams(lp);

        TextView l = PfUi.text(this, label, 13, PfUi.TEXT);
        r.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView v = PfUi.text(this, value, 12, onClick == null ? PfUi.TEXT_DIM : PfUi.ACCENT);
        v.setGravity(Gravity.END);
        v.setSingleLine(true);
        r.addView(v);
        if (onClick != null) {
            r.setOnClickListener(x -> onClick.run());
        }
        column.addView(r);
    }

    private void showAbout() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("掌上工坊")
                .setMessage("一个完全离线的手机 Java / Android 开发工具。\n\n"
                        + "构建流程：\n"
                        + "1. res/layout/*.xml → 自动生成 Ui.java 与 R.java\n"
                        + "2. Eclipse 编译器 (ECJ) 编译 Java 8 源码\n"
                        + "3. dx 把 class 转成 classes.dex\n"
                        + "4. 自己生成二进制 AndroidManifest.xml（不依赖 aapt）\n"
                        + "5. 打包 zip 并写入 v2 签名块，得到可直接安装的 APK\n\n"
                        + "所有步骤都在手机本地完成，不需要电脑，也不联网。")
                .setPositiveButton("好", null)
                .show();
    }
}
