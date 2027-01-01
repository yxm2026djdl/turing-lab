package com.pocketforge.visual;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Bridges the app's own program model ({@link BlockProgram} / {@link BlockNode}) and Blockly's
 * workspace serialization format.
 *
 * <p>Blockly (the embedded Scratch style editor) runs in a WebView and only deals with the
 * serialized state; all conversions happen here in Java so they can be unit tested.  Convention:
 * block type = op id, field {@code F_key}, value input {@code V_key} (a {@code pf_text} /
 * {@code pf_num} / {@code pf_bool} shadow block carries a literal when no real block is attached),
 * statement input {@code B_slot}.  Event hat blocks keep their statements in {@code next}.
 */
public final class BlocklyCodec {

    private BlocklyCodec() {
    }

    /* ================================ catalog ================================ */

    public static boolean usesField(Op op, String key) {
        return op.template.contains("{f:" + key + "}") || op.template.contains("{n:" + key + "}");
    }

    public static boolean usesInput(Op op, String key) {
        return op.template.contains("{i:" + key + "}");
    }

    public static List<Op.Field> usedFields(Op op) {
        List<Op.Field> out = new ArrayList<Op.Field>();
        for (Op.Field f : op.fields) {
            if (usesField(op, f.key)) {
                out.add(f);
            }
        }
        return out;
    }

    public static List<Op.Input> usedInputs(Op op) {
        List<Op.Input> out = new ArrayList<Op.Input>();
        for (Op.Input i : op.inputs) {
            if (usesInput(op, i.key)) {
                out.add(i);
            }
        }
        return out;
    }

    public static String shadowType(String inputType) {
        if ("num".equals(inputType)) {
            return "pf_num";
        }
        if ("bool".equals(inputType)) {
            return "pf_bool";
        }
        return "pf_text";
    }

    public static String shadowValue(String inputType, String raw) {
        if ("bool".equals(inputType)) {
            String t = raw == null ? "" : raw.trim().toLowerCase();
            return ("true".equals(t) || "1".equals(t) || "yes".equals(t)) ? "true" : "false";
        }
        return raw == null ? "" : raw;
    }

    static String slotLabel(Op op, String slot) {
        if ("then".equals(slot)) {
            return "那么";
        }
        if ("else".equals(slot)) {
            return "否则";
        }
        if (op.id.startsWith("net.")) {
            return "收到结果后";
        }
        if (op.id.startsWith("control.while") || op.id.startsWith("control.repeat")
                || op.id.startsWith("control.foreach")) {
            return "执行内容";
        }
        return "内容";
    }

    public static String colour(String cat) {
        if ("界面".equals(cat)) {
            return "#4DA3FF";
        }
        if ("事件".equals(cat)) {
            return "#E3B341";
        }
        if ("变量".equals(cat)) {
            return "#3FB950";
        }
        if ("数学".equals(cat)) {
            return "#F78166";
        }
        if ("文本".equals(cat)) {
            return "#D2A8FF";
        }
        if ("控制".equals(cat)) {
            return "#FF7B72";
        }
        if ("列表".equals(cat)) {
            return "#79C0FF";
        }
        if ("网络".equals(cat)) {
            return "#56D4DD";
        }
        if ("媒体".equals(cat)) {
            return "#FFA657";
        }
        if ("画布".equals(cat)) {
            return "#7EE787";
        }
        return "#8B949E";
    }

