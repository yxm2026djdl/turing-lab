package com.pocketforge.ide.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.pocketforge.engine.ProjectConfig;
import com.pocketforge.ide.app.BuildRunner;
import com.pocketforge.ide.app.PfUi;
import com.pocketforge.ide.app.ProjectStore;
import com.pocketforge.visual.BlockNode;
import com.pocketforge.visual.BlockProgram;
import com.pocketforge.visual.BlocklyCodec;
import com.pocketforge.visual.NodeGraph;
import com.pocketforge.visual.Op;
import com.pocketforge.visual.VisualProject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Visual programming editor: a block (Scratch style) view and a node graph view over the same
 * catalog of operations.  Both generate {@code src/<pkg>/MainActivity.java} and can be built with
 * the normal build pipeline.
 */
public class VisualEditorActivity extends AppCompatActivity {

    public static final String EXTRA_PROJECT = "project";

    private File dir;
    private ProjectConfig cfg;
    private BlockProgram blocks;
    private NodeGraph graph;
    private String mode;

    private android.webkit.WebView blockWeb;
    private boolean webReady;
    private NodeView nodeView;
    private TextView hint;
    private Button modeBtn;
    private Button addNodeBtn;
    private Button linkBtn;
    private Button deleteBtn;
    private Button saveBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        dir = new File(getIntent().getStringExtra(EXTRA_PROJECT));
        if (!dir.isDirectory()) {
            finish();
            return;
        }
        cfg = ProjectConfig.load(dir);
        blocks = VisualProject.loadBlocks(dir);
        graph = VisualProject.loadGraph(dir);
        mode = VisualProject.mode(dir);
        setContentView(buildUi());
        refresh();
    }

    /* ================================== UI ================================== */

    private View buildUi() {
        LinearLayout root = PfUi.column(this);
        root.setBackgroundColor(PfUi.BG);

        LinearLayout bar = PfUi.toolbar(this);
        Button back = PfUi.button(this, "←", PfUi.TEXT);
        back.setOnClickListener(v -> saveAndFinish());
        bar.addView(back);
        bar.addView(PfUi.hspacer(this, 6));
        LinearLayout titles = PfUi.column(this);
        titles.addView(PfUi.toolbarTitle(this, "可视化编程", cfg.appName + " · " + dir.getName()));
        bar.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        modeBtn = PfUi.button(this, "积木", PfUi.ACCENT);
        modeBtn.setOnClickListener(v -> syncBlocks(new Runnable() {
            @Override
            public void run() {
                saveAllNow();
                mode = VisualProject.MODE_BLOCKS.equals(mode) ? VisualProject.MODE_NODES : VisualProject.MODE_BLOCKS;
                refresh();
            }
        }));
        bar.addView(modeBtn);
        bar.addView(PfUi.hspacer(this, 6));
        Button build = PfUi.button(this, "构建 APK", PfUi.ACCENT);
        build.setOnClickListener(v -> buildApk());
        bar.addView(build);
        root.addView(bar);

        hint = PfUi.text(this, "", 11, PfUi.TEXT_DIM);
        hint.setPadding(PfUi.dp(this, 10), PfUi.dp(this, 4), PfUi.dp(this, 10), PfUi.dp(this, 4));
        root.addView(hint);

        FrameLayout area = new FrameLayout(this);
        blockWeb = new android.webkit.WebView(this);
        android.webkit.WebSettings ws = blockWeb.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setAllowFileAccessFromFileURLs(true);
        ws.setAllowUniversalAccessFromFileURLs(true);
        blockWeb.setBackgroundColor(0xFF0D1117);
        blockWeb.addJavascriptInterface(new Bridge(), "Android");
        blockWeb.setWebViewClient(new android.webkit.WebViewClient() {
            @Override
            public void onPageFinished(android.webkit.WebView view, String url) {
                // fallback if the JS onReady notification is missed for any reason
                view.evaluateJavascript("typeof PF", new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String value) {
                        if (value != null && value.contains("object")) {
                            setupWeb();
                        }
                    }
                });
            }
        });
        // 必须加载内置 Blockly 页面；否则 WebView 停在 about:blank，PF 未定义，积木区整片空白。
        blockWeb.loadUrl("file:///android_asset/visual/blockly.html");
        area.addView(blockWeb, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        nodeView = new NodeView(this);
        area.addView(nodeView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(area, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bottom = PfUi.row(this);
        bottom.setPadding(PfUi.dp(this, 8), PfUi.dp(this, 4), PfUi.dp(this, 8), PfUi.dp(this, 6));
        bottom.setBackgroundColor(PfUi.SURFACE);

        addNodeBtn = PfUi.button(this, "＋ 节点", PfUi.ACCENT);
        addNodeBtn.setOnClickListener(v -> pickOp(false, new OpPicked() {
            @Override
            public void picked(Op op) {
                NodeGraph.GNode n = graph.add(op.id, 40 + (graph.nodes.size() % 4) * 40,
                        40 + graph.nodes.size() * 30);
                nodeView.setSelected(n.id);
                nodeView.invalidate();
            }
        }));
        bottom.addView(addNodeBtn);
        bottom.addView(PfUi.hspacer(this, 5));
        linkBtn = PfUi.button(this, "连线", PfUi.TEXT);
        linkBtn.setOnClickListener(v -> {
            nodeView.setLinkMode(!nodeView.linkMode());
            refreshBottom();
        });
        bottom.addView(linkBtn);
        bottom.addView(PfUi.hspacer(this, 5));
        deleteBtn = PfUi.button(this, "删除选中", PfUi.RED);
        deleteBtn.setOnClickListener(v -> {
            if (nodeView.selectedId() >= 0) {
                graph.remove(nodeView.selectedId());
                nodeView.setSelected(-1);
                nodeView.invalidate();
            }
        });
        bottom.addView(deleteBtn);
        bottom.addView(PfUi.hspacer(this, 5));
        saveBtn = PfUi.button(this, "生成代码", PfUi.GREEN);
        saveBtn.setOnClickListener(v -> generate());
        bottom.addView(saveBtn);
        root.addView(bottom);
        return root;
    }

    private void refresh() {
        boolean isBlocks = VisualProject.MODE_BLOCKS.equals(mode);
        modeBtn.setText(isBlocks ? "积木模式" : "节点模式");
        blockWeb.setVisibility(isBlocks ? View.VISIBLE : View.GONE);
        nodeView.setVisibility(isBlocks ? View.GONE : View.VISIBLE);
        addNodeBtn.setVisibility(isBlocks ? View.GONE : View.VISIBLE);
        linkBtn.setVisibility(isBlocks ? View.GONE : View.VISIBLE);
        deleteBtn.setVisibility(isBlocks ? View.GONE : View.VISIBLE);
        hint.setText(isBlocks
                ? "Blockly 积木：从左边分类里拖积木（或点一下）到画布；积木上下相接自动吸附；输入框点一下就能改；拖到垃圾桶删除，长按积木有菜单"
                : "拖节点移动；点「连线」或直接点输出口再点输入口连接；长按节点编辑；拖空白处平移");
        if (isBlocks) {
            if (webReady) {
                loadWebBlocks();
            }
        } else {
            nodeView.invalidate();
        }
        refreshBottom();
    }

    private void refreshBottom() {
        linkBtn.setText(nodeView.linkMode() ? "连线中…" : "连线");
        linkBtn.setTextColor(nodeView.linkMode() ? PfUi.AMBER : PfUi.TEXT);
    }

    /* ================================== pickers ================================== */

    private interface OpPicked {
        void picked(Op op);
    }

    private void pickOp(final boolean topLevel, final OpPicked cb) {
        pickOp(topLevel, cb, false);
    }

    private void pickOp(final boolean topLevel, final OpPicked cb, final boolean expressionsOnly) {
        List<String> cats = Op.categories();
        final List<String> catsFiltered = new ArrayList<String>();
        for (String c : cats) {
            for (Op op : Op.inCategory(c)) {
                if (expressionsOnly ? op.isExpr() : (topLevel ? !op.isExpr() : (op.isStmt() || op.isContainer()))) {
                    catsFiltered.add(c);
                    break;
                }
            }
        }
        final String[] catArr = catsFiltered.toArray(new String[0]);
        new MaterialAlertDialogBuilder(this)
                .setTitle(expressionsOnly ? "选择表达式" : "选择积木")
                .setItems(catArr, (d, w) -> {
                    final List<Op> ops = new ArrayList<Op>();
                    for (Op op : Op.inCategory(catArr[w])) {
                        if (expressionsOnly ? op.isExpr() : (topLevel ? !op.isExpr() : (op.isStmt() || op.isContainer()))) {
                            ops.add(op);
                        }
                    }
                    String[] titles = new String[ops.size()];
                    for (int i = 0; i < ops.size(); i++) {
                        titles[i] = ops.get(i).title;
                    }
                    new MaterialAlertDialogBuilder(this)
                            .setItems(titles, (dd, ww) -> cb.picked(ops.get(ww)))
                            .show();
                })
                .show();
    }

    /* ================================ node view ================================ */

    private class NodeView extends View {
        private float ox, oy;
        private int selected = -1;
        private boolean linkMode;
        private int srcNode = -1;
        private String srcPort;
        private int dragNode = -1;
        private float downX, downY, lastX, lastY;
        private long downTime;
        private boolean moved;
        private int hitNode = -1;
        private String hitPort;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        NodeView(Context c) {
            super(c);
            setBackgroundColor(0xFF070A0F);
        }

        void setSelected(int id) {
            selected = id;
            invalidate();
        }

        int selectedId() {
            return selected;
        }

        boolean linkMode() {
            return linkMode;
        }

        void setLinkMode(boolean on) {
            linkMode = on;
            if (!on) {
                srcNode = -1;
                srcPort = null;
            }
            invalidate();
        }

        private float nodeW() {
            return PfUi.dp(getContext(), 150);
        }

        private float nodeH(NodeGraph.GNode n) {
            Op op = Op.get(n.op);
            int in = op == null ? 0 : op.inputs.size() + (op.isEvent() || op.isExpr() ? 0 : 1);
            int out = op == null ? 0 : (op.isExpr() ? 1 : 1 + op.bodies.length);
            return PfUi.dp(getContext(), 34 + 22 * Math.max(in, out) + 6);
        }

        private RectF rect(NodeGraph.GNode n) {
            return new RectF(n.x + ox, n.y + oy, n.x + ox + nodeW(), n.y + oy + nodeH(n));
        }

        /** screen position of a port, or null. */
        private float[] portPos(NodeGraph.GNode n, String port) {
            RectF r = rect(n);
            Op op = Op.get(n.op);
            if (op == null) {
                return null;
            }
            if ("in".equals(port)) {
                return new float[]{r.left, r.top + PfUi.dp(getContext(), 18)};
            }
            if ("out".equals(port) || "after".equals(port)) {
                return new float[]{r.right, r.top + PfUi.dp(getContext(), 18)};
            }
            if (port.startsWith("i:")) {
                int idx = 0;
                for (Op.Input in : op.inputs) {
                    if (in.key.equals(port.substring(2))) {
                        return new float[]{r.left, r.top + PfUi.dp(getContext(), 44 + idx * 22)};
                    }
                    idx++;
                }
            }
            if (port.startsWith("b:")) {
                int idx = 1;
                for (String slot : op.bodies) {
                    if (("b:" + slot).equals(port)) {
                        return new float[]{r.right, r.top + PfUi.dp(getContext(), 18 + idx * 22)};
                    }
                    idx++;
                }
            }
            return null;
        }

        private List<String> outPorts(Op op) {
            List<String> out = new ArrayList<String>();
            if (op.isExpr()) {
                out.add("out");
                return out;
            }
            out.add("after");
            for (String slot : op.bodies) {
                out.add("b:" + slot);
            }
            return out;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            // edges
            for (NodeGraph.Edge e : graph.edges) {
                NodeGraph.GNode a = graph.byId(e.from);
                NodeGraph.GNode b = graph.byId(e.to);
                if (a == null || b == null) {
                    continue;
                }
                float[] pa = portPos(a, e.fromPort);
                float[] pb = portPos(b, e.toPort);
                if (pa == null || pb == null) {
                    continue;
                }
                boolean exec = !e.fromPort.startsWith("i:") && e.toPort.startsWith("in");
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(PfUi.dp(getContext(), 2.2f));
                p.setColor(exec ? 0xFFE3B341 : 0xFF4DA3FF);
                path.reset();
                path.moveTo(pa[0], pa[1]);
                float dx = Math.max(PfUi.dp(getContext(), 40),
                        Math.abs(pb[0] - pa[0]) * 0.5f);
                path.cubicTo(pa[0] + dx, pa[1], pb[0] - dx, pb[1], pb[0], pb[1]);
                canvas.drawPath(path, p);
            }
            // nodes
            for (NodeGraph.GNode n : graph.nodes) {
                Op op = Op.get(n.op);
                RectF r = rect(n);
                boolean sel = n.id == selected;
                int catColor = catColor(op == null ? "" : op.cat);
                p.setStyle(Paint.Style.FILL);
                p.setColor(mix(catColor, 0xFF000000, 0.70f));
                canvas.drawRoundRect(r, PfUi.dp(getContext(), 9), PfUi.dp(getContext(), 9), p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(PfUi.dp(getContext(), sel ? 2.2f : 1.2f));
                p.setColor(sel ? 0xFFFFFFFF : mix(catColor, 0xFF000000, 0.35f));
                canvas.drawRoundRect(r, PfUi.dp(getContext(), 9), PfUi.dp(getContext(), 9), p);

                tp.setColor(0xFFE6EDF3);
                tp.setTextSize(PfUi.sp(getContext(), 11));
                tp.setTypeface(Typeface.DEFAULT_BOLD);
                canvas.drawText(op == null ? n.op : op.title, r.left + PfUi.dp(getContext(), 8),
                        r.top + PfUi.dp(getContext(), 16), tp);
                tp.setTypeface(Typeface.DEFAULT);
                tp.setTextSize(PfUi.sp(getContext(), 9));
                tp.setColor(0xFF9FB0C0);
                if (op != null && !op.fields.isEmpty()) {
                    StringBuilder sb = new StringBuilder();
                    for (Op.Field f : op.fields) {
                        sb.append(f.key).append('=').append(n.fields.containsKey(f.key)
                                ? n.fields.get(f.key) : f.def).append(' ');
                    }
                    String s = sb.toString();
                    if (s.length() > 26) {
                        s = s.substring(0, 25) + "…";
                    }
                    canvas.drawText(s, r.left + PfUi.dp(getContext(), 8),
                            r.top + PfUi.dp(getContext(), 30), tp);
                }
                // pins
                if (op != null) {
                    if (!op.isEvent() && !op.isExpr()) {
                        drawPin(canvas, r.left, r.top + PfUi.dp(getContext(), 18), 0xFFE3B341, "in");
                    }
                    int idx = 0;
                    for (Op.Input in : op.inputs) {
                        float px = r.left;
                        float py = r.top + PfUi.dp(getContext(), 44 + idx * 22);
                        drawPin(canvas, px, py, 0xFF4DA3FF, in.key);
                        tp.setColor(0xFFB9C7D6);
                        tp.setTextSize(PfUi.sp(getContext(), 9));
                        String lit = n.values.containsKey(in.key) ? n.values.get(in.key) : in.def;
                        if (lit != null && lit.length() > 12) {
                            lit = lit.substring(0, 11) + "…";
                        }
                        canvas.drawText(in.key + "=" + lit, px + PfUi.dp(getContext(), 7), py + PfUi.dp(getContext(), 3), tp);
                        idx++;
                    }
                    List<String> outs = outPorts(op);
                    idx = 0;
                    for (String port : outs) {
                        float py = r.top + PfUi.dp(getContext(), 18 + idx * 22);
                        drawPin(canvas, r.right, py, port.startsWith("b:") || "after".equals(port)
                                ? 0xFFE3B341 : 0xFF4DA3FF, port);
                        tp.setColor(0xFFB9C7D6);
                        String label = "b:".equals(port) ? "body" : port;
                        if ("out".equals(port)) {
                            label = "out";
                        }
                        canvas.drawText(label, r.right - PfUi.dp(getContext(), 8)
                                - tp.measureText(label), py + PfUi.dp(getContext(), 3), tp);
                        idx++;
                    }
                }
            }
        }

        private void drawPin(Canvas canvas, float x, float y, int color, String port) {
            boolean active = srcNode >= 0 && port.equals(srcPort);
            p.setStyle(Paint.Style.FILL);
            p.setColor(active ? 0xFFFFFFFF : color);
            canvas.drawCircle(x, y, PfUi.dp(getContext(), active ? 6 : 4), p);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float x = e.getX();
            float y = e.getY();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = lastX = x;
                    downY = lastY = y;
                    downTime = System.currentTimeMillis();
                    moved = false;
                    dragNode = -1;
                    hitNode = -1;
                    hitPort = null;
                    // pins first (topmost node first)
                    for (int i = graph.nodes.size() - 1; i >= 0; i--) {
                        NodeGraph.GNode n = graph.nodes.get(i);
                        Op op = Op.get(n.op);
                        if (op == null) {
                            continue;
                        }
                        List<String> ports = new ArrayList<String>();
                        if (!op.isEvent() && !op.isExpr()) {
                            ports.add("in");
                        }
                        for (Op.Input in : op.inputs) {
                            ports.add("i:" + in.key);
                        }
                        ports.addAll(outPorts(op));
                        for (String port : ports) {
                            float[] pp = portPos(n, port);
                            if (pp != null && Math.hypot(x - pp[0], y - pp[1]) <= PfUi.dp(getContext(), 14)) {
                                hitNode = n.id;
                                hitPort = port;
                                return true;
                            }
                        }
                    }
                    for (int i = graph.nodes.size() - 1; i >= 0; i--) {
                        NodeGraph.GNode n = graph.nodes.get(i);
                        if (rect(n).contains(x, y)) {
                            dragNode = n.id;
                            selected = n.id;
                            return true;
                        }
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = x - lastX;
                    float dy = y - lastY;
                    if (Math.hypot(x - downX, y - downY) > PfUi.dp(getContext(), 5)) {
                        moved = true;
                    }
                    if (dragNode >= 0 && moved) {
                        NodeGraph.GNode n = graph.byId(dragNode);
                        if (n != null) {
                            n.x += dx;
                            n.y += dy;
                        }
                    } else if (hitPort == null) {
                        ox += dx;
                        oy += dy;
                    }
                    lastX = x;
                    lastY = y;
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                    if (hitPort != null) {
                        handlePinTap(hitNode, hitPort);
                        return true;
                    }
                    if (!moved && dragNode >= 0 && System.currentTimeMillis() - downTime > 500) {
                        editNodeDialog(graph.byId(dragNode));
                        return true;
                    }
                    if (!moved && dragNode < 0) {
                        // tapped empty space: cancel pending link
                        srcNode = -1;
                        srcPort = null;
                        selected = -1;
                        invalidate();
                    }
                    return true;
                default:
                    return super.onTouchEvent(e);
            }
        }

        private void handlePinTap(int nodeId, String port) {
            boolean input = "in".equals(port) || port.startsWith("i:");
            if (srcNode < 0) {
                if (!input) {
                    srcNode = nodeId;
                    srcPort = port;
                    invalidate();
                } else {
                    PfUi.toast(getContext(), "先点输出口（右边的圆点），再点输入口");
                }
                return;
            }
            if (input) {
                if (nodeId != srcNode) {
                    graph.connect(srcNode, srcPort, nodeId, port);
                    invalidate();
                }
            }
            srcNode = -1;
            srcPort = null;
            invalidate();
        }

        private void editNodeDialog(final NodeGraph.GNode n) {
            if (n == null) {
                return;
            }
            final Op op = Op.get(n.op);
            LinearLayout box = PfUi.column(getContext());
            int pad = PfUi.dp(getContext(), 14);
            box.setPadding(pad, pad, pad, 0);
            final List<EditText> edits = new ArrayList<EditText>();
            if (op != null) {
                for (Op.Field f : op.fields) {
                    box.addView(PfUi.text(getContext(), f.label, 10, PfUi.TEXT_DIM));
                    EditText ed = new EditText(getContext());
                    ed.setText(n.fields.containsKey(f.key) ? n.fields.get(f.key) : f.def);
                    box.addView(ed);
                    edits.add(ed);
                }
                if (!op.inputs.isEmpty()) {
                    box.addView(PfUi.text(getContext(), "输入常量（未连线时使用）", 10, PfUi.TEXT_DIM));
                    for (Op.Input in : op.inputs) {
                        EditText ed = new EditText(getContext());
                        ed.setHint(in.key);
                        ed.setText(n.values.containsKey(in.key) ? n.values.get(in.key) : in.def);
                        box.addView(ed);
                        edits.add(ed);
                    }
                }
            }
            ScrollView sc = new ScrollView(getContext());
            sc.addView(box);
            new MaterialAlertDialogBuilder(getContext())
                    .setTitle(op == null ? n.op : op.title)
                    .setView(sc)
                    .setPositiveButton("确定", (d, w) -> {
                        if (op != null) {
                            for (int i = 0; i < op.fields.size(); i++) {
                                n.fields.put(op.fields.get(i).key, edits.get(i).getText().toString());
                            }
                            // the remaining edit boxes are the input literals
                            int start = op.fields.size();
                            for (int i = 0; i < op.inputs.size(); i++) {
                                EditText ed = edits.size() > start + i ? edits.get(start + i) : null;
                                if (ed != null) {
                                    n.values.put(op.inputs.get(i).key, ed.getText().toString());
                                }
                            }
                        }
                        invalidate();
                    })
                    .setNeutralButton("删除节点", (d, w) -> {
                        graph.remove(n.id);
                        selected = -1;
                        invalidate();
                    })
                    .setNegativeButton("取消", null)
                    .show();
        }
    }

    /* ================================== actions ================================== */

    /** JS -> Android bridge of the embedded Blockly editor. */
    private class Bridge {
        @android.webkit.JavascriptInterface
        public void onReady() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    setupWeb();
                }
            });
        }

        @android.webkit.JavascriptInterface
        public void onSave(final String state) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        blocks = BlocklyCodec.fromBlocklyJson(state);
                    } catch (Throwable ignored) {
                    }
                }
            });
        }
    }

    /** injects the catalog into the page; idempotent, called by JS onReady and by onPageFinished */
    private void setupWeb() {
        if (webReady || blockWeb == null) {
            return;
        }
        webReady = true;
        try {
            blockWeb.evaluateJavascript("PF.setup(" + BlocklyCodec.catalogJson() + ")",
                    new android.webkit.ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String value) {
                            if (VisualProject.MODE_BLOCKS.equals(mode)) {
                                loadWebBlocks();
                            }
                        }
                    });
        } catch (Throwable ignored) {
        }
    }
    private void loadWebBlocks() {
        try {
            blockWeb.evaluateJavascript("PF.load(" + BlocklyCodec.toBlocklyJson(blocks) + ")", null);
        } catch (Throwable ignored) {
        }
    }

    /** Blockly keeps the live program in the WebView: ask for it before saving or generating. */
    private void syncBlocks(final Runnable then) {
        if (!VisualProject.MODE_BLOCKS.equals(mode) || !webReady || blockWeb == null) {
            then.run();
            return;
        }
        try {
            blockWeb.evaluateJavascript("PF.save()", new android.webkit.ValueCallback<String>() {
                @Override
                public void onReceiveValue(String value) {
                    String state = unquote(value);
                    if (state != null && state.length() > 2) {
                        try {
                            blocks = BlocklyCodec.fromBlocklyJson(state);
                        } catch (Throwable ignored) {
                        }
                    }
                    then.run();
                }
            });
        } catch (Throwable t) {
            then.run();
        }
    }

    private static String unquote(String value) {
        if (value == null) {
            return null;
        }
        String v = value.trim();
        if (v.startsWith("\"")) {
            try {
                return new org.json.JSONArray("[" + v + "]").getString(0);
            } catch (Throwable t) {
                return null;
            }
        }
        return "null".equals(v) ? null : v;
    }

    private void saveAll() {
        syncBlocks(new Runnable() {
            @Override
            public void run() {
                saveAllNow();
            }
        });
    }

    private void saveAllNow() {
        try {
            VisualProject.saveBlocks(dir, blocks);
            VisualProject.saveGraph(dir, graph);
            VisualProject.saveMode(dir, mode);
        } catch (Throwable ignored) {
        }
    }

    private void saveAndFinish() {
        syncBlocks(new Runnable() {
            @Override
            public void run() {
                saveAllNow();
                finish();
            }
        });
    }

    private void generate() {
        syncBlocks(new Runnable() {
            @Override
            public void run() {
                doGenerate();
            }
        });
    }

    private void doGenerate() {
        try {
            String path = VisualProject.generate(this, dir, cfg, mode, blocks, graph);
            cfg = ProjectConfig.load(dir);
            PfUi.toast(this, "已生成 " + path);
            hint.setText("已生成 Java，可点「构建 APK」");
        } catch (Throwable t) {
            PfUi.toast(this, "生成失败: " + t.getMessage());
        }
    }

    private void buildApk() {
        syncBlocks(new Runnable() {
            @Override
            public void run() {
                doBuildApk();
            }
        });
    }

    private void doBuildApk() {
        try {
            VisualProject.generate(this, dir, cfg, mode, blocks, graph);
            cfg = ProjectConfig.load(dir);
        } catch (Throwable t) {
            PfUi.toast(this, "生成失败: " + t.getMessage());
            return;
        }
        ProjectStore store = new ProjectStore(this);
        ProjectStore.Project p = store.byDir(dir);
        if (p == null) {
            PfUi.toast(this, "工程不存在");
            return;
        }
        final AlertDialog[] holder = new AlertDialog[1];
        final StringBuilder log = new StringBuilder();
        AlertDialog dlg = new MaterialAlertDialogBuilder(this)
                .setTitle("正在构建…")
                .setMessage("")
                .setNegativeButton("关闭", null)
                .create();
        dlg.show();
        holder[0] = dlg;
        com.pocketforge.ide.app.BuildFlow.start(this, p, new com.pocketforge.ide.app.BuildFlow.Listener() {
            @Override
            public void onLog(final String line) {
                runOnUiThread(() -> {
                    log.append(line).append('\n');
                    if (log.length() > 1200) {
                        log.delete(0, log.length() - 1000);
                    }
                    if (holder[0] != null && holder[0].isShowing()) {
                        holder[0].setMessage(log.toString());
                    }
                });
            }

            @Override
            public void onDone(final File apk, final String summary, final Throwable error) {
                runOnUiThread(() -> {
                    if (holder[0] != null) {
                        holder[0].dismiss();
                    }
                    if (apk == null && error == null) {
                        PfUi.toast(VisualEditorActivity.this, "已取消构建: " + summary);
                        return;
                    }
                    if (apk != null) {
                        new MaterialAlertDialogBuilder(VisualEditorActivity.this)
                                .setTitle("构建成功")
                                .setMessage(summary + "\n" + apk.getAbsolutePath() + "\n\n已签名，可直接安装。")
                                .setPositiveButton("安装", (d, w) -> com.pocketforge.ide.app.Installer.install(
                                        VisualEditorActivity.this, apk))
                                .setNegativeButton("取消", null)
                                .show();
                        return;
                    }
                    new MaterialAlertDialogBuilder(VisualEditorActivity.this)
                            .setTitle("构建失败")
                            .setMessage(error == null ? "未知错误"
                                    : (error.getMessage() == null ? error.toString() : error.getMessage()))
                            .setPositiveButton("好", null)
                            .show();
                });
            }
        });
    }

    /* ================================== colors ================================== */

    private static int catColor(String cat) {
        if ("界面".equals(cat)) {
            return 0xFF4DA3FF;
        }
        if ("事件".equals(cat)) {
            return 0xFFE3B341;
        }
        if ("变量".equals(cat)) {
            return 0xFF3FB950;
        }
        if ("数学".equals(cat)) {
            return 0xFFF78166;
        }
        if ("文本".equals(cat)) {
            return 0xFFD2A8FF;
        }
        if ("控制".equals(cat)) {
            return 0xFFFF7B72;
        }
        if ("列表".equals(cat)) {
            return 0xFF79C0FF;
        }
        if ("网络".equals(cat)) {
            return 0xFF56D4DD;
        }
        if ("媒体".equals(cat)) {
            return 0xFFFFA657;
        }
        if ("画布".equals(cat)) {
            return 0xFF7EE787;
        }
        return 0xFF8B949E;
    }

    private static int mix(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF;
        int ag = (a >> 8) & 0xFF;
        int ab = a & 0xFF;
        int br = (b >> 16) & 0xFF;
        int bg = (b >> 8) & 0xFF;
        int bb = b & 0xFF;
        int r = (int) (ar + (br - ar) * t);
        int g = (int) (ag + (bg - ag) * t);
        int bl = (int) (ab + (bb - ab) * t);
        return Color.rgb(r, g, bl);
    }
}
