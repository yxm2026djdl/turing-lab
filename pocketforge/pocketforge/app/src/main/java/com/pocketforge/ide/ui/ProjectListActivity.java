package com.pocketforge.ide.ui;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.pocketforge.engine.Templates;
import com.pocketforge.ide.app.Installer;
import com.pocketforge.ide.app.PfUi;
import com.pocketforge.ide.app.ProjectStore;
import com.pocketforge.ide.app.Prefs;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Home screen: project list, new project, import. */
public class ProjectListActivity extends AppCompatActivity {

    private ProjectStore store;
    private Prefs prefs;
    private LinearLayout list;
    private final ActivityResultLauncher<String[]> picker =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onPicked);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new ProjectStore(this);
        prefs = Prefs.get(this);
        setContentView(buildUi());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private View buildUi() {
        LinearLayout root = PfUi.column(this);
        root.setBackgroundColor(PfUi.BG);

        LinearLayout bar = PfUi.toolbar(this);
        LinearLayout titles = PfUi.column(this);
        TextView title = PfUi.text(this, "掌上工坊", 19, PfUi.TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titles.addView(title);
        titles.addView(PfUi.text(this, "手机上的 Java / Android 开发工具", 11, PfUi.TEXT_DIM));
        bar.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button help = PfUi.button(this, "帮助", PfUi.TEXT_DIM);
        help.setOnClickListener(v -> showHelp());
        bar.addView(help);
        bar.addView(PfUi.hspacer(this, 6));
        Button apks = PfUi.button(this, "APK", PfUi.GREEN);
        apks.setOnClickListener(v -> showApkList());
        bar.addView(apks);
        bar.addView(PfUi.hspacer(this, 6));
        Button importBtn = PfUi.button(this, "导入", PfUi.ACCENT);
        importBtn.setOnClickListener(v -> picker.launch(new String[]{"*/*"}));
        bar.addView(importBtn);
        bar.addView(PfUi.hspacer(this, 6));
        Button settings = PfUi.button(this, "设置", PfUi.TEXT_DIM);
        settings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        bar.addView(settings);
        root.addView(bar);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        list = PfUi.column(this);
        list.setPadding(PfUi.dp(this, 12), PfUi.dp(this, 12), PfUi.dp(this, 12), PfUi.dp(this, 16));
        scroll.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Button create = new Button(this);
        create.setText("＋  新建工程");
        create.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        create.setTextColor(0xFF08121C);
        create.setAllCaps(false);
        create.setTypeface(Typeface.DEFAULT_BOLD);
        create.setBackground(PfUi.round(this, PfUi.ACCENT, 12));
        create.setPadding(0, PfUi.dp(this, 12), 0, PfUi.dp(this, 12));
        create.setStateListAnimator(null);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.setMargins(PfUi.dp(this, 12), PfUi.dp(this, 4), PfUi.dp(this, 12), PfUi.dp(this, 14));
        create.setLayoutParams(clp);
        create.setOnClickListener(v -> showNewProjectDialog());
        root.addView(create);
        return root;
    }

    private void refresh() {
        list.removeAllViews();
        List<ProjectStore.Project> projects = store.list();
        if (projects.isEmpty()) {
            LinearLayout empty = PfUi.column(this);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, PfUi.dp(this, 60), 0, 0);
            TextView t = PfUi.text(this, "还没有工程", 16, PfUi.TEXT);
            t.setGravity(Gravity.CENTER);
            empty.addView(t);
            TextView s = PfUi.text(this, "点下面的「新建工程」开始\n支持 Java 界面程序和控制台程序", 13,
                    PfUi.TEXT_DIM);
            s.setGravity(Gravity.CENTER);
            s.setPadding(0, PfUi.dp(this, 8), 0, 0);
            empty.addView(s);
            list.addView(empty);
            return;
        }
        for (final ProjectStore.Project p : projects) {
            list.addView(card(p));
            list.addView(PfUi.spacer(this, 10));
        }
    }

    private View card(final ProjectStore.Project p) {
        LinearLayout card = PfUi.column(this);
        card.setPadding(PfUi.dp(this, 14), PfUi.dp(this, 12), PfUi.dp(this, 14), PfUi.dp(this, 12));
        card.setBackground(PfUi.roundStroke(this, PfUi.SURFACE, 14, PfUi.STROKE, 1));

        LinearLayout head = PfUi.row(this);
        TextView name = PfUi.text(this, p.name(), 16, PfUi.TEXT);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        boolean console = "console".equals(p.cfg.type);
        TextView badge = PfUi.text(this, console ? "控制台" : "界面", 10,
                console ? PfUi.GREEN : PfUi.ACCENT);
        badge.setBackground(PfUi.round(this, console ? 0x1A3FB950 : 0x1A4DA3FF, 6));
        badge.setPadding(PfUi.dp(this, 6), PfUi.dp(this, 2), PfUi.dp(this, 6), PfUi.dp(this, 2));
        head.addView(badge);
        card.addView(head);

        TextView pkg = PfUi.mono(this, p.cfg.packageName, 11, PfUi.TEXT_DIM);
        pkg.setPadding(0, PfUi.dp(this, 4), 0, 0);
        card.addView(pkg);

        SimpleDateFormat f = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());
        TextView meta = PfUi.text(this, "v" + p.cfg.versionName + " · " + f.format(new Date(p.modified())),
                11, PfUi.TEXT_DIM);
        meta.setPadding(0, PfUi.dp(this, 2), 0, 0);
        card.addView(meta);

        card.setOnClickListener(v -> openProject(p));
        card.setOnLongClickListener(v -> {
            showProjectMenu(p);
            return true;
        });
        return card;
    }

    private void openProject(ProjectStore.Project p) {
        prefs.setLastProject(p.dir.getAbsolutePath());
        Intent i = new Intent(this, EditorActivity.class);
        i.putExtra(EditorActivity.EXTRA_PROJECT, p.dir.getAbsolutePath());
        startActivity(i);
    }

    private void showProjectMenu(final ProjectStore.Project p) {
        String[] items = {"打开", "重命名", "导出工程 (zip)", "分享工程", "删除"};
        new MaterialAlertDialogBuilder(this)
                .setTitle(p.name())
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0:
                            openProject(p);
                            break;
                        case 1:
                            renameDialog(p);
                            break;
                        case 2:
                        case 3:
                            exportProject(p, which == 3);
                            break;
                        case 4:
                            confirmDelete(p);
                            break;
                        default:
                            break;
                    }
                }).show();
    }

    private void renameDialog(final ProjectStore.Project p) {
        final EditText input = new EditText(this);
        input.setText(p.name());
        input.setSelection(input.getText().length());
        new MaterialAlertDialogBuilder(this)
                .setTitle("重命名")
                .setView(input)
                .setPositiveButton("保存", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) {
                        return;
                    }
                    p.cfg.appName = name;
                    try {
                        p.cfg.save(p.dir);
                    } catch (Exception e) {
                        PfUi.toast(this, "保存失败: " + e.getMessage());
                    }
                    refresh();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmDelete(final ProjectStore.Project p) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("删除工程")
                .setMessage("将删除「" + p.name() + "」及其全部源码，无法恢复。")
                .setPositiveButton("删除", (d, w) -> {
                    store.delete(p);
                    refresh();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void exportProject(final ProjectStore.Project p, final boolean share) {
        try {
            java.io.File zip = store.exportZip(p);
            if (share) {
                Installer.shareZip(this, zip);
            } else {
                PfUi.toast(this, "已导出到 " + zip.getAbsolutePath());
                Installer.shareZip(this, zip);
            }
        } catch (Exception e) {
            PfUi.toast(this, "导出失败: " + e.getMessage());
        }
    }

    private void showNewProjectDialog() {
        LinearLayout box = PfUi.column(this);
        int pad = PfUi.dp(this, 16);
        box.setPadding(pad, pad, pad, 0);

        final EditText name = new EditText(this);
        name.setHint("工程名称，例如 我的第一个应用");
        box.addView(name);

        box.addView(PfUi.text(this, "模板", 12, PfUi.TEXT_DIM));
        final Spinner spinner = new Spinner(this);
        String[] titles = new String[Templates.IDS.length];
        for (int i = 0; i < titles.length; i++) {
            titles[i] = Templates.title(Templates.IDS[i]);
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_dropdown_item, titles);
        spinner.setAdapter(adapter);
        box.addView(spinner);

        final TextView desc = PfUi.text(this, Templates.description(Templates.IDS[0]), 11, PfUi.TEXT_DIM);
        desc.setPadding(0, PfUi.dp(this, 6), 0, 0);
        box.addView(desc);
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                desc.setText(Templates.description(Templates.IDS[position]));
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });

        new MaterialAlertDialogBuilder(this)
                .setTitle("新建工程")
                .setView(box)
                .setPositiveButton("创建", (d, w) -> {
                    String appName = name.getText().toString().trim();
                    if (appName.isEmpty()) {
                        appName = "未命名工程";
                    }
                    String template = Templates.IDS[spinner.getSelectedItemPosition()];
                    try {
                        ProjectStore.Project p = store.create(appName, template);
                        refresh();
                        openProject(p);
                    } catch (Exception e) {
                        PfUi.toast(this, "创建失败: " + e.getMessage());
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void onPicked(Uri uri) {
        if (uri == null) {
            return;
        }
        try {
            String name = displayName(uri);
            ProjectStore.Project p = store.importFrom(uri, name);
            refresh();
            PfUi.toast(this, "已导入 " + p.name());
            openProject(p);
        } catch (Exception e) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("导入失败")
                    .setMessage(String.valueOf(e.getMessage()))
                    .setPositiveButton("好", null)
                    .show();
        }
    }

    private String displayName(Uri uri) {
        String name = null;
        Cursor c = getContentResolver().query(uri, null, null, null, null);
        if (c != null) {
            try {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (c.moveToFirst() && idx >= 0) {
                    name = c.getString(idx);
                }
            } finally {
                c.close();
            }
        }
        if (TextUtils.isEmpty(name)) {
            name = uri.getLastPathSegment();
        }
        return name == null ? "imported" : name;
    }

    /** Lists the APKs produced so far so they can be re-installed or shared later. */
    private void showApkList() {
        java.io.File[] files = store.outputDir().listFiles();
        java.util.List<java.io.File> apks = new java.util.ArrayList<java.io.File>();
        if (files != null) {
            for (java.io.File f : files) {
                if (f.isFile() && f.getName().endsWith(".apk")) {
                    apks.add(f);
                }
            }
        }
        if (apks.isEmpty()) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("已生成的 APK")
                    .setMessage("还没有构建过 APK。\n打开一个工程，点「构建 APK」即可。")
                    .setPositiveButton("好", null)
                    .show();
            return;
        }
        java.util.Collections.sort(apks, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        LinearLayout box = PfUi.column(this);
        int pad = PfUi.dp(this, 8);
        box.setPadding(pad, pad, pad, pad);
        for (final java.io.File f : apks) {
            LinearLayout row = PfUi.row(this);
            row.setBackground(PfUi.round(this, PfUi.SURFACE2, 10));
            row.setPadding(PfUi.dp(this, 12), PfUi.dp(this, 10), PfUi.dp(this, 12), PfUi.dp(this, 10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = PfUi.dp(this, 6);
            row.setLayoutParams(lp);
            LinearLayout texts = PfUi.column(this);
            texts.addView(PfUi.text(this, f.getName(), 12, PfUi.TEXT));
            texts.addView(PfUi.text(this, com.pocketforge.engine.Io.humanSize(f.length()), 10,
                    PfUi.TEXT_DIM));
            row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button install = PfUi.button(this, "安装", PfUi.ACCENT);
            install.setOnClickListener(v -> Installer.install(this, f));
            row.addView(install);
            row.addView(PfUi.hspacer(this, 6));
            Button share = PfUi.button(this, "分享", PfUi.TEXT_DIM);
            share.setOnClickListener(v -> Installer.share(this, f));
            row.addView(share);
            box.addView(row);
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle("已生成的 APK")
                .setView(box)
                .setPositiveButton("关闭", null)
                .show();
    }

    private void showHelp() {
        String text = "掌上工坊 · 在手机上写 Java / Android 程序\n\n"
                + "① 新建工程，选一个模板\n"
                + "② 在编辑器里改 Java 或 res/layout/*.xml\n"
                + "③ 点「构建」→ 会调用内置的编译器(ECJ) 和 dx，"
                + "把 Java 编译成 dex、生成清单并做 v2 签名，输出可安装的 APK\n"
                + "④ 点「安装」直接装到手机上\n\n"
                + "· 布局 XML 会自动转成 Java 代码，因此 APK 里不需要 aapt/资源表\n"
                + "· 支持导入 zip 工程、单个 .java 文件、jar 库\n"
                + "· 控制台工程会运行 main() 并把输出显示成界面\n"
                + "· 语法为 Java 8（不支持 lambda / var）\n\n"
                + "全部编译都在本机完成，不联网。";
        new MaterialAlertDialogBuilder(this)
                .setTitle("使用说明")
                .setMessage(text)
                .setPositiveButton("知道了", null)
                .show();
    }
}
