package com.pocketforge.visual;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Compiles block programs and node graphs into {@code MainActivity.java}.
 *
 * <p>All code is generated with a relative indentation starting at column 0 for the first line; the
 * caller prefixes the block's own base indentation. Nested bodies are compiled at +4.
 */
public final class VisualCompiler {

    private static int uid;

    private VisualCompiler() {
    }

    /* ================================ public ================================ */

    public static String mainActivity(String pkg, String appName, BlockProgram program) {
        uid = 0;
        StringBuilder start = new StringBuilder();
        StringBuilder regs = new StringBuilder();
        for (BlockNode b : program.blocks) {
            Op op = Op.get(b.op);
            if (op == null) {
                continue;
            }
            String code = indent(compileBlockRel(b), 8);
            if (op.isEvent() && !"event.start".equals(op.id)) {
                regs.append(code);
            } else {
                start.append(code);
            }
        }
        return skeleton(pkg, appName, start.toString(), regs.toString());
    }

    public static String mainActivity(String pkg, String appName, NodeGraph graph) {
        uid = 0;
        StringBuilder start = new StringBuilder();
        StringBuilder regs = new StringBuilder();
        for (NodeGraph.GNode n : graph.nodes) {
            Op op = Op.get(n.op);
            if (op == null || !op.isEvent()) {
                continue;
            }
            String body = stripNl(compileChain(graph, n.id, "after", 4, new HashSet<Integer>()));
            String filled = fillNode(graph, n, op, new HashSet<Integer>(), body);
            if ("event.start".equals(op.id)) {
                start.append(indent(filled, 8));
            } else {
                regs.append(indent(filled, 8));
            }
        }
        return skeleton(pkg, appName, start.toString(), regs.toString());
    }

    private static String skeleton(String pkg, String appName, String start, String regs) {
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(pkg).append(";\n\n");
        sb.append("import android.app.Activity;\n");
        sb.append("import android.os.Bundle;\n\n");
        sb.append("/** 由掌上工坊可视化编程生成 */\n");
        sb.append("public class MainActivity extends Activity {\n");
        sb.append("    @Override\n");
        sb.append("    protected void onCreate(Bundle savedInstanceState) {\n");
        sb.append("        super.onCreate(savedInstanceState);\n");
        sb.append("        PfRt.init(this, \"").append(escape(appName)).append("\");\n");
        sb.append(start);
        sb.append(regs);
        sb.append("    }\n\n");
        sb.append("    @Override\n");
        sb.append("    public void onBackPressed() {\n");
        sb.append("        if (PfRt.back != null) {\n");
        sb.append("            PfRt.back.run();\n");
        sb.append("            return;\n");
        sb.append("        }\n");
        sb.append("        super.onBackPressed();\n");
        sb.append("    }\n");
        sb.append("}\n");
        return sb.toString();
    }

    /** fills the {@code {{PKG}}} placeholder of the runtime template. */
    public static String runtimeSource(String template, String pkg) {
        return template.replace("{{PKG}}", pkg);
    }

    /* ================================ blocks ================================ */

    /** compiles a statement list at the given relative indentation. */
    static String compileBlocks(List<BlockNode> list, int indent) {
        StringBuilder sb = new StringBuilder();
        for (BlockNode b : list) {
            sb.append(indent(compileBlockRel(b), indent));
        }
        return sb.toString();
    }

    /** one block as text with relative indentation (first line at column 0). */
    static String compileBlockRel(BlockNode b) {
        Op op = Op.get(b.op);
        if (op == null) {
            return "// 未知积木: " + escape(b.op) + "\n";
        }
        return fillTemplateRel(b, op);
    }

    private static String compileExpression(BlockNode e) {
        Op op = Op.get(e.op);
        if (op == null) {
            return "0";
        }
        return fillTemplateRel(e, op).trim();
    }

    private static String fillTemplateRel(BlockNode b, Op op) {
        String t = op.template;
        for (Op.Field f : op.fields) {
            String v = b.fields.containsKey(f.key) ? b.fields.get(f.key) : f.def;
            t = t.replace("{f:" + f.key + "}", escape(v == null ? "" : v));
            t = t.replace("{n:" + f.key + "}", numeric(v, f.def));
        }
        for (Op.Input in : op.inputs) {
            String expr;
            BlockNode child = b.inputs.get(in.key);
            if (child != null) {
                expr = compileExpression(child);
            } else {
                String raw = b.values.containsKey(in.key) ? b.values.get(in.key) : in.def;
                expr = literal(in.type, raw);
            }
            t = t.replace("{i:" + in.key + "}", expr);
        }
        for (String slot : op.bodies) {
            List<BlockNode> body = b.bodies.get(slot);
            String code = body == null ? "" : stripNl(compileBlocks(body, 4));
            t = t.replace("{b:" + slot + "}", code);
        }
        while (t.contains("{u}")) {
            t = t.replaceFirst("\\{u\\}", String.valueOf(uid++));
        }
        if (!t.endsWith("\n")) {
            t = t + "\n";
        }
        return t;
    }

    /* ================================= nodes ================================= */

