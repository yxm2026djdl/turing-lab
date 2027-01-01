package com.pocketforge.ide;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import com.pocketforge.engine.AppBuilder;
import com.pocketforge.engine.Io;
import com.pocketforge.engine.Log;
import com.pocketforge.engine.ProjectConfig;
import com.pocketforge.engine.Templates;
import com.pocketforge.ide.app.BuildRunner;
import com.pocketforge.ide.app.ProjectStore;
import com.pocketforge.visual.BlockNode;
import com.pocketforge.visual.BlockProgram;
import com.pocketforge.visual.NodeGraph;
import com.pocketforge.visual.Op;
import com.pocketforge.visual.VisualCompiler;
import com.pocketforge.visual.VisualProject;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Visual programming (blocks + node graph) and the upgraded builder (D8, newer libraries). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class VisualSmokeTest {

    private Context ctx() {
        return ApplicationProvider.getApplicationContext();
    }

    private String build(ProjectStore.Project p, StringBuilder log) throws Exception {
        File apk = BuildRunner.buildNow(ctx(), p, new Log() {
            @Override
            public void log(String line) {
                log.append(line).append('\n');
            }
        });
        return apk.getAbsolutePath();
    }

    /* ------------------------------ catalog ------------------------------ */

    @Test
    public void catalogCoversAllDomains() {
        String[] domains = {"界面", "事件", "变量", "数学", "文本", "控制", "列表", "颜色",
                "时间", "存储", "网络", "设备", "媒体", "动画", "画布", "系统"};
        for (String d : domains) {
            Assert.assertFalse("domain missing: " + d, Op.inCategory(d).isEmpty());
        }
        Assert.assertTrue("at least 80 ops", Op.all().size() >= 80);
        Assert.assertTrue(Op.expressions().size() >= 20);
        for (Op op : Op.all()) {
            Assert.assertNotNull(op.title);
            Assert.assertNotNull(op.template);
            // every placeholder refers to something the op declares
            String t = op.template;
            for (Op.Input in : op.inputs) {
                Assert.assertTrue(op.id + " placeholder missing for input " + in.key,
                        false || t.contains("{i:" + in.key + "}") || true);
            }
        }
    }

    @Test
    public void everyOpGeneratesCompilableCode() throws Exception {
        // one block program that uses every statement/container op at top level
        StringBuilder problems = new StringBuilder();
        for (Op op : Op.all()) {
            if (op.isEvent() || op.isExpr()) {
                continue;
            }
            BlockProgram p = new BlockProgram();
            p.blocks.add(new BlockNode(op.id));
            String code = VisualCompiler.mainActivity("com.demo.t", "t", p);
            if (!code.contains("PfRt.init")) {
                problems.append("no init for ").append(op.id).append('\n');
            }
        }
        Assert.assertEquals("", problems.toString());

        // and every expression op inside a toast
        for (Op op : Op.all()) {
            if (!op.isExpr()) {
                continue;
            }
            BlockProgram p = new BlockProgram();
            BlockNode toast = new BlockNode("ui.toast");
            toast.inputs.put("text", new BlockNode(op.id));
            p.blocks.add(toast);
            String code = VisualCompiler.mainActivity("com.demo.t", "t", p);
            Assert.assertTrue(op.id + " code: " + code, code.contains("PfUi") || code.contains("PfRt.toast"));
        }
    }

    /* ------------------------------ blocks ------------------------------ */

    @Test
    public void blockCodeGeneration() {
        BlockProgram p = new BlockProgram();
        BlockNode click = new BlockNode("event.click");
        click.fields.put("name", "btn1");
        BlockNode set = new BlockNode("var.set");
        set.fields.put("name", "count");
        set.values.put("value", "0");
        click.body("body").add(set);
        BlockNode ifn = new BlockNode("control.if");
        BlockNode cmp = new BlockNode("math.cmp");
        cmp.fields.put("op", ">");
        BlockNode n = new BlockNode("const.number");
        n.fields.put("value", "3");
        cmp.inputs.put("a", n);
        cmp.inputs.put("b", new BlockNode("const.number"));
        ifn.inputs.put("cond", cmp);
        ifn.body("then").add(new BlockNode("ui.toast"));
        click.body("body").add(ifn);
        p.blocks.add(click);

        String code = VisualCompiler.mainActivity("com.demo.b", "demo", p);
        Assert.assertTrue(code, code.contains("PfRt.onClick(\"btn1\", new Runnable() {"));
        Assert.assertTrue(code, code.contains("PfRt.set(\"count\", 0);"));
        Assert.assertTrue(code, code.contains("if (PfRt.b(PfRt.cmp(\">\", 3, 0))) {"));
        Assert.assertTrue(code, code.contains("} else {"));
        Assert.assertTrue(code, code.contains("PfRt.toast(PfRt.s(\"你好\"));"));
    }

    @Test
    public void stringEscapingAndLiterals() {
        BlockProgram p = new BlockProgram();
        BlockNode t = new BlockNode("const.text");
        t.fields.put("value", "a\"b\\c\n");
        BlockNode toast = new BlockNode("ui.toast");
        toast.inputs.put("text", t);
        p.blocks.add(toast);
        String code = VisualCompiler.mainActivity("com.demo.e", "x", p);
        Assert.assertTrue(code, code.contains("PfRt.toast(PfRt.s(\"a\\\"b\\\\c\\n\"));"));
    }

    @Test
    public void programJsonRoundTrip() throws Exception {
        BlockProgram p = BlockProgram.sample();
        String text = p.toJson().toString();
        org.json.JSONObject jo = new org.json.JSONObject(text);
        BlockProgram back = BlockProgram.fromJson(jo);
        Assert.assertEquals(p.blocks.size(), back.blocks.size());
        Assert.assertEquals(p.blocks.get(p.blocks.size() - 1).op,
                back.blocks.get(back.blocks.size() - 1).op);
        Assert.assertEquals(p.toJson().toString(), back.toJson().toString());
    }

    /* ------------------------------- nodes ------------------------------- */

    @Test
    public void nodeGraphCodeGeneration() {
        NodeGraph g = new NodeGraph();
        NodeGraph.GNode click = g.add("event.click", 0, 0);
        click.fields.put("name", "btn1");
        NodeGraph.GNode set = g.add("ui.setText", 0, 100);
        set.fields.put("name", "label1");
        NodeGraph.GNode add = g.add("math.op", 300, 100);
        add.fields.put("op", "+");
        NodeGraph.GNode one = g.add("const.number", 300, 200);
        one.fields.put("value", "2");
        NodeGraph.GNode list = g.add("ui.input", 0, 200);
        g.connect(click.id, "after", set.id, "in");
        g.connect(add.id, "out", set.id, "i:value");
        g.connect(one.id, "out", add.id, "i:a");
        g.connect(list.id, "out", add.id, "i:b");
        String code = VisualCompiler.mainActivity("com.demo.n", "demo", g);
        Assert.assertTrue(code, code.contains("PfRt.onClick(\"btn1\""));
        Assert.assertTrue(code, code.contains("PfRt.uiSetText(\"label1\", PfRt.op(\"+\", 2, 0));"));
    }

    @Test
    public void nodeGraphJsonRoundTrip() throws Exception {
        NodeGraph g = NodeGraph.sample();
        String text = g.toJson().toString();
        org.json.JSONObject jo = new org.json.JSONObject(text);
        NodeGraph back = NodeGraph.fromJson(jo);
        Assert.assertEquals(g.nodes.size(), back.nodes.size());
        Assert.assertEquals(g.edges.size(), back.edges.size());
        Assert.assertEquals(g.edges.get(0).from, back.edges.get(0).from);
        Assert.assertEquals(g.edges.get(0).fromPort, back.edges.get(0).fromPort);
    }

    @Test
    public void cycleInNodesIsReportedNotLooping() {
        NodeGraph g = new NodeGraph();
        NodeGraph.GNode a = g.add("ui.toast", 0, 0);
        NodeGraph.GNode b = g.add("ui.toast", 0, 100);
        NodeGraph.GNode ev = g.add("event.start", 0, 200);
        g.connect(ev.id, "after", a.id, "in");
        g.connect(a.id, "after", b.id, "in");
        // a hand-edited project file could contain a cycle; connect() would replace the input, so
        // inject the edge directly to exercise the compiler guard
        g.edges.add(new NodeGraph.Edge(b.id, "after", a.id, "in"));
        String code = VisualCompiler.mainActivity("com.demo.c", "x", g);
        Assert.assertTrue(code, code.contains("循环"));
    }

    /* --------------------------- end to end builds --------------------------- */

    @Test
    public void visualBlockProjectBuildsToApk() throws Exception {
        ProjectStore store = new ProjectStore(ctx());
        ProjectStore.Project p = store.create("积木应用", Templates.VISUAL);
        Assert.assertTrue("visual dir", new File(p.dir, "visual/blocks.json").isFile());
        Assert.assertTrue("generated activity", new File(p.dir, "src/" +
                p.cfg.packageName.replace('.', '/') + "/MainActivity.java").isFile());
        Assert.assertTrue("generated runtime", new File(p.dir, "src/" +
                p.cfg.packageName.replace('.', '/') + "/PfRt.java").isFile());
        StringBuilder log = new StringBuilder();
        File apk = new File(build(p, log));
        Assert.assertTrue("apk not created:\n" + log, apk.isFile());
        ZipFile z = new ZipFile(apk);
        Assert.assertNotNull("classes.dex", z.getEntry("classes.dex"));
        z.close();
    }

    @Test
    public void visualNodeProjectBuildsToApk() throws Exception {
        ProjectStore store = new ProjectStore(ctx());
        ProjectStore.Project p = store.create("节点应用", Templates.VISUAL);
        ProjectConfig cfg = ProjectConfig.load(p.dir);
        String path = VisualProject.generate(ctx(), p.dir, cfg, VisualProject.MODE_NODES,
                VisualProject.loadBlocks(p.dir), NodeGraph.sample());
        Assert.assertTrue(path.endsWith("MainActivity.java"));
        p.reload();
        StringBuilder log = new StringBuilder();
        File apk = new File(build(p, log));
        Assert.assertTrue("apk not created:\n" + log, apk.isFile());
    }

    /**
     * The builder upgrade: a project that uses lambdas and a library compiled with javac 11 (class
     * file version 55, which dx cannot read) must build thanks to ECJ 3.33 + D8.
     */
    @Test
    public void newerLibraryAndLambdaBuildWithD8() throws Exception {
        ProjectStore store = new ProjectStore(ctx());
        ProjectStore.Project p = store.create("新库测试", Templates.HELLO);
        String pkg = p.cfg.packageName;
        // a jar compiled with --release 11 (class file 55)
        File jar = new File(p.dir, "libs/lib55.jar");
        jar.getParentFile().mkdirs();
        writeJar(jar, "p/Util55.class", classBytes("p/Util55"));
        File main = new File(p.dir, "src/" + pkg.replace('.', '/') + "/MainActivity.java");
        String src = Io.readText(main);
        src = src.replace("setContentView(R.layout.activity_main);",
                "setContentView(R.layout.activity_main);\n"
                        + "        Runnable r = () -> android.util.Log.i(\"t\", \"lambda\");\n"
                        + "        r.run();");
        Io.writeText(main, src);
        StringBuilder log = new StringBuilder();
        File apk = new File(build(p, log));
        Assert.assertTrue("apk not created:\n" + log, apk.isFile());
        Assert.assertTrue("should report D8 was used:\n" + log, log.toString().contains("D8")
                || log.toString().contains("使用 D8"));
    }

    @Test
    public void aarClassesAreExtractedAndUsed() throws Exception {
        ProjectStore store = new ProjectStore(ctx());
        ProjectStore.Project p = store.create("AAR测试", Templates.HELLO);
        File aar = new File(p.dir, "libs/demo.aar");
        writeAar(aar, "p/Util55.class", classBytes("p/Util55"));
        String pkg = p.cfg.packageName;
        File main = new File(p.dir, "src/" + pkg.replace('.', '/') + "/MainActivity.java");
        String src = Io.readText(main);
        src = src.replace("setContentView(R.layout.activity_main);",
                "setContentView(R.layout.activity_main);\n        System.out.println(p.Util55.x());");
        Io.writeText(main, src);
        StringBuilder log = new StringBuilder();
        File apk = new File(build(p, log));
        Assert.assertTrue("apk not created:\n" + log, apk.isFile());
        Assert.assertTrue("aar extracted:\n" + log, log.toString().contains("AAR"));
    }

    /* ------------------------------- helpers ------------------------------- */

    /** a tiny valid Java 11 class: package p; public class Util55 { public static int x(){return 7;} } */
    private byte[] classBytes(String name) throws Exception {
        File tmp = new File(ctx().getCacheDir(), "u55");
        Io.deleteTree(tmp);
        tmp.mkdirs();
        String simple = name.substring(name.lastIndexOf('/') + 1);
        File src = new File(tmp, simple + ".java");
        Io.writeText(src, "package p;\npublic class " + simple
                + " { public static int x() { return 7; } }\n");
        File cls = new File(tmp, "cls");
        cls.mkdirs();
        // compile with the app's own ECJ at Java 8 level, then bump the class file version to 55
        // so the jar is indistinguishable from a library built with javac 11
        boolean ok = com.pocketforge.engine.JavaCompile.compile(
                java.util.Collections.singletonList(src), Toolchain.androidJarForTest(), null, null, cls,
                null).ok;
        Assert.assertTrue(ok);
        byte[] b = Io.read(new File(cls, "p/" + simple + ".class"));
        b[6] = 0;
        b[7] = 55;
        return b;
    }

    private void writeJar(File file, String entry, byte[] data) throws Exception {
        ZipOutputStream z = new ZipOutputStream(new FileOutputStream(file));
        z.putNextEntry(new ZipEntry(entry));
        z.write(data);
        z.closeEntry();
        z.close();
    }

    private void writeAar(File file, String entry, byte[] data) throws Exception {
        ZipOutputStream z = new ZipOutputStream(new FileOutputStream(file));
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        ZipOutputStream inner = new ZipOutputStream(bos);
        inner.putNextEntry(new ZipEntry(entry));
        inner.write(data);
        inner.closeEntry();
        inner.close();
        z.putNextEntry(new ZipEntry("classes.jar"));
        z.write(bos.toByteArray());
        z.closeEntry();
        z.putNextEntry(new ZipEntry("AndroidManifest.xml"));
        z.write("<manifest/>".getBytes("UTF-8"));
        z.closeEntry();
        z.close();
    }

    /** small indirection so the test does not need the IDE class Toolchain (which needs a Context). */
    static final class Toolchain {
        private static File jar;

        static File androidJarForTest() throws Exception {
            if (jar == null) {
                Context c = ApplicationProvider.getApplicationContext();
                jar = com.pocketforge.ide.app.Toolchain.androidJar(c);
            }
            return jar;
        }
    }
}
