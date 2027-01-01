package com.pocketforge.ide;

import android.content.Context;
import android.content.Intent;

import androidx.test.core.app.ApplicationProvider;

import com.pocketforge.engine.Templates;
import com.pocketforge.ide.app.ProjectStore;
import com.pocketforge.ide.ui.VisualEditorActivity;
import com.pocketforge.visual.BlockNode;
import com.pocketforge.visual.BlockProgram;
import com.pocketforge.visual.BlocklyCodec;
import com.pocketforge.visual.Op;
import com.pocketforge.visual.VisualCompiler;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Conversion between the app's block model and Blockly's workspace state (the WebView editor). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class BlocklyCodecTest {

    @Test
    public void catalogOnlyContainsWhatTheTemplateUses() throws Exception {
        JSONObject root = new JSONObject(BlocklyCodec.catalogJson());
        JSONArray cats = root.getJSONArray("cats");
        JSONArray ops = root.getJSONArray("ops");
        Assert.assertTrue("categories", cats.length() >= 16);
        Assert.assertTrue("ops", ops.length() >= 80);
        JSONObject byId = new JSONObject();
        for (int i = 0; i < ops.length(); i++) {
            byId.put(ops.getJSONObject(i).getString("id"), ops.getJSONObject(i));
        }
        // ui.text uses {f:name} and {i:text} but also declares an unused "text" field
        JSONObject t = byId.getJSONObject("ui.text");
        Assert.assertEquals(1, t.getJSONArray("fields").length());
        Assert.assertEquals("name", t.getJSONArray("fields").getJSONObject(0).getString("key"));
        Assert.assertEquals(1, t.getJSONArray("inputs").length());
        Assert.assertEquals("text", t.getJSONArray("inputs").getJSONObject(0).getString("key"));
        // numeric placeholder {n:height}
        JSONObject sp = byId.getJSONObject("ui.space");
        Assert.assertEquals("height", sp.getJSONArray("fields").getJSONObject(0).getString("key"));
        Assert.assertEquals(0, sp.getJSONArray("inputs").length());
        // if: two bodies with labels
        JSONObject ifn = byId.getJSONObject("control.if");
        Assert.assertEquals(2, ifn.getJSONArray("bodies").length());
        Assert.assertEquals("那么", ifn.getJSONArray("bodies").getJSONObject(0).getString("label"));
        Assert.assertEquals("否则", ifn.getJSONArray("bodies").getJSONObject(1).getString("label"));
        for (Op op : Op.all()) {
            Assert.assertTrue("missing block " + op.id, byId.has(op.id));
        }
    }

    @Test
    public void roundTripKeepsSemantics() throws Exception {
        BlockProgram original = BlockProgram.sample();
        String blockly = BlocklyCodec.toBlocklyJson(original);
        BlockProgram back = BlocklyCodec.fromBlocklyJson(blockly);
        zero(original);
        zero(back);
        Assert.assertEquals(original.toJson().toString(), back.toJson().toString());
    }

    @Test
    public void blocklyStateMapsBackToProgram() throws Exception {
        JSONObject state = new JSONObject();

        // stack 1: ui.button -> ui.toast
        JSONObject toast = block("ui.toast");
        toast.put("inputs", new JSONObject().put("V_text",
                shadow("pf_text", "hi")));
        JSONObject button = block("ui.button");
        button.put("x", 10).put("y", 20);
        button.put("fields", new JSONObject().put("F_name", "btn1"));
        button.put("inputs", new JSONObject().put("V_text", shadow("pf_text", "点我")));
        button.put("next", new JSONObject().put("block", toast));

        // stack 2: event.click { setText(value = math.op(a=2, b=3)) }
        JSONObject math = block("math.op");
        math.put("fields", new JSONObject().put("F_op", "+"));
        math.put("inputs", new JSONObject()
                .put("V_a", new JSONObject().put("block", block("pf_num")
                        .put("fields", new JSONObject().put("VALUE", "2"))))
                .put("V_b", shadow("pf_num", "3")));
        JSONObject set = block("ui.setText");
        set.put("fields", new JSONObject().put("F_name", "label1"));
        set.put("inputs", new JSONObject().put("V_value", new JSONObject().put("block", math)));
        JSONObject click = block("event.click");
        click.put("x", 300).put("y", 40);
        click.put("fields", new JSONObject().put("F_name", "btn1"));
        click.put("next", new JSONObject().put("block", set));

        // stack 3: event.start { if(true) { ui.clear } }
        JSONObject ifn = block("control.if");
        ifn.put("inputs", new JSONObject()
                .put("V_cond", shadow("pf_bool", "true"))
                .put("B_then", new JSONObject().put("block", block("ui.clear"))));
        JSONObject start = block("event.start");
        start.put("x", 300).put("y", 200);
        start.put("next", new JSONObject().put("block", ifn));

        state.put("blocks", new JSONObject()
                .put("languageVersion", 0)
                .put("blocks", new JSONArray().put(button).put(click).put(start)));

        BlockProgram p = BlocklyCodec.fromBlocklyJson(state.toString());
        Assert.assertEquals(4, p.blocks.size());
        Assert.assertEquals("ui.button", p.blocks.get(0).op);
        Assert.assertEquals("点我", p.blocks.get(0).values.get("text"));
        Assert.assertEquals("ui.toast", p.blocks.get(1).op);
        Assert.assertEquals("hi", p.blocks.get(1).values.get("text"));

        BlockNode clickNode = p.blocks.get(2);
        Assert.assertEquals("event.click", clickNode.op);
        Assert.assertEquals(1, clickNode.body("body").size());
        BlockNode setNode = clickNode.body("body").get(0);
        Assert.assertEquals("ui.setText", setNode.op);
        BlockNode op = setNode.inputs.get("value");
        Assert.assertNotNull("expression nested into the value slot", op);
        Assert.assertEquals("math.op", op.op);
        Assert.assertEquals("2", op.values.get("a"));
        Assert.assertEquals("3", op.values.get("b"));

        BlockNode startNode = p.blocks.get(3);
        BlockNode ifNode = startNode.body("body").get(0);
        Assert.assertEquals("control.if", ifNode.op);
        Assert.assertEquals("ui.clear", ifNode.body("then").get(0).op);

        // the generated Java reflects the converted program
        String code = VisualCompiler.mainActivity("com.demo.b", "b", p);
        Assert.assertTrue(code, code.contains("PfRt.uiSetText(\"label1\", PfRt.op(\"+\", 2, 3));"));
        Assert.assertTrue(code, code.contains("if (PfRt.b(true)) {"));
    }

    @Test
    public void statementsAreChainedIntoOneStack() throws Exception {
        BlockProgram p = new BlockProgram();
        p.blocks.add(new BlockNode("ui.text"));
        p.blocks.add(new BlockNode("ui.button"));
        p.blocks.add(new BlockNode("ui.clear"));
        JSONObject root = new JSONObject(BlocklyCodec.toBlocklyJson(p));
        JSONArray top = root.getJSONObject("blocks").getJSONArray("blocks");
        Assert.assertEquals("three statements become one Blockly stack", 1, top.length());
        JSONObject first = top.getJSONObject(0);
        Assert.assertEquals("ui.text", first.getString("type"));
        Assert.assertEquals("ui.button",
                first.getJSONObject("next").getJSONObject("block").getString("type"));
        BlockProgram back = BlocklyCodec.fromBlocklyJson(root.toString());
        Assert.assertEquals(3, back.blocks.size());
        Assert.assertEquals("ui.text", back.blocks.get(0).op);
        Assert.assertEquals("ui.button", back.blocks.get(1).op);
        Assert.assertEquals("ui.clear", back.blocks.get(2).op);
    }

    @Test
    public void shadowTypesAndBooleans() {
        Assert.assertEquals("pf_text", BlocklyCodec.shadowType("text"));
        Assert.assertEquals("pf_text", BlocklyCodec.shadowType("any"));
        Assert.assertEquals("pf_num", BlocklyCodec.shadowType("num"));
        Assert.assertEquals("pf_bool", BlocklyCodec.shadowType("bool"));
        Assert.assertEquals("true", BlocklyCodec.shadowValue("bool", "1"));
        Assert.assertEquals("true", BlocklyCodec.shadowValue("bool", "yes"));
        Assert.assertEquals("false", BlocklyCodec.shadowValue("bool", null));
        Assert.assertEquals("false", BlocklyCodec.shadowValue("bool", "nope"));
        Assert.assertEquals("0xFFFF7F3F", BlocklyCodec.shadowValue("any", "0xFFFF7F3F"));
    }

    @Test
    public void unknownBlockIsIgnored() throws Exception {
        JSONObject state = new JSONObject();
        state.put("blocks", new JSONObject().put("languageVersion", 0).put("blocks",
                new JSONArray().put(new JSONObject().put("type", "not_an_op"))
                        .put(new JSONObject().put("type", "ui.clear"))));
        BlockProgram p = BlocklyCodec.fromBlocklyJson(state.toString());
        Assert.assertEquals(1, p.blocks.size());
        Assert.assertEquals("ui.clear", p.blocks.get(0).op);
    }

    @Test
    public void editorActivityStartsWithTheEmbeddedEditor() throws Exception {
        Context ctx = ApplicationProvider.getApplicationContext();
        ProjectStore store = new ProjectStore(ctx);
        ProjectStore.Project p = store.create("Blockly测试", Templates.VISUAL);
        Intent i = new Intent(ctx, VisualEditorActivity.class);
        i.putExtra(VisualEditorActivity.EXTRA_PROJECT, p.dir.getAbsolutePath());
        VisualEditorActivity act = Robolectric.buildActivity(VisualEditorActivity.class, i)
                .setup().get();
        Assert.assertNotNull(act);
        Assert.assertTrue(new java.io.File(p.dir, "visual/blocks.json").isFile());
    }



    /** the JSON below was written by Blockly itself (headless run, see tools/blockly/test_headless.js) */
    @Test
    public void realBlocklyOutputIsParsed() throws Exception {
        String real = "{\"blocks\":{\"languageVersion\":0,\"blocks\":[{\"type\":\"ui.button\",\"id\":\"b1\",\"x\":10,\"y\":20,\"fields\":{\"F_name\":\"btn1\"},\"inputs\":{\"V_text\":{\"shadow\":{\"type\":\"pf_text\",\"id\":\"iV[(QdIpuP#ZZq.?sB7~\",\"fields\":{\"VALUE\":\"点我\"}}}}},{\"type\":\"event.click\",\"id\":\"ev\",\"x\":200,\"y\":30,\"fields\":{\"F_name\":\"btn1\"},\"next\":{\"block\":{\"type\":\"ui.setText\",\"id\":\"st\",\"fields\":{\"F_name\":\"label1\"},\"inputs\":{\"V_value\":{\"block\":{\"type\":\"math.op\",\"id\":\"m\",\"fields\":{\"F_op\":\"+\"},\"inputs\":{\"V_a\":{\"block\":{\"type\":\"const.number\",\"id\":\"n\",\"fields\":{\"F_value\":\"2\"}}},\"V_b\":{\"shadow\":{\"type\":\"pf_num\",\"id\":\"bw*Y8bVuHEn,PJ.3%ajG\",\"fields\":{\"VALUE\":\"3\"}}}}}}}}}},{\"type\":\"event.click\",\"id\":\"sv\",\"x\":400,\"y\":40,\"fields\":{\"F_name\":\"btn2\"},\"next\":{\"block\":{\"type\":\"control.if\",\"id\":\"if1\",\"inputs\":{\"V_cond\":{\"shadow\":{\"type\":\"pf_bool\",\"id\":\"zBXxJ!j3m/PB1T[o0cim\",\"fields\":{\"VALUE\":\"true\"}}},\"B_then\":{\"block\":{\"type\":\"ui.clear\",\"id\":\"cl\"}},\"B_else\":{\"block\":{\"type\":\"ui.text\",\"id\":\"tx\",\"fields\":{\"F_name\":\"label1\"},\"inputs\":{\"V_text\":{\"shadow\":{\"type\":\"pf_text\",\"id\":\"J:_T3,}+s2)?5=y!n{VQ\",\"fields\":{\"VALUE\":\"else\"}}}}}}}}}}]}}";
        BlockProgram p = BlocklyCodec.fromBlocklyJson(real);
        Assert.assertEquals(3, p.blocks.size());
        Assert.assertEquals("ui.button", p.blocks.get(0).op);
        Assert.assertEquals("点我", p.blocks.get(0).values.get("text"));
        BlockNode click1 = p.blocks.get(1);
        Assert.assertEquals("event.click", click1.op);
        Assert.assertEquals("ui.setText", click1.body("body").get(0).op);
        BlockNode math = click1.body("body").get(0).inputs.get("value");
        Assert.assertEquals("math.op", math.op);
        Assert.assertEquals("const.number", math.inputs.get("a").op);
        Assert.assertEquals("3", math.values.get("b"));
        BlockNode click2 = p.blocks.get(2);
        Assert.assertEquals("btn2", click2.fields.get("name"));
        BlockNode ifn = click2.body("body").get(0);
        Assert.assertEquals("control.if", ifn.op);
        Assert.assertEquals("true", ifn.values.get("cond"));
        Assert.assertEquals("ui.clear", ifn.body("then").get(0).op);
        Assert.assertEquals("else", ifn.body("else").get(0).values.get("text"));
        String code = VisualCompiler.mainActivity("com.demo.r", "r", p);
        Assert.assertTrue(code, code.contains("PfRt.uiSetText(\"label1\", PfRt.op(\"+\", 2, 3));"));
        Assert.assertTrue(code, code.contains("if (PfRt.b(true)) {"));
    }
    private static JSONObject block(String type) throws Exception {
        return new JSONObject().put("type", type);
    }

    private static JSONObject shadow(String type, String value) throws Exception {
        JSONObject o = new JSONObject();
        o.put("type", type);
        o.put("fields", new JSONObject().put("VALUE", value));
        return new JSONObject().put("shadow", o);
    }

    private static void zero(BlockProgram p) {
        for (BlockNode b : p.blocks) {
            zero(b);
        }
    }

    private static void zero(BlockNode b) {
        b.x = 0;
        b.y = 0;
        for (BlockNode c : b.inputs.values()) {
            zero(c);
        }
        for (java.util.List<BlockNode> l : b.bodies.values()) {
            for (BlockNode c : l) {
                zero(c);
            }
        }
    }
}
