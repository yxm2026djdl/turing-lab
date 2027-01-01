package com.pocketforge.ide.ui;

import android.content.Intent;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.drawerlayout.widget.DrawerLayout;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.pocketforge.engine.Io;
import com.pocketforge.engine.ProjectConfig;
import com.pocketforge.ide.app.BuildRunner;
import com.pocketforge.ide.app.Installer;
import com.pocketforge.ide.app.PfUi;
import com.pocketforge.ide.app.ProjectStore;
import com.pocketforge.ide.app.Prefs;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Editor: folder tree (drawer), tabs, code editor, find/replace, imports, build console. */
public class EditorActivity extends AppCompatActivity {

    public static final String EXTRA_PROJECT = "project";
    public static final String EXTRA_FILE = "file";

    private static final int IMPORT_FILE = 0;
    private static final int IMPORT_IMAGE = 1;
    private static final int IMPORT_ICON = 2;
    private static final int IMPORT_ASSET = 3;

    private ProjectStore store;
    private Prefs prefs;
    private ProjectStore.Project project;
    private File currentFile;
    private boolean dirty;
    private boolean building;
    private int importMode = IMPORT_FILE;

    private CodeEditText editor;
    private TextView status;
    private TextView logText;
    private ScrollView logScroll;
    private LinearLayout logPanel;
    private Button buildButton;
    private TextView titleView;
    private TextView subtitleView;
    private LinearLayout treeBox;
    private LinearLayout tabRow;
    private HorizontalScrollView tabScroll;
    private DrawerLayout drawer;

    private final List<File> openFiles = new ArrayList<File>();
    private final Set<String> expanded = new HashSet<String>();

