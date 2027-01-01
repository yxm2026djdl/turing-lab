package com.pocketforge.visual;

import android.content.Context;

import com.pocketforge.engine.Io;
import com.pocketforge.engine.ProjectConfig;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;

/**
 * On-disk side of the visual programming feature.  Everything lives in a {@code visual/} directory
 * inside the project:
 *
 * <pre>
 * project/
 *   visual/
 *     blocks.json   block (graphical) program
 *     graph.json    node graph
 *     mode.txt      blocks | nodes  (which one was edited last)
 *   src/&lt;pkg&gt;/MainActivity.java   generated Java
 *   src/&lt;pkg&gt;/PfRt.java            generated runtime
 * </pre>
 */
public final class VisualProject {

    public static final String DIR = "visual";
    public static final String MODE_BLOCKS = "blocks";
    public static final String MODE_NODES = "nodes";
    private static final String RT_ASSET = "visual/PfRt.tpl";

    public static File dir(File proj) {
        File d = new File(proj, DIR);
        d.mkdirs();
        return d;
    }

    public static File blocksFile(File proj) {
        return new File(dir(proj), "blocks.json");
    }

    public static File graphFile(File proj) {
        return new File(dir(proj), "graph.json");
    }

    public static File modeFile(File proj) {
        return new File(dir(proj), "mode.txt");
    }

    public static String mode(File proj) {
        String m = null;
        try {
            if (modeFile(proj).isFile()) {
                m = Io.readText(modeFile(proj)).trim();
            }
        } catch (Exception ignored) {
        }
        if (MODE_NODES.equals(m)) {
            return MODE_NODES;
        }
        if (MODE_BLOCKS.equals(m)) {
            return MODE_BLOCKS;
        }
        return blocksFile(proj).isFile() ? MODE_BLOCKS : MODE_NODES;
    }

    public static void saveMode(File proj, String mode) {
        try {
            Io.writeText(modeFile(proj), mode);
        } catch (IOException ignored) {
        }
    }

    public static BlockProgram loadBlocks(File proj) {
        try {
            File f = blocksFile(proj);
            if (f.isFile()) {
                String text = Io.readText(f).trim();
                if (text.length() > 0) {
                    return BlockProgram.fromJson(new JSONObject(text));
                }
            }
        } catch (Throwable ignored) {
        }
        return BlockProgram.sample();
    }

    public static void saveBlocks(File proj, BlockProgram p) {
        try {
            Io.writeText(blocksFile(proj), p.toJson().toString(2));
        } catch (Throwable ignored) {
        }
    }

    public static NodeGraph loadGraph(File proj) {
        try {
            File f = graphFile(proj);
            if (f.isFile()) {
                String text = Io.readText(f).trim();
                if (text.length() > 0) {
                    return NodeGraph.fromJson(new JSONObject(text));
                }
            }
        } catch (Throwable ignored) {
        }
        return NodeGraph.sample();
    }

    public static void saveGraph(File proj, NodeGraph g) {
        try {
            Io.writeText(graphFile(proj), g.toJson().toString(2));
        } catch (Throwable ignored) {
        }
    }

    public static String runtimeTemplate(Context ctx) throws IOException {
        InputStream in = ctx.getAssets().open(RT_ASSET);
        try {
            return new String(Io.drain(in), "UTF-8");
        } finally {
            in.close();
        }
    }

    /**
     * Generates {@code MainActivity.java} and {@code PfRt.java} into {@code src/} from the chosen
     * visual program, saves both programs plus the mode, and makes sure the manifest permissions the
     * visual ops can need are declared.
     */
    public static String generate(Context ctx, File proj, ProjectConfig cfg, String mode,
                                  BlockProgram blocks, NodeGraph graph) throws IOException {
        if (!MODE_NODES.equals(mode)) {
            mode = MODE_BLOCKS;
        }
        String pkg = cfg.packageName;
        String srcDir = "src/" + pkg.replace('.', '/');
        String main = MODE_NODES.equals(mode)
                ? VisualCompiler.mainActivity(pkg, cfg.appName, graph)
                : VisualCompiler.mainActivity(pkg, cfg.appName, blocks);
        String runtime = VisualCompiler.runtimeSource(runtimeTemplate(ctx), pkg);
        Io.writeText(new File(proj, srcDir + "/MainActivity.java"), main);
        Io.writeText(new File(proj, srcDir + "/PfRt.java"), runtime);
        // the runtime may use the network (GET/POST) and vibrate
        String perms = cfg.permissions == null ? "" : cfg.permissions;
        perms = addPermission(perms, "android.permission.INTERNET");
        perms = addPermission(perms, "android.permission.VIBRATE");
        cfg.permissions = perms;
        if ("console".equals(cfg.type)) {
            cfg.type = "app";
        }
        cfg.activityName = "MainActivity";
        cfg.save(proj);
        saveBlocks(proj, blocks);
        saveGraph(proj, graph);
        saveMode(proj, mode);
        return srcDir + "/MainActivity.java";
    }

    static String addPermission(String perms, String p) {
        if (perms == null) {
            perms = "";
        }
        for (String s : perms.split(",")) {
            if (s.trim().equals(p)) {
                return perms;
            }
        }
        return perms.trim().isEmpty() ? p : perms.trim() + "," + p;
    }
}