    /**
     * compiles the chain that starts at the edge leaving (fromNode, fromPort), every line prefixed
     * with {@code indent}.
     */
    static String compileChain(NodeGraph g, int fromNode, String fromPort, int indent,
                               Set<Integer> visited) {
        StringBuilder sb = new StringBuilder();
        NodeGraph.Edge e = g.edgeFrom(fromNode, fromPort);
        int guard = 0;
        while (e != null && guard++ < 500) {
            NodeGraph.GNode n = g.byId(e.to);
            if (n == null) {
                break;
            }
            Op op = Op.get(n.op);
            if (op == null || op.isExpr() || op.isEvent()) {
                break;
            }
            if (visited.contains(n.id)) {
                sb.append(indent("// 检测到循环连线，已停止\n", indent));
                break;
            }
            visited.add(n.id);
            String filled = fillNodeRel(g, n, op, visited);
            sb.append(indent(filled, indent));
            e = g.edgeFrom(n.id, "after");
        }
        return sb.toString();
    }

    private static String fillNodeRel(NodeGraph g, NodeGraph.GNode n, Op op, Set<Integer> visited) {
        return fillNode(g, n, op, visited, null);
    }

    /**
     * @param eventBody pre-computed body text for event nodes (compiled at relative indent 4)
     */
    private static String fillNode(NodeGraph g, NodeGraph.GNode n, Op op, Set<Integer> visited,
                                   String eventBody) {
        String t = op.template;
        for (Op.Field f : op.fields) {
            String v = n.fields.containsKey(f.key) ? n.fields.get(f.key) : f.def;
            t = t.replace("{f:" + f.key + "}", escape(v == null ? "" : v));
            t = t.replace("{n:" + f.key + "}", numeric(v, f.def));
        }
        for (Op.Input in : op.inputs) {
            t = t.replace("{i:" + in.key + "}", dataExpr(g, n, in, visited));
        }
        for (String slot : op.bodies) {
            String code;
            if (op.isEvent()) {
                code = eventBody == null ? "" : eventBody;
            } else {
                code = stripNl(compileChain(g, n.id, "b:" + slot, 4, visited));
            }
            t = t.replace("{b:" + slot + "}", code);
        }
        while (t.contains("{u}")) {
            t = t.replaceFirst("\\{u\\}", String.valueOf(uid++));
        }
        if (!t.endsWith("\n")) {
            t = t + "\n";
        }
        return t;
    }

    private static String dataExpr(NodeGraph g, NodeGraph.GNode n, Op.Input in,
                                   Set<Integer> visited) {
        NodeGraph.Edge e = g.edgeTo(n.id, "i:" + in.key);
        if (e != null) {
            String expr = nodeExpr(g, e.from, visited);
            if (expr != null) {
                return expr;
            }
        }
        String raw = n.values.containsKey(in.key) ? n.values.get(in.key) : in.def;
        return literal(in.type, raw);
    }

    private static String nodeExpr(NodeGraph g, int nodeId, Set<Integer> visited) {
        NodeGraph.GNode src = g.byId(nodeId);
        if (src == null) {
            return null;
        }
        Op op = Op.get(src.op);
        if (op == null || !op.isExpr()) {
            return null;
        }
        if (visited.contains(src.id)) {
            return "0";
        }
        visited.add(src.id);
        String filled = fillNode(g, src, op, visited, null).trim();
        visited.remove(src.id);
        return filled;
    }

    /* ================================ helpers ================================ */

    public static String indent(String code, int n) {
        String pad = spaces(n);
        boolean ends = code.endsWith("\n");
        String c = ends ? code.substring(0, code.length() - 1) : code;
        String[] lines = c.split("\n", -1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(pad).append(lines[i]);
        }
        sb.append('\n');
        return sb.toString();
    }

    private static String stripNl(String s) {
        return s.endsWith("\n") ? s.substring(0, s.length() - 1) : s;
    }

    static String spaces(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(' ');
        }
        return sb.toString();
    }

    static String escape(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\':
                    sb.append("\\\\");
                    break;
                case '"':
                    sb.append("\\\"");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                default:
                    sb.append(c);
            }
        }
        return sb.toString();
    }

    static String javaStr(String s) {
        return "\"" + escape(s) + "\"";
    }

    static boolean isNumber(String s) {
        if (s == null) {
            return false;
        }
        return s.trim().matches("-?(0[xX][0-9a-fA-F]+|\\d+(\\.\\d+)?([eE][+-]?\\d+)?)[lLdDfF]?");
    }

    static String numeric(String raw, String def) {
        if (isNumber(raw)) {
            return raw.trim().replaceAll("[lLdDfF]$", "");
        }
        if (raw != null && (raw.trim().equals("true") || raw.trim().equals("false"))) {
            return raw.trim();
        }
        if (isNumber(def)) {
            return def.trim().replaceAll("[lLdDfF]$", "");
        }
        return "0";
    }

    static String literal(String type, String raw) {
        String s = raw == null ? "" : raw;
        if ("text".equals(type)) {
            return javaStr(s);
        }
        if ("bool".equals(type)) {
            String t = s.trim();
            return ("true".equals(t) || "1".equals(t) || "yes".equalsIgnoreCase(t)) ? "true" : "false";
        }
        if ("num".equals(type)) {
            return isNumber(s) ? s.trim().replaceAll("[lLdDfF]$", "") : "0";
        }
        String t = s.trim();
        if (isNumber(t)) {
            return t.replaceAll("[lLdDfF]$", "");
        }
        if ("true".equals(t) || "false".equals(t)) {
            return t;
        }
        return javaStr(s);
    }

    public static List<Op> ops(String kind) {
        List<Op> out = new ArrayList<Op>();
        for (Op op : Op.all()) {
            if (op.kind.equals(kind)) {
                out.add(op);
            }
        }
        return out;
    }
}
