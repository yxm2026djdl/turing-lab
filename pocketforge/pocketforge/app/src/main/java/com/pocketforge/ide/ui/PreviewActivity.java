package com.pocketforge.ide.ui;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.pocketforge.engine.Io;
import com.pocketforge.ide.app.BuildRunner;
import com.pocketforge.ide.app.Installer;
import com.pocketforge.ide.app.PfUi;
import com.pocketforge.ide.app.ProjectStore;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Preview: renders the project's layout XML inside a phone frame, or runs a console app. */
public class PreviewActivity extends AppCompatActivity {

    public static final String EXTRA_PROJECT = "project";
    public static final String EXTRA_FILE = "file";

    private ProjectStore.Project project;
    private FrameLayout stage;
    private TextView warningsView;
    private TextView consoleOut;
    private LinearLayout tabBar;
    private Button uiTab;
    private Button consoleTab;
    private String selectedLayout;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String path = getIntent().getStringExtra(EXTRA_PROJECT);
        if (path == null) {
            finish();
            return;
        }
        project = new ProjectStore(this).byDir(new File(path));
        selectedLayout = project.cfg.mainLayout;
        setContentView(buildUi());
        boolean console = "console".equals(project.cfg.type);
        showTab(!console);
    }

    private View buildUi() {
        LinearLayout root = PfUi.column(this);
        root.setBackgroundColor(PfUi.BG);

        LinearLayout bar = PfUi.toolbar(this);
        Button back = PfUi.button(this, "←", PfUi.TEXT);
        back.setOnClickListener(v -> finish());
        bar.addView(back);
        bar.addView(PfUi.hspacer(this, 6));
        LinearLayout titles = PfUi.column(this);
        TextView t = PfUi.text(this, "预览", 16, PfUi.TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        titles.addView(t);
        titles.addView(PfUi.text(this, project.name(), 11, PfUi.TEXT_DIM));
        bar.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button refresh = PfUi.button(this, "刷新", PfUi.ACCENT);
        refresh.setOnClickListener(v -> {
            if (consoleOut.getVisibility() == View.VISIBLE) {
                runConsole();
            } else {
                renderLayout();
            }
        });
        bar.addView(refresh);
        root.addView(bar);

        tabBar = PfUi.row(this);
        tabBar.setPadding(PfUi.dp(this, 12), PfUi.dp(this, 8), PfUi.dp(this, 12), PfUi.dp(this, 8));
        uiTab = PfUi.button(this, "界面预览", PfUi.TEXT);
        uiTab.setOnClickListener(v -> showTab(true));
        consoleTab = PfUi.button(this, "控制台", PfUi.TEXT);
        consoleTab.setOnClickListener(v -> showTab(false));
        tabBar.addView(uiTab);
        tabBar.addView(PfUi.hspacer(this, 8));
        tabBar.addView(consoleTab);
        tabBar.addView(PfUi.hspacer(this, 8));
        Button install = PfUi.button(this, "构建并安装", PfUi.GREEN);
        install.setOnClickListener(v -> buildAndInstall());
        tabBar.addView(install);
        root.addView(tabBar);

        FrameLayout content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // --- ui stage ---
        LinearLayout uiPane = PfUi.column(this);
        layoutChips = PfUi.row(this);
        layoutChips.setPadding(PfUi.dp(this, 10), PfUi.dp(this, 2), PfUi.dp(this, 10), PfUi.dp(this, 2));
        uiPane.addView(layoutChips, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        ScrollView uiScroll = new ScrollView(this);
        uiScroll.setFillViewport(true);
        stage = new FrameLayout(this);
        stage.setPadding(PfUi.dp(this, 12), PfUi.dp(this, 12), PfUi.dp(this, 12), PfUi.dp(this, 12));
        uiScroll.addView(stage, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        uiPane.addView(uiScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        warningsView = PfUi.text(this, "", 11, PfUi.AMBER);
        warningsView.setPadding(PfUi.dp(this, 14), PfUi.dp(this, 4), PfUi.dp(this, 14), PfUi.dp(this, 10));
        uiPane.addView(warningsView);
        content.addView(uiPane, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // --- console pane ---
        LinearLayout consolePane = PfUi.column(this);
        consolePane.setBackgroundColor(0xFF0A0F16);
        consoleOut = PfUi.mono(this, "", 12, 0xFFA8FFB0);
        consoleOut.setPadding(PfUi.dp(this, 12), PfUi.dp(this, 10), PfUi.dp(this, 12), PfUi.dp(this, 12));
        consoleOut.setTextIsSelectable(true);
        ScrollView consoleScroll = new ScrollView(this);
        consoleScroll.addView(consoleOut);
        consolePane.addView(consoleScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        consolePane.setVisibility(View.GONE);
        content.addView(consolePane, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        this.uiPane = uiPane;
        this.consolePane = consolePane;
        return root;
    }

    private LinearLayout uiPane;
    private LinearLayout consolePane;
    private LinearLayout layoutChips;

    private void showTab(boolean ui) {
        uiPane.setVisibility(ui ? View.VISIBLE : View.GONE);
        consolePane.setVisibility(ui ? View.GONE : View.VISIBLE);
        uiTab.setTextColor(ui ? PfUi.ACCENT : PfUi.TEXT_DIM);
        consoleTab.setTextColor(ui ? PfUi.TEXT_DIM : PfUi.ACCENT);
        if (ui) {
            renderLayout();
        } else if (consoleOut.getText().length() == 0) {
            runConsole();
        }
    }

    private void rebuildLayoutChips(List<File> layouts) {
        layoutChips.removeAllViews();
        if (layouts.size() < 2) {
            layoutChips.setVisibility(View.GONE);
            return;
        }
        layoutChips.setVisibility(View.VISIBLE);
        android.widget.HorizontalScrollView scroller = new android.widget.HorizontalScrollView(this);
        scroller.setHorizontalScrollBarEnabled(false);
        LinearLayout row = PfUi.row(this);
        for (final File f : layouts) {
            String name = f.getName().substring(0, f.getName().length() - 4);
            boolean on = name.equals(selectedLayout);
            Button chip = PfUi.button(this, name, on ? 0xFF08121C : PfUi.TEXT_DIM);
            chip.setBackground(PfUi.round(this, on ? PfUi.ACCENT : PfUi.SURFACE2, 8));
            chip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11);
            chip.setOnClickListener(v -> {
                selectedLayout = name;
                renderLayout();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = PfUi.dp(this, 6);
            chip.setLayoutParams(lp);
            row.addView(chip);
        }
        scroller.addView(row);
        layoutChips.addView(scroller);
    }

    /* --------------------------- layout preview --------------------------- */

    private void renderLayout() {
        stage.removeAllViews();
        List<File> layouts = Io.listRecursive(new File(project.dir, "res/layout"), ".xml");
        if (layouts.isEmpty()) {
            layoutChips.removeAllViews();
            stage.addView(PfUi.text(this, "这个工程没有 res/layout 布局文件\n（纯代码界面请直接构建安装查看）",
                    13, PfUi.TEXT_DIM));
            warningsView.setText("");
            return;
        }
        java.util.Collections.sort(layouts, (a, b) -> a.getName().compareTo(b.getName()));
        File target = null;
        for (File f : layouts) {
            if (f.getName().equals(selectedLayout + ".xml")) {
                target = f;
            }
        }
        if (target == null) {
            target = layouts.get(0);
            selectedLayout = target.getName().substring(0, target.getName().length() - 4);
        }
        rebuildLayoutChips(layouts);

        LinearLayout phone = PfUi.column(this);
        final int phoneW = PfUi.dp(this, 330);
        final int phoneH = PfUi.dp(this, 600);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(phoneW, phoneH);
        phone.setLayoutParams(plp);
        phone.setBackground(PfUi.roundStroke(this, 0xFFFFFFFF, 22, 0xFF2B3A4A, 2));
        phone.setClipToOutline(true);
        phone.setElevation(PfUi.dp(this, 6));

        List<String> warns = new ArrayList<String>();
        try {
            View content = XmlPreview.inflate(this, target, project.dir, warns);
            if (content != null) {
                phone.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
            }
        } catch (Exception e) {
            TextView err = PfUi.text(this, "布局解析失败:\n" + e.getMessage(), 12, PfUi.RED);
            err.setPadding(PfUi.dp(this, 12), PfUi.dp(this, 12), PfUi.dp(this, 12), PfUi.dp(this, 12));
            phone.addView(err);
        }

        FrameLayout holder = new FrameLayout(this);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(phoneW, phoneH);
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        holder.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, phoneH));
        holder.addView(phone, new FrameLayout.LayoutParams(phoneW, phoneH));
        stage.addView(holder);

        final View phoneView = phone;
        holder.post(new Runnable() {
            @Override
            public void run() {
                int availW = stage.getWidth() - stage.getPaddingLeft() - stage.getPaddingRight();
                int availH = stage.getHeight() - stage.getPaddingTop() - stage.getPaddingBottom();
                float s = 1f;
                if (availW > 0) {
                    s = Math.min(s, availW / (float) phoneView.getWidth());
                }
                if (availH > 0) {
                    s = Math.min(s, availH / (float) phoneView.getHeight());
                }
                phoneView.setScaleX(s);
                phoneView.setScaleY(s);
            }
        });

        StringBuilder sb = new StringBuilder();
        sb.append("布局: res/layout/").append(selectedLayout).append(".xml");
        if (!warns.isEmpty()) {
            sb.append("\n提示: ");
            for (int i = 0; i < Math.min(warns.size(), 4); i++) {
                if (i > 0) {
                    sb.append("；");
                }
                sb.append(warns.get(i));
            }
        }
        warningsView.setText(sb.toString());
    }

    /* ----------------------------- console ----------------------------- */

    private void runConsole() {
        consoleOut.setText("正在编译并运行…\n");
        BuildRunner.runConsole(this, project, new BuildRunner.ConsoleCallback() {
            @Override
            public void onOutput(String text) {
                consoleOut.setText(text);
            }

            @Override
            public void onDone(Throwable error) {
                if (error != null) {
                    consoleOut.append("\n[结束] " + error);
                }
            }
        });
    }

    private void buildAndInstall() {
        PfUi.toast(this, "开始构建…");
        com.pocketforge.ide.app.BuildFlow.start(this, project, new com.pocketforge.ide.app.BuildFlow.Listener() {
            @Override
            public void onLog(String line) {
            }

            @Override
            public void onDone(File apk, String summary, Throwable error) {
                if (apk == null && error == null) {
                    PfUi.toast(PreviewActivity.this, "已取消构建");
                    return;
                }
                if (apk == null) {
                    PfUi.toast(PreviewActivity.this, "构建失败: " + (error == null ? "" : error.getMessage()));
                    if (consoleOut != null) {
                        consoleOut.setText(String.valueOf(error));
                    }
                    return;
                }
                Installer.install(PreviewActivity.this, apk);
            }
        });
    }
}