    /** JSON handed to {@code PF.setup(...)} in the WebView: categories + every operation. */
    public static String catalogJson() {
        try {
            JSONObject root = new JSONObject();
            JSONArray cats = new JSONArray();
            for (String c : Op.categories()) {
                JSONObject o = new JSONObject();
                o.put("name", c);
                o.put("colour", colour(c));
                cats.put(o);
            }
            root.put("cats", cats);
            JSONArray ops = new JSONArray();
            for (Op op : Op.all()) {
                JSONObject o = new JSONObject();
                o.put("id", op.id);
                o.put("cat", op.cat);
                o.put("kind", op.kind);
                o.put("title", op.title);
                JSONArray fs = new JSONArray();
                for (Op.Field f : usedFields(op)) {
                    JSONObject fo = new JSONObject();
                    fo.put("key", f.key);
                    fo.put("label", f.label);
                    fo.put("def", f.def);
                    fs.put(fo);
                }
                o.put("fields", fs);
                JSONArray is = new JSONArray();
                for (Op.Input in : usedInputs(op)) {
                    JSONObject io = new JSONObject();
                    io.put("key", in.key);
                    io.put("label", in.label);
                    io.put("type", in.type);
                    io.put("def", in.def);
                    is.put(io);
                }
                o.put("inputs", is);
                JSONArray bs = new JSONArray();
                for (String slot : op.bodies) {
                    JSONObject bo = new JSONObject();
                    bo.put("key", slot);
                    bo.put("label", slotLabel(op, slot));
                    bs.put(bo);
                }
                o.put("bodies", bs);
                ops.put(o);
            }
            root.put("ops", ops);
            return root.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    /* ============================== app -> Blockly ============================== */

    public static String toBlocklyJson(BlockProgram p) {
        try {
            JSONObject root = new JSONObject();
            JSONObject blocks = new JSONObject();
            blocks.put("languageVersion", 0);
            JSONArray top = new JSONArray();
            List<BlockNode> list = p.blocks;
            int i = 0;
            while (i < list.size()) {
                BlockNode b = list.get(i);
                Op op = Op.get(b.op);
                if (op == null) {
                    i++;
                    continue;
                }
                if (op.isEvent()) {
                    JSONObject jb = blockJson(b, op, true);
                    JSONObject next = chain(b.bodies.get("body"));
                    if (next != null) {
                        jb.put("next", next);
                    }
                    top.put(jb);
                    i++;
                } else if (op.isExpr()) {
                    top.put(blockJson(b, op, true));
                    i++;
                } else {
                    // consecutive statements form one Blockly stack
                    JSONObject first = blockJson(b, op, true);
                    JSONObject tail = first;
                    int j = i + 1;
                    while (j < list.size()) {
                        BlockNode n = list.get(j);
                        Op nop = Op.get(n.op);
                        if (nop == null || nop.isEvent() || nop.isExpr()) {
                            break;
                        }
                        JSONObject nb = blockJson(n, nop, false);
                        JSONObject wrap = new JSONObject();
                        wrap.put("block", nb);
                        tail.put("next", wrap);
                        tail = nb;
                        j++;
                    }
                    top.put(first);
                    i = j;
                }
            }
            blocks.put("blocks", top);
            root.put("blocks", blocks);
            return root.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    /** {"block": first} chain of statement blocks, or null when the list has nothing usable. */
    private static JSONObject chain(List<BlockNode> items) throws Exception {
        if (items == null) {
            return null;
        }
        JSONObject first = null;
        JSONObject prev = null;
        for (BlockNode b : items) {
            Op op = Op.get(b.op);
            if (op == null || op.isEvent() || op.isExpr()) {
                continue;
            }
            JSONObject jb = blockJson(b, op, false);
            if (first == null) {
                first = jb;
            } else {
                JSONObject wrap = new JSONObject();
                wrap.put("block", jb);
                prev.put("next", wrap);
            }
            prev = jb;
        }
        if (first == null) {
            return null;
        }
        JSONObject wrap = new JSONObject();
        wrap.put("block", first);
        return wrap;
    }

    private static JSONObject blockJson(BlockNode b, Op op, boolean root) throws Exception {
        JSONObject o = new JSONObject();
        o.put("type", op.id);
        if (root && (b.x != 0 || b.y != 0)) {
            o.put("x", b.x);
            o.put("y", b.y);
        }
        JSONObject f = new JSONObject();
        for (Op.Field fd : usedFields(op)) {
            f.put("F_" + fd.key, b.field(fd.key, fd.def));
        }
        if (f.length() > 0) {
            o.put("fields", f);
        }
        JSONObject in = new JSONObject();
        for (Op.Input ins : usedInputs(op)) {
            BlockNode child = b.inputs.get(ins.key);
            Op cop = child == null ? null : Op.get(child.op);
            JSONObject io = new JSONObject();
            if (cop != null && cop.isExpr()) {
                io.put("block", blockJson(child, cop, false));
            } else {
                String raw = b.values.containsKey(ins.key) ? b.values.get(ins.key) : ins.def;
                JSONObject sh = new JSONObject();
                sh.put("type", shadowType(ins.type));
                JSONObject sf = new JSONObject();
                sf.put("VALUE", shadowValue(ins.type, raw));
                sh.put("fields", sf);
                io.put("shadow", sh);
            }
            in.put("V_" + ins.key, io);
        }
        if (!op.isEvent() && !op.isExpr()) {
            for (String slot : op.bodies) {
                JSONObject ch = chain(b.bodies.get(slot));
                if (ch != null) {
                    in.put("B_" + slot, ch);
                }
            }
        }
        if (in.length() > 0) {
            o.put("inputs", in);
        }
        return o;
    }

    /* ============================== Blockly -> app ============================== */

    public static BlockProgram fromBlocklyJson(String text) {
        BlockProgram p = new BlockProgram();
        if (text == null || text.trim().isEmpty()) {
            return p;
        }
        try {
            JSONObject root = new JSONObject(text);
            JSONObject blocksObj = root.optJSONObject("blocks");
            JSONArray arr = blocksObj == null ? null : blocksObj.optJSONArray("blocks");
            if (arr == null) {
                return p;
            }
            for (int i = 0; i < arr.length(); i++) {
                JSONObject b = arr.optJSONObject(i);
                if (b == null) {
                    continue;
                }
                Op op = Op.get(b.optString("type"));
                if (op == null) {
                    continue;
                }
                if (op.isEvent()) {
                    BlockNode n = nodeFrom(b, op);
                    n.x = (float) b.optDouble("x", 0);
                    n.y = (float) b.optDouble("y", 0);
                    n.bodies.put("body", chainFrom(b.optJSONObject("next")));
                    p.blocks.add(n);
                } else if (op.isExpr()) {
                    BlockNode n = nodeFrom(b, op);
                    n.x = (float) b.optDouble("x", 0);
                    n.y = (float) b.optDouble("y", 0);
                    p.blocks.add(n);
                } else {
                    p.blocks.addAll(chainInclude(b));
                }
            }
        } catch (Throwable ignored) {
        }
        return p;
    }

    private static List<BlockNode> chainInclude(JSONObject first) {
        List<BlockNode> out = new ArrayList<BlockNode>();
        JSONObject cur = first;
        while (cur != null) {
            Op op = Op.get(cur.optString("type"));
            if (op == null || op.isEvent() || op.isExpr()) {
                break;
            }
            out.add(nodeFrom(cur, op));
            JSONObject nx = cur.optJSONObject("next");
            cur = nx == null ? null : nx.optJSONObject("block");
        }
        return out;
    }

    private static List<BlockNode> chainFrom(JSONObject next) {
        List<BlockNode> out = new ArrayList<BlockNode>();
        JSONObject cur = next == null ? null : next.optJSONObject("block");
        while (cur != null) {
            Op op = Op.get(cur.optString("type"));
            if (op == null || op.isEvent() || op.isExpr()) {
                break;
            }
            out.add(nodeFrom(cur, op));
            JSONObject nx = cur.optJSONObject("next");
            cur = nx == null ? null : nx.optJSONObject("block");
        }
        return out;
    }

    private static BlockNode nodeFrom(JSONObject b, Op op) {
        BlockNode n = new BlockNode(op.id);
        JSONObject f = b.optJSONObject("fields");
        if (f != null) {
            for (Op.Field fd : usedFields(op)) {
                String k = "F_" + fd.key;
                if (f.has(k)) {
                    n.fields.put(fd.key, String.valueOf(f.opt(k)));
                }
            }
        }
        JSONObject in = b.optJSONObject("inputs");
        if (in != null) {
            for (Op.Input ins : usedInputs(op)) {
                JSONObject io = in.optJSONObject("V_" + ins.key);
                if (io == null) {
                    continue;
                }
                JSONObject child = io.optJSONObject("block");
                JSONObject shadow = io.optJSONObject("shadow");
                if (child != null) {
                    String ct = child.optString("type");
                    if (ct.startsWith("pf_")) {
                        putLiteral(n, ins, child.optJSONObject("fields"));
                    } else {
                        Op cop = Op.get(ct);
                        if (cop != null && cop.isExpr()) {
                            n.inputs.put(ins.key, nodeFrom(child, cop));
                        } else if (shadow != null) {
                            putLiteral(n, ins, shadow.optJSONObject("fields"));
                        }
                    }
                } else if (shadow != null) {
                    putLiteral(n, ins, shadow.optJSONObject("fields"));
                }
            }
            if (!op.isEvent() && !op.isExpr()) {
                for (String slot : op.bodies) {
                    JSONObject so = in.optJSONObject("B_" + slot);
                    if (so != null) {
                        n.bodies.put(slot, chainFrom(so));
                    }
                }
            }
        }
        return n;
    }

    private static void putLiteral(BlockNode n, Op.Input ins, JSONObject fields) {
        if (fields != null && fields.has("VALUE")) {
            n.values.put(ins.key, String.valueOf(fields.opt("VALUE")));
        }
    }
}
