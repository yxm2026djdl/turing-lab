package com.pocketforge.visual;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A block (graphical) program: the list of top level blocks. */
public final class BlockProgram {

    public final List<BlockNode> blocks = new ArrayList<BlockNode>();

    public BlockProgram() {
    }

    public JSONObject toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("type", "blocks");
            o.put("version", 1);
            JSONArray arr = new JSONArray();
            for (BlockNode b : blocks) {
                arr.put(b.toJson());
            }
            o.put("blocks", arr);
            return o;
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public static BlockProgram fromJson(JSONObject o) {
        BlockProgram p = new BlockProgram();
        JSONArray arr = o.optJSONArray("blocks");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject b = arr.optJSONObject(i);
                if (b != null) {
                    p.blocks.add(BlockNode.fromJson(b));
                }
            }
        }
        return p;
    }

    /** a small demo program: a button that counts clicks into a label. */
    public static BlockProgram sample() {
        BlockProgram p = new BlockProgram();

        BlockNode var = new BlockNode("var.set");
        var.x = 240;
        var.y = 30;
        var.fields.put("name", "count");
        var.values.put("value", "0");
        p.blocks.add(var);

        BlockNode text = new BlockNode("ui.text");
        text.x = 240;
        text.y = 84;
        text.fields.put("name", "label1");
        text.values.put("text", "点击了 0 次");
        p.blocks.add(text);

        BlockNode btn = new BlockNode("ui.button");
        btn.x = 240;
        btn.y = 138;
        btn.fields.put("name", "btn1");
        btn.values.put("text", "点我");
        p.blocks.add(btn);

        BlockNode click = new BlockNode("event.click");
        click.x = 240;
        click.y = 192;
        click.fields.put("name", "btn1");

        BlockNode add = new BlockNode("var.add");
        add.fields.put("name", "count");
        add.values.put("value", "1");
        click.body("body").add(add);

        BlockNode join1 = new BlockNode("text.concat");
        BlockNode left = new BlockNode("const.text");
        left.fields.put("value", "点击了 ");
        BlockNode right = new BlockNode("text.concat");
        BlockNode num = new BlockNode("var.get");
        num.fields.put("name", "count");
        BlockNode tail = new BlockNode("const.text");
        tail.fields.put("value", " 次");
        right.inputs.put("a", num);
        right.inputs.put("b", tail);
        join1.inputs.put("a", left);
        join1.inputs.put("b", right);

        BlockNode set = new BlockNode("ui.setText");
        set.fields.put("name", "label1");
        set.inputs.put("value", join1);
        click.body("body").add(set);

        BlockNode toast = new BlockNode("ui.toast");
        BlockNode tip = new BlockNode("const.text");
        tip.fields.put("value", "点到了！");
        toast.inputs.put("text", tip);
        click.body("body").add(toast);

        p.blocks.add(click);
        return p;
    }
}
