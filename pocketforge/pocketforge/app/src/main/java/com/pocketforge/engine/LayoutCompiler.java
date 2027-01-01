package com.pocketforge.engine;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.File;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Translates {@code res/layout/*.xml} into plain Java that builds the very same view tree.
 * <p>
 * Generated APKs therefore need no {@code resources.arsc} (which would require aapt2), while
 * the IDE can still render the XML itself for the live preview.
 */
public final class LayoutCompiler {

    public static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";

    public static final class Result {
        public final List<File> files = new ArrayList<File>();
        public final List<String> warnings = new ArrayList<String>();
        public final Map<String, Integer> ids = new LinkedHashMap<String, Integer>();
        public final List<String> layouts = new ArrayList<String>();
    }

    private final File projectDir;
    private final File genDir;
    private final ProjectConfig cfg;
    private final Log log;
    private final Map<String, String> strings = new HashMap<String, String>();
    private final LinkedHashSet<String> idNames = new LinkedHashSet<String>();
    private final Map<String, Integer> ids = new LinkedHashMap<String, Integer>();
    private final Map<String, Integer> layoutIds = new LinkedHashMap<String, Integer>();
    private final List<String> warnings = new ArrayList<String>();
    private final ResCollector res;
    private int nextId = 0x7f0a0001;
    private int nextLayout = 0x7f0b0001;

    private LayoutCompiler(File projectDir, ProjectConfig cfg, File genDir, Log log, ResCollector res) {
        this.projectDir = projectDir;
        this.cfg = cfg;
        this.genDir = genDir;
        this.log = log;
        this.res = res;
    }

    public static Result run(File projectDir, ProjectConfig cfg, File genDir, Log log) throws Exception {
        return run(projectDir, cfg, genDir, log, null);
    }

    public static Result run(File projectDir, ProjectConfig cfg, File genDir, Log log,
                             ResCollector res) throws Exception {
        LayoutCompiler c = new LayoutCompiler(projectDir, cfg, genDir, log, res);
        return c.run();
    }

    private Result run() throws Exception {
        loadStrings();
        File layoutDir = new File(projectDir, "res/layout");
        List<File> layoutFiles = new ArrayList<File>();
        if (layoutDir.isDirectory()) {
            File[] kids = layoutDir.listFiles();
            if (kids != null) {
                java.util.Arrays.sort(kids);
                for (File f : kids) {
                    if (f.isFile() && f.getName().endsWith(".xml")) {
                        layoutFiles.add(f);
                    }
                }
            }
        }

        Map<String, Document> docs = new LinkedHashMap<String, Document>();
        for (File f : layoutFiles) {
            String name = f.getName().substring(0, f.getName().length() - 4);
            try {
                Document doc = parse(f);
                docs.put(name, doc);
                collectIds(doc.getDocumentElement());
                layoutIds.put(name, nextLayout++);
            } catch (Exception e) {
                warnings.add("无法解析布局 " + f.getName() + ": " + e.getMessage());
            }
        }
        for (String name : idNames) {
            ids.put(name, nextId++);
        }

        Result r = new Result();
        r.ids.putAll(ids);
        r.layouts.addAll(layoutIds.keySet());
        r.warnings.addAll(warnings);

        File pkgDir = new File(genDir, cfg.packageName.replace('.', '/'));
        pkgDir.mkdirs();
        File rJava = new File(pkgDir, "R.java");
        Io.writeText(rJava, generateR());
        r.files.add(rJava);

        if ("console".equals(cfg.type)) {
            File console = new File(pkgDir, "PfConsole.java");
            Io.writeText(console, generateConsole());
            r.files.add(console);
        } else {
            File ui = new File(pkgDir, "Ui.java");
            Io.writeText(ui, generateUi(docs));
            r.files.add(ui);
        }

        for (String w : warnings) {
            if (log != null) {
                log.log("提示: " + w);
            }
        }
        if (log != null) {
            log.log("布局: " + (layoutIds.isEmpty() ? "无" : layoutIds.keySet().toString())
                    + "，资源 id: " + ids.size() + " 个");
        }
        return r;
    }

    /* -------------------------------- input -------------------------------- */

    private void loadStrings() throws Exception {
        File f = new File(projectDir, "res/values/strings.xml");
        if (!f.isFile()) {
            return;
        }
        Document doc = parse(f);
        NodeList nodes = doc.getElementsByTagName("string");
        for (int i = 0; i < nodes.getLength(); i++) {
            Element e = (Element) nodes.item(i);
            String name = e.getAttribute("name");
            if (name != null && name.length() > 0) {
                strings.put(name, e.getTextContent());
            }
        }
    }

    private static Document parse(File f) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(true);
        DocumentBuilder db = dbf.newDocumentBuilder();
        return db.parse(f);
    }

    private void collectIds(Element el) {
        NamedNodeMap map = el.getAttributes();
        if (map != null) {
            for (int i = 0; i < map.getLength(); i++) {
                Node a = map.item(i);
                if ("id".equals(a.getLocalName()) || "id".equals(a.getNodeName())) {
                    String id = parseIdName(a.getNodeValue());
                    if (id != null) {
                        idNames.add(id);
                    }
                }
            }
        }
        for (Element kid : kids(el)) {
            collectIds(kid);
        }
    }

    static String parseIdName(String v) {
        if (v == null) {
            return null;
        }
        v = v.trim();
        if (v.startsWith("@+id/")) {
            return v.substring(5);
        }
        if (v.startsWith("@id/")) {
            return v.substring(4);
        }
        return null;
    }

    private static List<Element> kids(Element el) {
        List<Element> out = new ArrayList<Element>();
        NodeList nl = el.getChildNodes();
        for (int i = 0; i < nl.getLength(); i++) {
            Node n = nl.item(i);
            if (n.getNodeType() == Node.ELEMENT_NODE) {
                out.add((Element) n);
            }
        }
        return out;
    }

    private static String tag(Element el) {
        String t = el.getLocalName();
        if (t == null || t.length() == 0) {
            t = el.getNodeName();
        }
        int colon = t.indexOf(':');
        return colon >= 0 ? t.substring(colon + 1) : t;
    }

    /** android namespace attributes, key = local name. */
    private static Map<String, String> attrs(Element el) {
        Map<String, String> out = new LinkedHashMap<String, String>();
        NamedNodeMap map = el.getAttributes();
        for (int i = 0; i < map.getLength(); i++) {
            Node a = map.item(i);
            String name = a.getNodeName();
            if (name.startsWith("xmlns")) {
                continue;
            }
            if (ANDROID_NS.equals(a.getNamespaceURI())) {
                out.put(a.getLocalName(), a.getNodeValue());
            } else if (!name.contains(":")) {
                out.put(name, a.getNodeValue());
            }
        }
        return out;
    }

    /* -------------------------------- codegen -------------------------------- */

    private String generateR() {
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(cfg.packageName).append(";\n\n");
        sb.append("/** 自动生成，请勿修改。 */\n");
        sb.append("public final class R {\n");
        sb.append("    public static final class id {\n");
        for (Map.Entry<String, Integer> e : ids.entrySet()) {
            sb.append("        public static final int ").append(e.getKey()).append(" = ")
                    .append(String.format(Locale.US, "0x%08x", e.getValue())).append(";\n");
        }
        sb.append("    }\n");
        sb.append("    public static final class layout {\n");
        for (Map.Entry<String, Integer> e : layoutIds.entrySet()) {
            sb.append("        public static final int ").append(e.getKey()).append(" = ")
                    .append(String.format(Locale.US, "0x%08x", e.getValue())).append(";\n");
        }
        sb.append("    }\n");
        if (res != null && !res.table.isEmpty()) {
            // group by resource type, keep a stable order
            Map<String, List<Map.Entry<String, Integer>>> byType =
                    new LinkedHashMap<String, List<Map.Entry<String, Integer>>>();
            for (Map.Entry<String, Integer> e : res.table.ids().entrySet()) {
                String type = e.getKey().substring(0, e.getKey().indexOf('/'));
                List<Map.Entry<String, Integer>> list = byType.get(type);
                if (list == null) {
                    list = new ArrayList<Map.Entry<String, Integer>>();
                    byType.put(type, list);
                }
                list.add(e);
            }
            for (Map.Entry<String, List<Map.Entry<String, Integer>>> group : byType.entrySet()) {
                sb.append("    public static final class ").append(group.getKey()).append(" {\n");
                for (Map.Entry<String, Integer> e : group.getValue()) {
                    String name = e.getKey().substring(e.getKey().indexOf('/') + 1);
                    sb.append("        public static final int ").append(name).append(" = ")
                            .append(String.format(Locale.US, "0x%08x", e.getValue())).append(";\n");
                }
                sb.append("    }\n");
            }
        }
        sb.append("}\n");
        return sb.toString();
    }

    private String generateUi(Map<String, Document> docs) {
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(cfg.packageName).append(";\n\n");
        sb.append("/**\n");
        sb.append(" * 自动生成：由 res/layout/*.xml 转译而来的界面构建代码。\n");
        sb.append(" * 修改 XML 后重新构建即可，无需手改此文件。\n");
        sb.append(" */\n");
        sb.append("public final class Ui {\n\n");
        sb.append("    static int dp(android.content.Context c, float v) {\n");
        sb.append("        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);\n");
        sb.append("    }\n\n");
        sb.append("    static int sp(android.content.Context c, float v) {\n");
        sb.append("        return (int) (v * c.getResources().getDisplayMetrics().scaledDensity + 0.5f);\n");
        sb.append("    }\n\n");

        String main = docs.containsKey(cfg.mainLayout) ? cfg.mainLayout
                : (docs.isEmpty() ? null : docs.keySet().iterator().next());
        if (main != null) {
            sb.append("    /** 主界面 = res/layout/").append(main).append(".xml */\n");
            sb.append("    public static android.view.View build(final android.content.Context c) {\n");
            sb.append("        return build_").append(method(main)).append("(c);\n");
            sb.append("    }\n\n");
        }
        sb.append("    public static android.view.View build(final android.content.Context c, int layoutId) {\n");
        for (String name : docs.keySet()) {
            sb.append("        if (layoutId == R.layout.").append(name).append(") return build_")
                    .append(method(name)).append("(c);\n");
        }
        sb.append("        return null;\n");
        sb.append("    }\n\n");

        for (Map.Entry<String, Document> e : docs.entrySet()) {
            sb.append("    public static android.view.View build_").append(method(e.getKey()))
                    .append("(final android.content.Context c) {\n");
            Map<Element, String> vars = new HashMap<Element, String>();
            Map<String, String> idVars = new HashMap<String, String>();
            int[] counter = {0};
            assignVars(e.getValue().getDocumentElement(), vars, idVars, counter);
            emit(sb, e.getValue().getDocumentElement(), vars, idVars, null, null, 0);
            sb.append("        return ").append(vars.get(e.getValue().getDocumentElement())).append(";\n");
            sb.append("    }\n\n");
        }
        sb.append("}\n");
        return sb.toString();
    }

    private String generateConsole() {
        String mainClass = cfg.mainClass == null || cfg.mainClass.trim().length() == 0
                ? cfg.packageName + ".Main" : cfg.mainClass.trim();
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(cfg.packageName).append(";\n\n");
        sb.append("/** 自动生成：控制台程序的外壳 Activity，负责运行 main() 并显示输出。 */\n");
        sb.append("public class PfConsole extends android.app.Activity {\n\n");
        sb.append("    private final StringBuilder out = new StringBuilder();\n");
        sb.append("    private android.widget.TextView text;\n");
        sb.append("    private boolean running = true;\n\n");
        sb.append("    @Override\n");
        sb.append("    protected void onCreate(android.os.Bundle b) {\n");
        sb.append("        super.onCreate(b);\n");
        sb.append("        int pad = (int) (12 * getResources().getDisplayMetrics().density);\n");
        sb.append("        android.widget.ScrollView scroll = new android.widget.ScrollView(this);\n");
        sb.append("        text = new android.widget.TextView(this);\n");
        sb.append("        text.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f);\n");
        sb.append("        text.setTypeface(android.graphics.Typeface.MONOSPACE);\n");
        sb.append("        text.setTextColor(0xFFE6EDF3);\n");
        sb.append("        text.setPadding(pad, pad, pad, pad);\n");
        sb.append("        text.setTextIsSelectable(true);\n");
        sb.append("        scroll.setBackgroundColor(0xFF0B0E13);\n");
        sb.append("        scroll.addView(text);\n");
        sb.append("        setContentView(scroll);\n\n");
        sb.append("        final java.io.PrintStream ps = new java.io.PrintStream(new java.io.OutputStream() {\n");
        sb.append("            @Override public void write(int b) { append(new String(new char[]{(char) b})); }\n");
        sb.append("            @Override public void write(byte[] b, int off, int len) { append(new String(b, off, len)); }\n");
        sb.append("        }, true);\n");
        sb.append("        System.setOut(ps);\n");
        sb.append("        System.setErr(ps);\n\n");
        sb.append("        final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());\n");
        sb.append("        new Thread(new Runnable() {\n");
        sb.append("            @Override public void run() {\n");
        sb.append("                int code = 0;\n");
        sb.append("                try {\n");
        sb.append("                    java.lang.reflect.Method m = Class.forName(\"").append(mainClass)
                .append("\").getMethod(\"main\", String[].class);\n");
        sb.append("                    m.invoke(null, (Object) new String[0]);\n");
        sb.append("                } catch (java.lang.reflect.InvocationTargetException e) {\n");
        sb.append("                    e.getCause().printStackTrace(ps);\n");
        sb.append("                    code = 1;\n");
        sb.append("                } catch (Throwable t) {\n");
        sb.append("                    t.printStackTrace(ps);\n");
        sb.append("                    code = 1;\n");
        sb.append("                }\n");
        sb.append("                ps.flush();\n");
        sb.append("                final int fc = code;\n");
        sb.append("                h.post(new Runnable() { @Override public void run() {\n");
        sb.append("                    running = false;\n");
        sb.append("                    append(fc == 0 ? \"\\n[程序结束]\" : \"\\n[异常结束]\");\n");
        sb.append("                }});\n");
        sb.append("            }\n");
        sb.append("        }).start();\n");
        sb.append("        h.post(new Runnable() { @Override public void run() {\n");
        sb.append("            if (!running) return;\n");
        sb.append("            render();\n");
        sb.append("            h.postDelayed(this, 150);\n");
        sb.append("        }});\n");
        sb.append("    }\n\n");
        sb.append("    private void append(String s) {\n");
        sb.append("        synchronized (out) { out.append(s); }\n");
        sb.append("    }\n\n");
        sb.append("    private void render() {\n");
        sb.append("        String s;\n");
        sb.append("        synchronized (out) { s = out.toString(); }\n");
        sb.append("        if (text != null && !s.equals(text.getText().toString())) {\n");
        sb.append("            text.setText(s);\n");
        sb.append("        }\n");
        sb.append("    }\n");
        sb.append("}\n");
        return sb.toString();
    }

    private static String method(String layoutName) {
        return layoutName.replace('-', '_');
    }

    private void assignVars(Element el, Map<Element, String> vars, Map<String, String> idVars, int[] counter) {
        String var = "v" + (counter[0]++);
        vars.put(el, var);
        Map<String, String> a = attrs(el);
        String id = parseIdName(a.get("id"));
        if (id != null) {
            idVars.put(id, var);
        }
        for (Element kid : kids(el)) {
            assignVars(kid, vars, idVars, counter);
        }
    }

    private void emit(StringBuilder sb, Element el, Map<Element, String> vars,
                      Map<String, String> idVars, String parentVar, String parentTag, int depth) {
        String indent = spaces(depth);
        String t = tag(el);
        if ("include".equals(t)) {
            if (parentVar != null) {
                String layout = attrs(el).get("layout");
                if (layout != null && layout.startsWith("@layout/")) {
                    sb.append(indent).append(parentVar).append(".addView(build_")
                            .append(method(layout.substring(8))).append("(c));\n");
                }
            }
            return;
        }
        if ("space".equals(t)) {
            t = "Space";
        }
        String type = viewClass(t);
        String var = vars.get(el);
        Map<String, String> a = attrs(el);
        sb.append(indent).append(type).append(' ').append(var).append(" = new ").append(type).append("(c);\n");

        String idName = parseIdName(a.get("id"));
        if (idName != null) {
            sb.append(indent).append(var).append(".setId(R.id.").append(idName).append(");\n");
        }
        setters(sb, var, type, t, a, indent);

        for (Element kid : kids(el)) {
            emit(sb, kid, vars, idVars, var, t, depth + 1);
        }

        if (parentVar != null) {
            String lp = paramsClass(parentTag);
            String w = dimExpr(a.get("layout_width"), "-2");
            String h = dimExpr(a.get("layout_height"), "-2");
            String lpVar = "lp_" + var;
            sb.append(indent).append(lp).append(' ').append(lpVar).append(" = new ").append(lp).append('(')
                    .append(w).append(", ").append(h).append(");\n");
            String margins = marginsExpr(a);
            if (margins != null) {
                sb.append(indent).append(lpVar).append(".setMargins(").append(margins).append(");\n");
            }
            String weight = a.get("layout_weight");
            if (weight != null && lp.endsWith("LinearLayout.LayoutParams")) {
                try {
                    sb.append(indent).append(lpVar).append(".weight = ").append(Float.parseFloat(weight.trim()))
                            .append("f;\n");
                } catch (NumberFormatException ignored) {
                }
            }
            String lgravity = a.get("layout_gravity");
            if (lgravity != null && (lp.endsWith("LinearLayout.LayoutParams") || lp.endsWith("FrameLayout.LayoutParams"))) {
                sb.append(indent).append(lpVar).append(".gravity = ").append(gravityExpr(lgravity)).append(";\n");
            }
            if (lp.endsWith("RelativeLayout.LayoutParams")) {
                emitRelativeRules(sb, lpVar, a, idVars, indent);
            }
            sb.append(indent).append(parentVar).append(".addView(").append(var).append(", ").append(lpVar)
                    .append(");\n");
        }
    }

    private void emitRelativeRules(StringBuilder sb, String lpVar, Map<String, String> a,
                                   Map<String, String> idVars, String indent) {
        String[][] simple = {
                {"layout_centerInParent", "CENTER_IN_PARENT"},
                {"layout_centerHorizontal", "CENTER_HORIZONTAL"},
                {"layout_centerVertical", "CENTER_VERTICAL"},
                {"layout_alignParentTop", "ALIGN_PARENT_TOP"},
                {"layout_alignParentBottom", "ALIGN_PARENT_BOTTOM"},
                {"layout_alignParentLeft", "ALIGN_PARENT_LEFT"},
                {"layout_alignParentRight", "ALIGN_PARENT_RIGHT"},
                {"layout_alignParentStart", "ALIGN_PARENT_START"},
                {"layout_alignParentEnd", "ALIGN_PARENT_END"},
        };
        for (String[] pair : simple) {
            String v = a.get(pair[0]);
            if (v == null) {
                continue;
            }
            if ("false".equalsIgnoreCase(v.trim())) {
                sb.append(indent).append(lpVar).append(".addRule(android.widget.RelativeLayout.")
                        .append(pair[1]).append(", 0);\n");
            } else {
                sb.append(indent).append(lpVar).append(".addRule(android.widget.RelativeLayout.")
                        .append(pair[1]).append(");\n");
            }
        }
        String[][] ref = {
                {"layout_below", "BELOW"},
                {"layout_above", "ABOVE"},
                {"layout_toRightOf", "RIGHT_OF"},
                {"layout_toLeftOf", "LEFT_OF"},
                {"layout_toEndOf", "END_OF"},
                {"layout_toStartOf", "START_OF"},
                {"layout_alignTop", "ALIGN_TOP"},
                {"layout_alignBottom", "ALIGN_BOTTOM"},
                {"layout_alignLeft", "ALIGN_LEFT"},
                {"layout_alignRight", "ALIGN_RIGHT"},
                {"layout_alignStart", "ALIGN_START"},
                {"layout_alignEnd", "ALIGN_END"},
        };
        for (String[] pair : ref) {
            String v = a.get(pair[0]);
            String id = parseIdName(v);
            if (id == null) {
                continue;
            }
            if (ids.containsKey(id)) {
                sb.append(indent).append(lpVar).append(".addRule(android.widget.RelativeLayout.")
                        .append(pair[1]).append(", R.id.").append(id).append(");\n");
            }
        }
    }

    private void setters(StringBuilder sb, String var, String type, String tag,
                         Map<String, String> a, String indent) {
        boolean textual = isTextual(type);
        boolean progress = isProgress(type);
        boolean image = isImage(type);
        String padL = null, padT = null, padR = null, padB = null;

        for (Map.Entry<String, String> e : a.entrySet()) {
            String k = e.getKey();
            String v = e.getValue();
            if (k.startsWith("layout_") || "id".equals(k)) {
                continue;
            }
            if ("padding".equals(k)) {
                padL = padT = padR = padB = padExpr(v);
            } else if ("paddingLeft".equals(k) || "paddingStart".equals(k)) {
                padL = padExpr(v);
            } else if ("paddingTop".equals(k)) {
                padT = padExpr(v);
            } else if ("paddingRight".equals(k) || "paddingEnd".equals(k)) {
                padR = padExpr(v);
            } else if ("paddingBottom".equals(k)) {
                padB = padExpr(v);
            } else if ("text".equals(k)) {
                if (textual) {
                    sb.append(indent).append(var).append(".setText(").append(strExpr(v)).append(");\n");
                }
            } else if ("hint".equals(k)) {
                if (textual) {
                    sb.append(indent).append(var).append(".setHint(").append(strExpr(v)).append(");\n");
                }
            } else if ("textSize".equals(k)) {
                if (textual) {
                    String raw = dimenRaw(v);
                    float size = num(raw, 14f);
                    String unit = raw.trim().toLowerCase(Locale.US).endsWith("dp")
                            || raw.trim().toLowerCase(Locale.US).endsWith("dip")
                            ? "DIP" : "SP";
                    sb.append(indent).append(var).append(".setTextSize(android.util.TypedValue.COMPLEX_UNIT_")
                            .append(unit).append(", ").append(size).append("f);\n");
                }
            } else if ("textColor".equals(k)) {
                if (textual) {
                    sb.append(indent).append(var).append(".setTextColor(").append(colorExpr(v)).append(");\n");
                }
            } else if ("textStyle".equals(k)) {
                if (textual) {
                    String lv = v.toLowerCase(Locale.US);
                    String tf = "android.graphics.Typeface.NORMAL";
                    if (lv.contains("bold") && lv.contains("italic")) {
                        tf = "android.graphics.Typeface.BOLD_ITALIC";
                    } else if (lv.contains("bold")) {
                        tf = "android.graphics.Typeface.BOLD";
                    } else if (lv.contains("italic")) {
                        tf = "android.graphics.Typeface.ITALIC";
                    }
                    sb.append(indent).append(var).append(".setTypeface(null, ").append(tf).append(");\n");
                }
            } else if ("textAllCaps".equals(k) || "allCaps".equals(k)) {
                if (textual) {
                    sb.append(indent).append(var).append(".setAllCaps(").append(bool(v)).append(");\n");
                }
            } else if ("gravity".equals(k)) {
                sb.append(indent).append(var).append(".setGravity(").append(gravityExpr(v)).append(");\n");
            } else if ("background".equals(k)) {
                sb.append(indent).append(var).append('.').append(backgroundCall(v)).append(";\n");
            } else if ("orientation".equals(k) && "LinearLayout".equals(tag)) {
                sb.append(indent).append(var).append(".setOrientation(")
                        .append("horizontal".equalsIgnoreCase(v.trim()) ? "0" : "1").append(");\n");
            } else if ("checked".equals(k)) {
                sb.append(indent).append(var).append(".setChecked(").append(bool(v)).append(");\n");
            } else if ("enabled".equals(k)) {
                sb.append(indent).append(var).append(".setEnabled(").append(bool(v)).append(");\n");
            } else if ("clickable".equals(k)) {
                sb.append(indent).append(var).append(".setClickable(").append(bool(v)).append(");\n");
            } else if ("visibility".equals(k)) {
                String lv = v.trim().toLowerCase(Locale.US);
                int vis = "gone".equals(lv) ? 8 : ("invisible".equals(lv) ? 4 : 0);
                sb.append(indent).append(var).append(".setVisibility(").append(vis).append(");\n");
            } else if ("alpha".equals(k)) {
                sb.append(indent).append(var).append(".setAlpha(").append(num(v, 1f)).append("f);\n");
            } else if ("elevation".equals(k)) {
                sb.append(indent).append(var).append(".setElevation(dp(c, ").append(num(v, 0f)).append("f));\n");
            } else if ("rotation".equals(k)) {
                sb.append(indent).append(var).append(".setRotation(").append(num(v, 0f)).append("f);\n");
            } else if ("src".equals(k)) {
                if (image) {
                    String expr = drawableArg(v);
                    if (expr != null) {
                        sb.append(indent).append(var).append(".setImageResource(").append(expr).append(");\n");
                    }
                }
            } else if ("scaleType".equals(k)) {
                if (image) {
                    sb.append(indent).append(var).append(".setScaleType(android.widget.ImageView.ScaleType.")
                            .append(scaleType(v)).append(");\n");
                }
            } else if ("progress".equals(k)) {
                if (progress) {
                    sb.append(indent).append(var).append(".setProgress(").append((int) num(v, 0f)).append(");\n");
                }
            } else if ("max".equals(k)) {
                if (progress) {
                    sb.append(indent).append(var).append(".setMax(").append((int) num(v, 100f)).append(");\n");
                }
            } else if ("indeterminate".equals(k)) {
                if (progress) {
                    sb.append(indent).append(var).append(".setIndeterminate(").append(bool(v)).append(");\n");
                }
            } else if ("singleLine".equals(k)) {
                if (textual) {
                    sb.append(indent).append(var).append(".setSingleLine(").append(bool(v)).append(");\n");
                }
            } else if ("maxLines".equals(k)) {
                if (textual) {
                    sb.append(indent).append(var).append(".setMaxLines(").append((int) num(v, 1f)).append(");\n");
                }
            } else if ("inputType".equals(k)) {
                if (textual) {
                    sb.append(indent).append(var).append(".setInputType(").append(inputType(v)).append(");\n");
                }
            } else if ("onClick".equals(k)) {
                emitOnClick(sb, var, v, indent);
            } else if ("contentDescription".equals(k)) {
                sb.append(indent).append(var).append(".setContentDescription(").append(strExpr(v)).append(");\n");
            } else if ("tag".equals(k)) {
                sb.append(indent).append(var).append(".setTag(").append(strExpr(v)).append(");\n");
            } else if ("minWidth".equals(k)) {
                sb.append(indent).append(var).append(".setMinimumWidth(dp(c, ").append(num(v, 0f)).append("f));\n");
            } else if ("minHeight".equals(k)) {
                sb.append(indent).append(var).append(".setMinimumHeight(dp(c, ").append(num(v, 0f)).append("f));\n");
            } else if ("lineSpacingExtra".equals(k)) {
                if (textual) {
                    sb.append(indent).append(var).append(".setLineSpacing(dp(c, ").append(num(v, 0f))
                            .append("f), 1f);\n");
                }
            } else if ("letterSpacing".equals(k)) {
                if (textual) {
                    sb.append(indent).append(var).append(".setLetterSpacing(").append(num(v, 0f)).append("f);\n");
                }
            } else if ("fontFamily".equals(k) || "ellipsize".equals(k) || "textCursorDrawable".equals(k)
                    || "importantForAccessibility".equals(k) || "fitsSystemWindows".equals(k)) {
                warn("暂不支持属性 " + k);
            } else {
                warn("暂不支持属性 " + k + "（已忽略）");
            }
        }
        if (padL != null || padT != null || padR != null || padB != null) {
            sb.append(indent).append(var).append(".setPadding(")
                    .append(padL == null ? "0" : padL).append(", ").append(padT == null ? "0" : padT).append(", ")
                    .append(padR == null ? "0" : padR).append(", ").append(padB == null ? "0" : padB)
                    .append(");\n");
        }
    }

    private void emitOnClick(StringBuilder sb, String var, String methodName, String indent) {
        sb.append(indent).append(var).append(".setOnClickListener(new android.view.View.OnClickListener() {\n");
        sb.append(indent).append("    @Override public void onClick(android.view.View view) {\n");
        sb.append(indent).append("        try {\n");
        sb.append(indent).append("            java.lang.reflect.Method m = c.getClass().getMethod(\"")
                .append(methodName.trim()).append("\", android.view.View.class);\n");
        sb.append(indent).append("            m.invoke(c, view);\n");
        sb.append(indent).append("        } catch (Throwable t) { t.printStackTrace(); }\n");
        sb.append(indent).append("    }\n");
        sb.append(indent).append("});\n");
    }

    /* ------------------------------- helpers -------------------------------- */

    private void warn(String w) {
        if (!warnings.contains(w)) {
            warnings.add(w);
        }
    }

    private static String spaces(int depth) {
        StringBuilder sb = new StringBuilder();
        sb.append("        ");
        for (int i = 0; i < depth; i++) {
            sb.append("    ");
        }
        return sb.toString();
    }

    static String viewClass(String tag) {
        if (tag.contains(".")) {
            return tag;
        }
        if ("View".equals(tag)) {
            return "android.view.View";
        }
        if ("SurfaceView".equals(tag) || "TextureView".equals(tag)) {
            return "android.view." + tag;
        }
        if ("WebView".equals(tag)) {
            return "android.webkit.WebView";
        }
        return "android.widget." + tag;
    }

    static String paramsClass(String parentTag) {
        if (parentTag == null) {
            return "android.view.ViewGroup.MarginLayoutParams";
        }
        if ("LinearLayout".equals(parentTag)) {
            return "android.widget.LinearLayout.LayoutParams";
        }
        if ("RelativeLayout".equals(parentTag)) {
            return "android.widget.RelativeLayout.LayoutParams";
        }
        if ("FrameLayout".equals(parentTag) || "ScrollView".equals(parentTag)
                || "HorizontalScrollView".equals(parentTag)) {
            return "android.widget.FrameLayout.LayoutParams";
        }
        if ("TableRow".equals(parentTag)) {
            return "android.widget.TableRow.LayoutParams";
        }
        if ("TableLayout".equals(parentTag)) {
            return "android.widget.TableLayout.LayoutParams";
        }
        if ("RadioGroup".equals(parentTag)) {
            return "android.widget.RadioGroup.LayoutParams";
        }
        return "android.view.ViewGroup.MarginLayoutParams";
    }

    private static boolean isTextual(String type) {
        String[] names = {"TextView", "EditText", "Button", "CheckBox", "RadioButton", "Switch",
                "ToggleButton", "CheckedTextView", "AutoCompleteTextView", "TextInputEditText"};
        for (String n : names) {
            if (type.endsWith("." + n) || type.equals("android.widget." + n)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isProgress(String type) {
        return type.endsWith("ProgressBar") || type.endsWith("SeekBar") || type.endsWith("RatingBar");
    }

    private static boolean isImage(String type) {
        return type.endsWith("ImageView") || type.endsWith("ImageButton");
    }

    private static String bool(String v) {
        return "true".equalsIgnoreCase(v.trim()) ? "true" : "false";
    }

    private static float num(String v, float def) {
        if (v == null) {
            return def;
        }
        String s = v.trim().toLowerCase(Locale.US);
        for (String unit : new String[]{"dp", "dip", "sp", "px", "pt", "in", "mm"}) {
            if (s.endsWith(unit)) {
                s = s.substring(0, s.length() - unit.length()).trim();
                break;
            }
        }
        try {
            return Float.parseFloat(s);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** resolves {@code @dimen/x} to its raw value ("16dp"), leaving anything else untouched. */
    private String dimenRaw(String v) {
        if (v == null) {
            return null;
        }
        String s = v.trim();
        if (s.startsWith("@dimen/") && res != null) {
            String val = res.dimens.get(s.substring(7));
            if (val != null) {
                return val;
            }
            warn("找不到尺寸资源 " + s);
            return "0dp";
        }
        return v;
    }

    /** padding value as a px expression. */
    private String padExpr(String v) {
        String s = dimenRaw(v).trim().toLowerCase(Locale.US);
        if (s.endsWith("px")) {
            try {
                return String.valueOf((int) Float.parseFloat(s.substring(0, s.length() - 2).trim()));
            } catch (NumberFormatException e) {
                return "0";
            }
        }
        return "dp(c, " + num(s, 0f) + "f)";
    }

    private String dimExpr(String v, String def) {
        if (v == null) {
            return def;
        }
        String s = dimenRaw(v).trim();
        String lv = s.toLowerCase(Locale.US);
        if ("match_parent".equals(lv) || "fill_parent".equals(lv)) {
            return "-1";
        }
        if ("wrap_content".equals(lv)) {
            return "-2";
        }
        if (lv.endsWith("px")) {
            try {
                return String.valueOf((int) Float.parseFloat(lv.substring(0, lv.length() - 2).trim()));
            } catch (NumberFormatException e) {
                return def;
            }
        }
        return "dp(c, " + num(s, 0f) + "f)";
    }

    private String marginsExpr(Map<String, String> a) {
        String all = a.get("layout_margin");
        String l = firstNonNull(a.get("layout_marginLeft"), a.get("layout_marginStart"));
        String t = a.get("layout_marginTop");
        String r = firstNonNull(a.get("layout_marginRight"), a.get("layout_marginEnd"));
        String b = a.get("layout_marginBottom");
        if (all == null && l == null && t == null && r == null && b == null) {
            return null;
        }
        String def = all != null ? all : "0dp";
        String top = dimExpr(t != null ? t : def, "0");
        String right = dimExpr(r != null ? r : def, "0");
        String bottom = dimExpr(b != null ? b : def, "0");
        String left = dimExpr(l != null ? l : def, "0");
        return left + ", " + top + ", " + right + ", " + bottom;
    }

    private static String firstNonNull(String a, String b) {
        return a != null ? a : b;
    }

    private String strExpr(String v) {
        if (v == null) {
            return "\"\"";
        }
        String s = v.trim();
        if (s.startsWith("@string/")) {
            String name = s.substring(8);
            if (res != null && res.id("string", name) != 0) {
                return "c.getString(R.string." + name + ")";
            }
            String val = strings.get(name);
            if (val != null) {
                return quote(val);
            }
            warn("找不到字符串资源 @string/" + name + "，已直接显示名称");
            return quote(name);
        }
        if (s.startsWith("@") && !s.startsWith("@android:")) {
            String name = s.substring(1);
            int slash = name.lastIndexOf('/');
            if (slash >= 0) {
                name = name.substring(slash + 1);
            }
            warn("资源引用 " + s + " 不能直接当文字用（已显示名称）");
            return quote(name);
        }
        if (s.startsWith("@android:string/")) {
            return quote(s.substring(15));
        }
        return quote(s);
    }

    private static String quote(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                default:
                    sb.append(ch);
            }
        }
        return sb.append('"').toString();
    }

    /** Java expression for an image resource id, or null when it cannot be resolved. */
    private String drawableArg(String v) {
        if (v == null) {
            return null;
        }
        String s = v.trim();
        if (s.startsWith("@drawable/") || s.startsWith("@mipmap/")) {
            String type = s.substring(1, s.indexOf('/'));
            String name = s.substring(s.indexOf('/') + 1);
            int id = res == null ? 0 : res.id(type, name);
            if (id != 0) {
                return "R." + type + "." + name;
            }
            warn("找不到图片资源 " + s + "（请把它放进 res/" + type + "/ ）");
            return null;
        }
        if (s.startsWith("@android:drawable/")) {
            warn("暂不支持系统图片 " + s);
            return null;
        }
        return null;
    }

    /** the full setter call for android:background, honouring colour / drawable / mipmap. */
    private String backgroundCall(String v) {
        if (v == null) {
            return "setBackgroundColor(0)";
        }
        String s = v.trim();
        if (s.startsWith("@drawable/") || s.startsWith("@mipmap/")) {
            String expr = drawableArg(s);
            if (expr != null) {
                return "setBackgroundResource(" + expr + ")";
            }
            return "setBackgroundColor(0)";
        }
        if (s.startsWith("@color/")) {
            String name = s.substring(7);
            int id = res == null ? 0 : res.id("color", name);
            if (id != 0) {
                return "setBackgroundColor(c.getColor(R.color." + name + "))";
            }
            warn("找不到颜色资源 " + s);
            return "setBackgroundColor(0)";
        }
        return "setBackgroundColor(" + colorExpr(s) + ")";
    }

    private static String scaleType(String v) {
        String s = v.trim();
        if ("centerCrop".equals(s)) {
            return "CENTER_CROP";
        }
        if ("centerInside".equals(s)) {
            return "CENTER_INSIDE";
        }
        if ("fitXY".equals(s)) {
            return "FIT_XY";
        }
        if ("fitStart".equals(s)) {
            return "FIT_START";
        }
        if ("fitEnd".equals(s)) {
            return "FIT_END";
        }
        if ("matrix".equals(s)) {
            return "MATRIX";
        }
        return "FIT_CENTER";
    }

    private static String inputType(String v) {
        String s = v.trim().toLowerCase(Locale.US);
        int type = 0;
        if (s.contains("number")) {
            type |= 0x00000002;
            if (s.contains("decimal")) {
                type |= 0x00002000;
            }
        }
        if (s.contains("phone")) {
            type |= 0x00000003;
        }
        if (s.contains("textpassword") || s.contains("password")) {
            type |= 0x00000081;
        }
        if (s.contains("textemailaddress") || s.contains("email")) {
            type |= 0x00000021;
        }
        if (s.contains("multiline")) {
            type |= 0x00020000;
        }
        if (type == 0) {
            type = 0x00000001;
        }
        return String.valueOf(type);
    }

    private String colorExpr(String v) {
        if (v == null) {
            return "0";
        }
        String s = v.trim();
        if (s.startsWith("@color/")) {
            String name = s.substring(7);
            int id = res == null ? 0 : res.id("color", name);
            if (id != 0) {
                return "c.getColor(R.color." + name + ")";
            }
            warn("找不到颜色资源 " + s);
            return "0";
        }
        if (s.startsWith("#")) {
            String hex = s.substring(1);
            if (hex.length() == 3) {
                char r = hex.charAt(0), g = hex.charAt(1), b = hex.charAt(2);
                hex = "" + r + r + g + g + b + b;
            }
            if (hex.length() == 6) {
                hex = "FF" + hex;
            }
            if (hex.length() == 8) {
                try {
                    return String.format(Locale.US, "0x%08X", Long.parseLong(hex, 16));
                } catch (NumberFormatException e) {
                    return "0";
                }
            }
            return "0";
        }
        if (s.startsWith("@android:color/")) {
            String name = s.substring(15);
            if ("transparent".equals(name)) {
                return "0x00000000";
            }
            if ("white".equals(name)) {
                return "0xFFFFFFFF";
            }
            if ("black".equals(name)) {
                return "0xFF000000";
            }
        }
        switch (s.toLowerCase(Locale.US)) {
            case "white":
                return "0xFFFFFFFF";
            case "black":
                return "0xFF000000";
            case "red":
                return "0xFFFF0000";
            case "green":
                return "0xFF00FF00";
            case "blue":
                return "0xFF0000FF";
            case "gray":
            case "grey":
                return "0xFF888888";
            case "lightgray":
                return "0xFFCCCCCC";
            case "darkgray":
                return "0xFF444444";
            case "yellow":
                return "0xFFFFFF00";
            case "cyan":
                return "0xFF00FFFF";
            case "magenta":
                return "0xFFFF00FF";
            case "transparent":
                return "0x00000000";
            default:
                return "0";
        }
    }

    static String gravityExpr(String v) {
        StringBuilder sb = new StringBuilder();
        for (String part : v.split("\\|")) {
            String p = part.trim();
            String c = null;
            switch (p) {
                case "center":
                    c = "CENTER";
                    break;
                case "center_vertical":
                    c = "CENTER_VERTICAL";
                    break;
                case "center_horizontal":
                    c = "CENTER_HORIZONTAL";
                    break;
                case "top":
                    c = "TOP";
                    break;
                case "bottom":
                    c = "BOTTOM";
                    break;
                case "left":
                    c = "LEFT";
                    break;
                case "right":
                    c = "RIGHT";
                    break;
                case "start":
                    c = "START";
                    break;
                case "end":
                    c = "END";
                    break;
                case "fill":
                    c = "FILL";
                    break;
                case "fill_vertical":
                    c = "FILL_VERTICAL";
                    break;
                case "fill_horizontal":
                    c = "FILL_HORIZONTAL";
                    break;
                case "clip_vertical":
                    c = "CLIP_VERTICAL";
                    break;
                case "clip_horizontal":
                    c = "CLIP_HORIZONTAL";
                    break;
                default:
                    break;
            }
            if (c != null) {
                if (sb.length() > 0) {
                    sb.append(" | ");
                }
                sb.append("android.view.Gravity.").append(c);
            }
        }
        return sb.length() == 0 ? "android.view.Gravity.NO_GRAVITY" : sb.toString();
    }
}
