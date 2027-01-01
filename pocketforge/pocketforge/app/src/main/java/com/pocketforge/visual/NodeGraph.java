package com.pocketforge.visual;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;

/** A node (data-flow + execution-flow) program. */
public final class NodeGraph {

    public static final class GNode {
        public int id;
        public String op;
        public final LinkedHashMap<String, String> fields = new LinkedHashMap<String, String>();
        public final LinkedHashMap<String, String> values = new LinkedHashMap<String, String>();
        public float x;
        public float y;

        public GNode(String op, float x, float y) {
            this.op = op;
            this.x = x;
            this.y = y;
            Op def = Op.get(op);
            if (def != null) {
                for (Op.Field f : def.fields) {
                    fields.put(f.key, f.def);
                }
                for (Op.Input in : def.inputs) {
                    values.put(in.key, in.def);
                }
            }
        }

        public JSONObject toJson() {
            try {
                JSONObject o = new JSONObject();
                o.put("id", id);
                o.put("op", op);
                o.put("x", x);
                o.put("y", y);
                JSONObject f = new JSONObject();
                for (String k : fields.keySet()) {
                    f.put(k, fields.get(k));
                }
                o.put("fields", f);
                JSONObject v = new JSONObject();
                for (String k : values.keySet()) {
                    v.put(k, values.get(k));
                }
                o.put("values", v);
                return o;
            } catch (Exception e) {
                return new JSONObject();
            }
        }

        public static GNode fromJson(JSONObject o) {
            GNode n = new GNode(o.optString("op", ""), (float) o.optDouble("x", 0),
                    (float) o.optDouble("y", 0));
            n.id = o.optInt("id", 0);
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
            return n;
        }
    }

    public static final class Edge {
        public int from;
        public String fromPort;
        public int to;
        public String toPort;

        public Edge(int from, String fromPort, int to, String toPort) {
            this.from = from;
            this.fromPort = fromPort;
            this.to = to;
            this.toPort = toPort;
        }
    }

    public final List<GNode> nodes = new ArrayList<GNode>();
    public final List<Edge> edges = new ArrayList<Edge>();
    public int nextId = 1;

    public GNode add(String op, float x, float y) {
        GNode n = new GNode(op, x, y);
        n.id = nextId++;
        nodes.add(n);
        return n;
    }

    public GNode byId(int id) {
        for (GNode n : nodes) {
            if (n.id == id) {
                return n;
            }
        }
        return null;
    }

    public void remove(int id) {
        for (int i = nodes.size() - 1; i >= 0; i--) {
            if (nodes.get(i).id == id) {
                nodes.remove(i);
            }
        }
        for (int i = edges.size() - 1; i >= 0; i--) {
            Edge e = edges.get(i);
            if (e.from == id || e.to == id) {
                edges.remove(i);
            }
        }
    }

    /** connects an output port to an input port; replaces an existing edge on the same input. */
    public void connect(int from, String fromPort, int to, String toPort) {
        if (from == to) {
            return;
        }
        for (int i = edges.size() - 1; i >= 0; i--) {
            Edge e = edges.get(i);
            if (e.to == to && e.toPort.equals(toPort)) {
                edges.remove(i);
            }
            // an exec output can only drive one node at a time
            if (fromPort.startsWith("after") && e.from == from && e.fromPort.equals(fromPort)) {
                edges.remove(i);
            }
        }
        edges.add(new Edge(from, fromPort, to, toPort));
    }

    public Edge edgeTo(int node, String port) {
        for (Edge e : edges) {
            if (e.to == node && e.toPort.equals(port)) {
                return e;
            }
        }
        return null;
    }

    public Edge edgeFrom(int node, String port) {
        for (Edge e : edges) {
            if (e.from == node && e.fromPort.equals(port)) {
                return e;
            }
        }
        return null;
    }

    public JSONObject toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("type", "nodes");
            o.put("version", 1);
            o.put("nextId", nextId);
            JSONArray arr = new JSONArray();
            for (GNode n : nodes) {
                arr.put(n.toJson());
            }
            o.put("nodes", arr);
            JSONArray ea = new JSONArray();
            for (Edge e : edges) {
                JSONObject eo = new JSONObject();
                eo.put("from", e.from);
                eo.put("fromPort", e.fromPort);
                eo.put("to", e.to);
                eo.put("toPort", e.toPort);
                ea.put(eo);
            }
            o.put("edges", ea);
            return o;
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public static NodeGraph fromJson(JSONObject o) {
        NodeGraph g = new NodeGraph();
        g.nextId = o.optInt("nextId", 1);
        JSONArray arr = o.optJSONArray("nodes");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject n = arr.optJSONObject(i);
                if (n != null) {
                    g.nodes.add(GNode.fromJson(n));
                }
            }
        }
        JSONArray ea = o.optJSONArray("edges");
        if (ea != null) {
            for (int i = 0; i < ea.length(); i++) {
                JSONObject e = ea.optJSONObject(i);
                if (e != null) {
                    g.edges.add(new Edge(e.optInt("from"), e.optString("fromPort"),
                            e.optInt("to"), e.optString("toPort")));
                }
            }
        }
        if (g.nodes.isEmpty()) {
            return sample();
        }
        return g;
    }

    /** sample graph: button click -> set label text */
    public static NodeGraph sample() {
        NodeGraph g = new NodeGraph();
        GNode btn = g.add("ui.button", 40, 40);
        btn.fields.put("name", "btn1");
        btn.values.put("text", "点我");

        GNode label = g.add("ui.text", 40, 110);
        label.fields.put("name", "label1");
        label.values.put("text", "准备就绪");

        GNode click = g.add("event.click", 40, 200);
        click.fields.put("name", "btn1");

        GNode set = g.add("ui.setText", 40, 290);
        set.fields.put("name", "label1");

        GNode msg = g.add("const.text", 420, 290);
        msg.fields.put("value", "节点编程你好");

        g.connect(click.id, "after", set.id, "in");
        g.connect(msg.id, "out", set.id, "i:value");
        return g;
    }
}