    private final ActivityResultLauncher<String[]> picker =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onPicked);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new ProjectStore(this);
        prefs = Prefs.get(this);
        String path = getIntent().getStringExtra(EXTRA_PROJECT);
        if (path == null) {
            path = prefs.lastProject();
        }
        File dir = path == null ? null : new File(path);
        if (dir == null || !dir.isDirectory()) {
            PfUi.toast(this, "工程不存在");
            finish();
            return;
        }
        project = store.byDir(dir);
        expanded.add("src");
        expanded.add("res");
        expanded.add("res/layout");
        expanded.add("res/values");
        expanded.add("res/drawable");
        expanded.add("res/mipmap");
        setContentView(buildUi());
        openInitialFile();
    }

    /* ==================================== ui ==================================== */

    private View buildUi() {
        drawer = new DrawerLayout(this);
        drawer.setBackgroundColor(PfUi.BG);

        LinearLayout content = PfUi.column(this);
        content.setBackgroundColor(PfUi.BG);

        // ---- toolbar ----
        LinearLayout bar = PfUi.toolbar(this);
        Button menu = PfUi.button(this, "☰", PfUi.TEXT);
        menu.setOnClickListener(v -> drawer.openDrawer(Gravity.START));
        bar.addView(menu);
        bar.addView(PfUi.hspacer(this, 6));

        LinearLayout titles = PfUi.column(this);
        titleView = PfUi.text(this, project.name(), 15, PfUi.TEXT);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setSingleLine(true);
        titles.addView(titleView);
        subtitleView = PfUi.text(this, project.cfg.packageName, 10, PfUi.TEXT_DIM);
        subtitleView.setSingleLine(true);
        titles.addView(subtitleView);
        bar.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button undo = PfUi.button(this, "撤销", PfUi.TEXT_DIM);
        undo.setOnClickListener(v -> {
            if (!editor.undo()) {
                PfUi.toast(this, "没有可撤销的操作");
            }
        });
        bar.addView(undo);
        bar.addView(PfUi.hspacer(this, 6));
        Button more = PfUi.button(this, "⋮", PfUi.TEXT);
        more.setOnClickListener(v -> showMoreMenu());
        bar.addView(more);
        content.addView(bar);

        // ---- actions ----
        LinearLayout actions = PfUi.row(this);
        actions.setPadding(PfUi.dp(this, 10), PfUi.dp(this, 6), PfUi.dp(this, 8), PfUi.dp(this, 6));
        buildButton = PfUi.button(this, "构建 APK", PfUi.ACCENT);
        buildButton.setOnClickListener(v -> startBuild());
        actions.addView(buildButton);
        actions.addView(PfUi.hspacer(this, 6));
        Button preview = PfUi.button(this, "预览", PfUi.TEXT);
        preview.setOnClickListener(v -> openPreview());
        actions.addView(preview);
        actions.addView(PfUi.hspacer(this, 6));
        Button find = PfUi.button(this, "查找", PfUi.TEXT);
        find.setOnClickListener(v -> showFindDialog());
        actions.addView(find);

        status = PfUi.text(this, "", 11, PfUi.TEXT_DIM);
        status.setGravity(Gravity.END);
        actions.addView(status, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        content.addView(actions);
        content.addView(PfUi.divider(this));

        // ---- tabs ----
        tabScroll = new HorizontalScrollView(this);
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabScroll.setBackgroundColor(PfUi.BG);
        tabRow = PfUi.row(this);
        tabRow.setPadding(PfUi.dp(this, 8), PfUi.dp(this, 4), PfUi.dp(this, 8), PfUi.dp(this, 4));
        tabScroll.addView(tabRow, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                PfUi.dp(this, 42)));
        content.addView(tabScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                PfUi.dp(this, 42)));

        // ---- editor ----
        editor = new CodeEditText(this);
        editor.configure(prefs.fontSize(), prefs.lineNumbers(), true, SyntaxHighlighter.Lang.JAVA);
        editor.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                dirty = true;
                updateStatus();
                if (prefs.autoSave()) {
                    scheduleAutoSave();
                }
            }
        });
        content.addView(editor, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ---- log ----
        logPanel = PfUi.column(this);
        logPanel.setBackgroundColor(0xFF0A0F16);
        logPanel.setVisibility(View.GONE);
        LinearLayout logHead = PfUi.row(this);
        logHead.setPadding(PfUi.dp(this, 10), PfUi.dp(this, 4), PfUi.dp(this, 6), PfUi.dp(this, 4));
        logHead.addView(PfUi.text(this, "构建输出", 11, PfUi.TEXT_DIM),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button clear = PfUi.button(this, "清空", PfUi.TEXT_DIM);
        clear.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        clear.setOnClickListener(v -> logText.setText(""));
        logHead.addView(clear);
        Button hide = PfUi.button(this, "收起", PfUi.TEXT_DIM);
        hide.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        hide.setOnClickListener(v -> logPanel.setVisibility(View.GONE));
        logHead.addView(hide);
        logPanel.addView(logHead);
        logScroll = new ScrollView(this);
        logText = PfUi.mono(this, "", 11, 0xFF9FB0C0);
        logText.setPadding(PfUi.dp(this, 10), 0, PfUi.dp(this, 10), PfUi.dp(this, 8));
        logText.setTextIsSelectable(true);
        logScroll.addView(logText);
        logPanel.addView(logScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                PfUi.dp(this, 148)));
        content.addView(logPanel);

        drawer.addView(content, new DrawerLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        drawer.addView(buildDrawer(), new DrawerLayout.LayoutParams(PfUi.dp(this, 268),
                ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START));
        return drawer;
    }

    private View buildDrawer() {
        LinearLayout panel = PfUi.column(this);
        panel.setBackgroundColor(PfUi.SURFACE);

        LinearLayout head = PfUi.row(this);
        head.setPadding(PfUi.dp(this, 14), PfUi.dp(this, 14), PfUi.dp(this, 8), PfUi.dp(this, 8));
        TextView t = PfUi.text(this, "工程文件", 13, PfUi.TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button add = PfUi.button(this, "＋", PfUi.ACCENT);
        add.setOnClickListener(v -> showNewFileDialog());
        head.addView(add);
        head.addView(PfUi.hspacer(this, 6));
        Button img = PfUi.button(this, "图片", PfUi.GREEN);
        img.setOnClickListener(v -> pickImage());
        head.addView(img);
        panel.addView(head);
        panel.addView(PfUi.divider(this));

        ScrollView scroll = new ScrollView(this);
        treeBox = PfUi.column(this);
        treeBox.setPadding(PfUi.dp(this, 6), PfUi.dp(this, 6), PfUi.dp(this, 6), PfUi.dp(this, 20));
        scroll.addView(treeBox);
        panel.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout footer = PfUi.row(this);
        footer.setPadding(PfUi.dp(this, 8), PfUi.dp(this, 6), PfUi.dp(this, 8), PfUi.dp(this, 10));
        Button importFile = PfUi.button(this, "导入文件", PfUi.TEXT);
        importFile.setOnClickListener(v -> pickFile(IMPORT_FILE));
        footer.addView(importFile);
        footer.addView(PfUi.hspacer(this, 6));
        Button setIcon = PfUi.button(this, "设为图标", PfUi.TEXT_DIM);
        setIcon.setOnClickListener(v -> pickFile(IMPORT_ICON));
        footer.addView(setIcon);
        panel.addView(PfUi.divider(this));
        panel.addView(footer);
        return panel;
    }

    private void updateStatus() {
        String name = currentFile == null ? "" : relPath(currentFile);
        status.setText((dirty ? "● " : "") + name);
        subtitleView.setText(project.cfg.packageName);
    }

    private final Runnable autoSaveTask = new Runnable() {
        @Override
        public void run() {
            saveFile();
        }
    };

    private void scheduleAutoSave() {
        editor.removeCallbacks(autoSaveTask);
        editor.postDelayed(autoSaveTask, 1600);
    }

    /* ================================ file tree ================================ */

    private String relPath(File f) {
        return project.dir.toURI().relativize(f.toURI()).getPath();
    }

    private void refreshTree() {
        treeBox.removeAllViews();
        addTreeRows(project.dir, "", 0);
        refreshTabs();
    }

    private void addTreeRows(File dir, String prefix, int depth) {
        File[] kids = dir.listFiles();
        if (kids == null) {
            return;
        }
        List<File> dirs = new ArrayList<File>();
        List<File> files = new ArrayList<File>();
        for (File k : kids) {
            if (k.getName().startsWith(".") || k.getName().equals("build")) {
                continue;
            }
            (k.isDirectory() ? dirs : files).add(k);
        }
        Collections.sort(dirs, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        Collections.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        for (File d : dirs) {
            String rel = prefix + d.getName();
            treeBox.addView(treeRow(d, rel, depth, true));
            if (expanded.contains(rel)) {
                addTreeRows(d, rel + "/", depth + 1);
            }
        }
        for (File f : files) {
            treeBox.addView(treeRow(f, prefix + f.getName(), depth, false));
        }
    }

    private View treeRow(final File f, final String rel, int depth, final boolean isDir) {
        boolean selected = currentFile != null && currentFile.equals(f);
        LinearLayout row = PfUi.row(this);
        row.setPadding(PfUi.dp(this, 8 + depth * 12), PfUi.dp(this, 8), PfUi.dp(this, 8), PfUi.dp(this, 8));
        row.setBackground(PfUi.round(this, selected ? 0x1F4DA3FF : 0x00000000, 8));

        TextView label = PfUi.mono(this, (isDir ? (expanded.contains(rel) ? "▾ " : "▸ ") : "")
                + (isDir ? f.getName() + "/" : f.getName()), 12,
                isDir ? PfUi.TEXT_DIM : (selected ? PfUi.ACCENT : PfUi.TEXT));
        row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.setOnClickListener(v -> {
            if (isDir) {
                if (expanded.contains(rel)) {
                    expanded.remove(rel);
                } else {
                    expanded.add(rel);
                }
                refreshTree();
            } else {
                loadFile(f);
                drawer.closeDrawer(Gravity.START);
            }
        });
        row.setOnLongClickListener(v -> {
            fileMenu(f, isDir);
            return true;
        });
        return row;
    }

    private void fileMenu(final File f, final boolean isDir) {
        List<String> items = new ArrayList<String>();
        if (!isDir) {
            items.add("打开");
        }
        items.add("重命名");
        if (isDir) {
            items.add("在此新建文件");
        }
        items.add("删除");
        final boolean dir = isDir;
        new MaterialAlertDialogBuilder(this)
                .setTitle(f.getName())
                .setItems(items.toArray(new String[0]), (d, which) -> {
                    String action = items.get(which);
                    if ("打开".equals(action)) {
                        loadFile(f);
                        drawer.closeDrawer(Gravity.START);
                    } else if ("重命名".equals(action)) {
                        renameDialog(f);
                    } else if ("在此新建文件".equals(action)) {
                        showNewFileDialog(f);
                    } else if ("删除".equals(action)) {
                        confirmDelete(f, dir);
                    }
                })
                .show();
    }

    private void confirmDelete(final File f, final boolean dir) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("删除")
                .setMessage("确定删除 " + f.getName() + " ?" + (dir ? "（包含里面的所有文件）" : ""))
                .setPositiveButton("删除", (d, w) -> {
                    Io.deleteTree(f);
                    openFiles.remove(f);
                    if (f.equals(currentFile)) {
                        currentFile = null;
                        editor.setText("");
                    }
                    refreshTree();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void renameDialog(final File f) {
        final EditText input = new EditText(this);
        input.setText(f.getName());
        input.setSelection(input.getText().length());
        new MaterialAlertDialogBuilder(this)
                .setTitle("重命名")
                .setView(input)
                .setPositiveButton("确定", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) {
                        return;
                    }
                    File target = new File(f.getParentFile(), name);
                    if (f.renameTo(target) && f.equals(currentFile)) {
                        currentFile = target;
                    }
                    refreshTree();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showNewFileDialog() {
        showNewFileDialog(null);
    }

    private void showNewFileDialog(final File parentDir) {
        final EditText input = new EditText(this);
        input.setHint("文件名，例如 Utils.java 或 res/layout/detail.xml");
        new MaterialAlertDialogBuilder(this)
                .setTitle("新建文件")
                .setView(input)
                .setPositiveButton("创建", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) {
                        return;
                    }
                    File base = parentDir != null ? parentDir
                            : (currentFile != null && currentFile.getParentFile() != null
                            ? currentFile.getParentFile() : project.dir);
                    File f = new File(base, name);
                    if (f.exists()) {
                        PfUi.toast(this, "文件已存在");
                        return;
                    }
                    try {
                        createFile(f, name);
                        refreshTree();
                        loadFile(f);
                    } catch (Exception e) {
                        PfUi.toast(this, "创建失败: " + e.getMessage());
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void createFile(File f, String name) throws Exception {
        String content = "";
        if (name.endsWith(".java")) {
            String cls = f.getName().substring(0, f.getName().length() - 5);
            content = "package " + project.cfg.packageName + ";\n\npublic class " + cls + " {\n\n}\n";
        } else if (name.endsWith(".xml")) {
            if (name.contains("layout")) {
                content = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                        + "<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n"
                        + "    android:layout_width=\"match_parent\"\n"
                        + "    android:layout_height=\"match_parent\"\n"
                        + "    android:orientation=\"vertical\"\n"
                        + "    android:padding=\"24dp\">\n\n"
                        + "    <TextView\n"
                        + "        android:layout_width=\"wrap_content\"\n"
                        + "        android:layout_height=\"wrap_content\"\n"
                        + "        android:text=\"新界面\"\n"
                        + "        android:textSize=\"20sp\" />\n\n"
                        + "</LinearLayout>\n";
            } else {
                content = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n</resources>\n";
            }
        }
        Io.writeText(f, content);
    }

    /* ================================== tabs ================================== */

    private void refreshTabs() {
        tabRow.removeAllViews();
        if (openFiles.isEmpty()) {
            tabScroll.setVisibility(View.GONE);
            return;
        }
        tabScroll.setVisibility(openFiles.size() > 0 ? View.VISIBLE : View.GONE);
        for (final File f : new ArrayList<File>(openFiles)) {
            boolean selected = f.equals(currentFile);
            TextView chip = PfUi.mono(this, f.getName() + (f.equals(currentFile) && dirty ? " ●" : ""), 11,
                    selected ? PfUi.BG : PfUi.TEXT_DIM);
            chip.setPadding(PfUi.dp(this, 10), PfUi.dp(this, 6), PfUi.dp(this, 10), PfUi.dp(this, 6));
            chip.setBackground(PfUi.round(this, selected ? PfUi.ACCENT : PfUi.SURFACE2, 8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = PfUi.dp(this, 6);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                if (!f.equals(currentFile)) {
                    loadFile(f);
                }
            });
            chip.setOnLongClickListener(v -> {
                closeTab(f);
                return true;
            });
            tabRow.addView(chip);
        }
    }

    private void closeTab(File f) {
        if (f.equals(currentFile)) {
            saveFile();
        }
        openFiles.remove(f);
        if (f.equals(currentFile)) {
            if (!openFiles.isEmpty()) {
                loadFile(openFiles.get(openFiles.size() - 1));
            } else {
                currentFile = null;
                editor.setText("");
                dirty = false;
                updateStatus();
            }
        }
        refreshTabs();
    }

    /* ================================= files ================================= */

    private void openInitialFile() {
        String extra = getIntent().getStringExtra(EXTRA_FILE);
        File f = null;
        if (extra != null) {
            f = new File(project.dir, extra);
        }
        if (f == null || !f.isFile()) {
            String remembered = prefs.lastFile(project.dir.getName());
            if (remembered != null && remembered.length() > 0) {
                File r = new File(project.dir, remembered);
                if (r.isFile()) {
                    f = r;
                }
            }
        }
        if (f == null || !f.isFile()) {
            f = defaultFile();
        }
        refreshTree();
        if (f != null) {
            loadFile(f);
        } else {
            editor.setHint("这个工程还没有源文件，点左上角 ☰ 新建一个");
        }
    }

    private File defaultFile() {
        File main = new File(project.dir, "src/" + project.cfg.packageName.replace('.', '/')
                + "/MainActivity.java");
        if (main.isFile()) {
            return main;
        }
        List<File> java = Io.listRecursive(new File(project.dir, "src"), ".java");
        if (!java.isEmpty()) {
            return java.get(0);
        }
        File layout = new File(project.dir, "res/layout/" + project.cfg.mainLayout + ".xml");
        if (layout.isFile()) {
            return layout;
        }
        return null;
    }

    private void loadFile(File f) {
        if (dirty) {
            saveFile();
        }
        try {
            String text = Io.readText(f);
            currentFile = f;
            if (!openFiles.contains(f)) {
                openFiles.add(f);
            }
            editor.setLanguage(languageOf(f));
            editor.setText(text);
            editor.setSelection(0);
            dirty = false;
            updateStatus();
            refreshTabs();
            prefs.setLastFile(project.dir.getName(), relPath(f));
        } catch (Exception e) {
            PfUi.toast(this, "打不开: " + e.getMessage());
        }
    }

    private SyntaxHighlighter.Lang languageOf(File f) {
        String n = f.getName().toLowerCase();
        if (n.endsWith(".java")) {
            return SyntaxHighlighter.Lang.JAVA;
        }
        if (n.endsWith(".xml") || n.endsWith(".html")) {
            return SyntaxHighlighter.Lang.XML;
        }
        return SyntaxHighlighter.Lang.TEXT;
    }

    private void saveFile() {
        if (currentFile == null || !dirty) {
            return;
        }
        try {
            Io.writeText(currentFile, editor.getText().toString());
            dirty = false;
            updateStatus();
            refreshTabs();
        } catch (Exception e) {
            PfUi.toast(this, "保存失败: " + e.getMessage());
        }
    }

    /* ================================ importing ================================ */

    private void pickFile(int mode) {
        importMode = mode;
        picker.launch(new String[]{"*/*"});
    }

    private void pickImage() {
        importMode = IMPORT_IMAGE;
        picker.launch(new String[]{"image/*"});
    }

    private void onPicked(Uri uri) {
        if (uri == null) {
            return;
        }
        String name = displayName(uri);
        try {
            if (importMode == IMPORT_IMAGE || importMode == IMPORT_ICON) {
                File out = store.importImage(project, uri, name, importMode == IMPORT_ICON);
                refreshTree();
                PfUi.toast(this, "已导入 " + relPath(out));
                if (importMode == IMPORT_ICON) {
                    new MaterialAlertDialogBuilder(this)
                            .setTitle("图标已更新")
                            .setMessage("重新构建 APK 后生效。")
                            .setPositiveButton("好", null)
                            .show();
                }
                return;
            }
            File target;
            if (importMode == IMPORT_ASSET) {
                File assets = new File(project.dir, "assets");
                assets.mkdirs();
                target = new File(assets, name);
            } else {
                File base = currentFile != null && currentFile.getParentFile() != null
                        ? currentFile.getParentFile() : new File(project.dir, "src");
                base.mkdirs();
                target = new File(base, name);
            }
            InputStream in = getContentResolver().openInputStream(uri);
            if (in == null) {
                throw new IllegalStateException("无法读取文件");
            }
            try {
                Io.write(target, Io.drain(in));
            } finally {
                in.close();
            }
            refreshTree();
            PfUi.toast(this, "已导入 " + target.getName());
            if (name.endsWith(".java") || name.endsWith(".xml")) {
                loadFile(target);
            }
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
        if (name == null) {
            name = "imported";
        }
        int slash = name.lastIndexOf('/');
        return slash >= 0 ? name.substring(slash + 1) : name;
    }

    /* ================================= find ================================= */

    private void showFindDialog() {
        LinearLayout box = PfUi.column(this);
        int pad = PfUi.dp(this, 16);
        box.setPadding(pad, pad, pad, 0);
        final EditText find = new EditText(this);
        find.setHint("查找内容");
        box.addView(find);
        final EditText replace = new EditText(this);
        replace.setHint("替换为（可留空）");
        box.addView(replace);

        LinearLayout buttons = PfUi.row(this);
        Button next = PfUi.button(this, "查找下一个", PfUi.TEXT);
        buttons.addView(next);
        buttons.addView(PfUi.hspacer(this, 6));
        Button replaceOne = PfUi.button(this, "替换", PfUi.TEXT);
        buttons.addView(replaceOne);
        buttons.addView(PfUi.hspacer(this, 6));
        Button replaceAll = PfUi.button(this, "全部替换", PfUi.ACCENT);
        buttons.addView(replaceAll);
        box.addView(buttons);

        final androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("查找 / 替换")
                .setView(box)
                .setNegativeButton("关闭", null)
                .create();
        next.setOnClickListener(v -> {
            String needle = find.getText().toString();
            if (needle.isEmpty()) {
                return;
            }
            String hay = editor.getText().toString();
            int from = editor.getSelectionEnd();
            int at = hay.indexOf(needle, Math.max(0, from));
            if (at < 0) {
                at = hay.indexOf(needle);
            }
            if (at < 0) {
                PfUi.toast(this, "没有找到");
                return;
            }
            editor.setSelection(at, at + needle.length());
            editor.requestFocus();
        });
        replaceOne.setOnClickListener(v -> {
            String needle = find.getText().toString();
            String with = replace.getText().toString();
            int s = editor.getSelectionStart();
            int e = editor.getSelectionEnd();
            if (s >= 0 && e > s && editor.getText().subSequence(s, e).toString().equals(needle)) {
                editor.getText().replace(s, e, with);
                editor.setSelection(s + with.length());
            } else {
                next.performClick();
            }
        });
        replaceAll.setOnClickListener(v -> {
            String needle = find.getText().toString();
            if (needle.isEmpty()) {
                return;
            }
            String with = replace.getText().toString();
            String hay = editor.getText().toString();
            int count = 0;
            int at = hay.indexOf(needle);
            while (at >= 0) {
                count++;
                at = hay.indexOf(needle, at + needle.length());
            }
            editor.setText(hay.replace(needle, with));
            dirty = true;
            updateStatus();
            PfUi.toast(this, "替换了 " + count + " 处");
        });
        dialog.show();
    }

    /* ================================= build ================================= */

    private void startBuild() {
        if (building) {
            return;
        }
        saveFile();
        building = true;
        buildButton.setEnabled(false);
        buildButton.setText("构建中…");
        logText.setText("");
        logPanel.setVisibility(View.VISIBLE);
        com.pocketforge.ide.app.BuildFlow.start(this, project, new com.pocketforge.ide.app.BuildFlow.Listener() {
            @Override
            public void onLog(String line) {
                logText.append(line + "\n");
                logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
            }

            @Override
            public void onDone(final File apk, final String summary, Throwable error) {
                building = false;
                buildButton.setEnabled(true);
                buildButton.setText("构建 APK");
                if (apk == null && error == null) {
                    PfUi.toast(EditorActivity.this, "已取消构建: " + summary);
                    return;
                }
                if (apk == null) {
                    new MaterialAlertDialogBuilder(EditorActivity.this)
                            .setTitle("构建失败")
                            .setMessage(error == null ? "未知错误" : String.valueOf(error.getMessage()))
                            .setPositiveButton("查看日志", (d, w) -> logPanel.setVisibility(View.VISIBLE))
                            .show();
                    return;
                }
                new MaterialAlertDialogBuilder(EditorActivity.this)
                        .setTitle("构建成功")
                        .setMessage(summary + "\n\n已签名，可直接安装。")
                        .setPositiveButton("安装", (d, w) -> Installer.install(EditorActivity.this, apk))
                        .setNeutralButton("分享", (d, w) -> Installer.share(EditorActivity.this, apk))
                        .setNegativeButton("关闭", null)
                        .show();
            }
        });
    }

    private void openPreview() {
        saveFile();
        Intent i = new Intent(this, PreviewActivity.class);
        i.putExtra(PreviewActivity.EXTRA_PROJECT, project.dir.getAbsolutePath());
        if (currentFile != null) {
            i.putExtra(PreviewActivity.EXTRA_FILE, relPath(currentFile));
        }
        startActivity(i);
    }

    private void showMoreMenu() {
        String[] items = {"保存", "撤销", "查找 / 替换", "预览", "可视化编程", "工程设置", "导入 assets 文件",
                "导出工程 (zip)", "编辑器帮助"};
        new MaterialAlertDialogBuilder(this)
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0:
                            saveFile();
                            PfUi.toast(this, "已保存");
                            break;
                        case 1:
                            if (!editor.undo()) {
                                PfUi.toast(this, "没有可撤销的操作");
                            }
                            break;
                        case 2:
                            showFindDialog();
                            break;
                        case 3:
                            openPreview();
                            break;
                        case 4:
                            Intent vis = new Intent(this, com.pocketforge.ide.ui.VisualEditorActivity.class);
                            vis.putExtra(EXTRA_PROJECT, project.dir.getAbsolutePath());
                            startActivity(vis);
                            break;
                        case 5:
                            Intent i = new Intent(this, SettingsActivity.class);
                            i.putExtra(SettingsActivity.EXTRA_PROJECT, project.dir.getAbsolutePath());
                            startActivity(i);
                            break;
                        case 6:
                            pickFile(IMPORT_ASSET);
                            break;
                        case 7:
                            try {
                                Installer.shareZip(this, store.exportZip(project));
                            } catch (Exception e) {
                                PfUi.toast(this, "导出失败: " + e.getMessage());
                            }
                            break;
                        default:
                            showEditorHelp();
                            break;
                    }
                })
                .show();
    }

    private void showEditorHelp() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("编辑器")
                .setMessage("· 左上角 ☰ 打开工程文件树，文件夹可以展开/收起\n"
                        + "· 长按文件：重命名 / 删除 / 在此新建\n"
                        + "· 顶部标签页可以快速切换打开过的文件，长按关闭\n"
                        + "· 输入 ( [ { \" 会自动补全配对，Tab 插入 4 个空格\n"
                        + "· 停止输入后自动保存\n"
                        + "· 「查找」支持替换单个或全部\n"
                        + "· 「图片」把照片放进 res/drawable，「设为图标」替换启动图标\n"
                        + "· 布局里用 android:src=\"@drawable/文件名\" 引用图片")
                .setPositiveButton("好", null)
                .show();
    }

    @Override
    protected void onPause() {
        super.onPause();
        saveFile();
    }

    @Override
    public void onBackPressed() {
        if (drawer != null && drawer.isDrawerOpen(Gravity.START)) {
            drawer.closeDrawer(Gravity.START);
            return;
        }
        saveFile();
        project.reload();
        super.onBackPressed();
    }
}
