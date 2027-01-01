package com.pocketforge.visual;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One visual block: its operation, field values, literal input values, nested expressions and bodies. */
public final class BlockNode {

    public String op;
    /** position of a free-standing (top level) block in the workspace */
    public float x;
    public float y;
    /** literal parameter values (text/number/choice), keyed by field key */
    public final LinkedHashMap<String, String> fields = new LinkedHashMap<String, String>();
    /** literal values for expression inputs when no expression block is attached */
    public final LinkedHashMap<String, String> values = new LinkedHashMap<String, String>();
    /** attached expression blocks, keyed by input key */
    public final LinkedHashMap<String, BlockNode> inputs = new LinkedHashMap<String, BlockNode>();
    /** nested statement lists, keyed by body slot name */
    public final LinkedHashMap<String, List<BlockNode>> bodies =
            new LinkedHashMap<String, List<BlockNode>>();

    public BlockNode(String op) {
        this.op = op;
        Op def = Op.get(op);
        if (def != null) {
            for (Op.Field f : def.fields) {
                fields.put(f.key, f.def);
            }
            for (Op.Input in : def.inputs) {
                values.put(in.key, in.def);
            }
            for (String slot : def.bodies) {
                bodies.put(slot, new ArrayList<BlockNode>());
            }
        }
    }

    public List<BlockNode> body(String slot) {
        List<BlockNode> l = bodies.get(slot);
        if (l == null) {
            l = new ArrayList<BlockNode>();
            bodies.put(slot, l);
        }
        return l;
    }

    public String field(String key, String def) {
        String v = fields.get(key);
        return v == null ? def : v;
    }

    public BlockNode copy() {
        BlockNode c = new BlockNode(op);
        c.x = x;
        c.y = y;
        c.fields.clear();
        c.fields.putAll(fields);
        c.values.clear();
        c.values.putAll(values);
        for (Map.Entry<String, BlockNode> e : inputs.entrySet()) {
            c.inputs.put(e.getKey(), e.getValue().copy());
        }
        for (Map.Entry<String, List<BlockNode>> e : bodies.entrySet()) {
            List<BlockNode> list = new ArrayList<BlockNode>();
            for (BlockNode child : e.getValue()) {
                list.add(child.copy());
            }
            c.bodies.put(e.getKey(), list);
        }
        return c;
    }

    public JSONObject toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("op", op);
            o.put("x", x);
            o.put("y", y);
            JSONObject f = new JSONObject();
            for (Map.Entry<String, String> e : fields.entrySet()) {
                f.put(e.getKey(), e.getValue());
            }
            o.put("fields", f);
            JSONObject v = new JSONObject();
            for (Map.Entry<String, String> e : values.entrySet()) {
                v.put(e.getKey(), e.getValue());
            }
            o.put("values", v);
            JSONObject in = new JSONObject();
            for (Map.Entry<String, BlockNode> e : inputs.entrySet()) {
                in.put(e.getKey(), e.getValue().toJson());
            }
            o.put("inputs", in);
            JSONObject b = new JSONObject();
            for (Map.Entry<String, List<BlockNode>> e : bodies.entrySet()) {
                JSONArray arr = new JSONArray();
                for (BlockNode child : e.getValue()) {
                    arr.put(child.toJson());
                }
                b.put(e.getKey(), arr);
            }
            o.put("bodies", b);
            return o;
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public static BlockNode fromJson(JSONObject o) {
        BlockNode n = new BlockNode(o.optString("op", ""));
        n.x = (float) o.optDouble("x", 0);
        n.y = (float) o.optDouble("y", 0);
        JSONObject f = o.optJSONObject("fields");
        if (f != null) {
            Iterator<String> it = f.keys();
            while (it.hasNext()) {
                String k = it.next();
                n.fields.put(k, f.optString(k, ""));
            }
        }
        JSONObject v = o.optJSONObject("values");
        if (v != null) {
            Iterator<String> it = v.keys();
            while (it.hasNext()) {
                String k = it.next();
                n.values.put(k, v.optString(k, ""));
            }
        }
        JSONObject in = o.optJSONObject("inputs");
        if (in != null) {
            Iterator<String> it = in.keys();
            while (it.hasNext()) {
                String k = it.next();
                JSONObject child = in.optJSONObject(k);
                if (child != null) {
                    n.inputs.put(k, fromJson(child));
                }
            }
        }
        JSONObject b = o.optJSONObject("bodies");
        if (b != null) {
            Iterator<String> it = b.keys();
            while (it.hasNext()) {
                String k = it.next();
                JSONArray arr = b.optJSONArray(k);
                List<BlockNode> list = new ArrayList<BlockNode>();
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject child = arr.optJSONObject(i);
                        if (child != null) {
                            list.add(fromJson(child));
                        }
                    }
                }
                n.bodies.put(k, list);
            }
        }
        return n;
    }
}
