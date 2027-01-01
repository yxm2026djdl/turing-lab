package com.pocketforge.ide.app;

import android.content.Context;

import com.pocketforge.engine.Io;
import com.pocketforge.engine.Log;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipFile;

/**
 * Checks the on-device toolchain before a build.  Things that can be restored from the app's own
 * assets (the unpacked android.jar, the lambda stubs) are reported as fixable: "automatic install"
 * simply re-extracts and verifies them.  Components compiled into the app itself (ECJ, the javax
 * shim, D8) are reported with a clear message when absent.
 */
public final class Preflight {

    public static final class Issue {
        public final String id;
        public final String title;
        public final String detail;
        public final boolean fixable;
        public final String asset;
        public final File target;
        public final String[] entries;

        Issue(String id, String title, String detail, boolean fixable, String asset, File target,
              String[] entries) {
            this.id = id;
            this.title = title;
            this.detail = detail;
            this.fixable = fixable;
            this.asset = asset;
            this.target = target;
            this.entries = entries;
        }

        public String line() {
            return (fixable ? "缺少/损坏：" : "组件缺失：") + title;
        }
    }

    private static File toolchainDir(Context ctx) {
        return new File(ctx.getApplicationContext().getFilesDir(), "toolchain");
    }

    private static boolean jarOk(File f, String... entries) {
        if (f == null || !f.isFile() || f.length() < 100) {
            return false;
        }
        ZipFile z = null;
        try {
            z = new ZipFile(f);
            for (String e : entries) {
                if (z.getEntry(e) == null) {
                    return false;
                }
            }
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            if (z != null) {
                try {
                    z.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** the bundled javax shim must not only exist, it must be usable on this Android version. */
    private static boolean shimOk() {
        try {
            // initialize the class: a JDK built class would fail here (e.g. Runtime.version() missing)
            return javax.lang.model.SourceVersion.valueOf("RELEASE_12") != null;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean classOk(String name) {
        try {
            Class.forName(name, false, Preflight.class.getClassLoader());
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** blocking: may read the unpacked toolchain files. */
    public static List<Issue> check(Context ctx) {
        List<Issue> out = new ArrayList<Issue>();
        File dir = toolchainDir(ctx);

        File androidJar = new File(dir, "android.jar");
        if (!jarOk(androidJar, "android/app/Activity.class")) {
            out.add(new Issue("android-platform", "Android 平台 android.jar",
                    "解压出来的 android.jar 不存在或已损坏，需要从应用内置资源重新解压",
                    true, "toolchain/android.jar", androidJar, new String[]{"android/app/Activity.class"}));
        }
        File stubs = new File(dir, "lambda-stubs.jar");
        if (!jarOk(stubs, "java/lang/invoke/LambdaMetafactory.class")) {
            out.add(new Issue("lambda-stubs", "Lambda 编译桩 lambda-stubs.jar",
                    "lambda-stubs.jar 不存在或已损坏，需要从应用内置资源重新解压",
                    true, "toolchain/lambda-stubs.jar", stubs,
                    new String[]{"java/lang/invoke/LambdaMetafactory.class"}));
        }

        if (!classOk("org.eclipse.jdt.internal.compiler.batch.Main")) {
            out.add(new Issue("ecj", "内置编译器 ECJ", "应用内缺少 ECJ 编译器，请重新安装掌上工坊",
                    false, null, null, null));
        }
        if (!shimOk()) {
            out.add(new Issue("javax-shim", "编译组件 javax.lang.model",
                    "应用内缺少 javax.lang.model，请重新安装掌上工坊", false, null, null, null));
        }
        if (!classOk("com.android.tools.r8.D8") && !classOk("com.android.dx.command.dexer.Main")) {
            out.add(new Issue("dexer", "dex 工具 (D8 / dx)", "应用内没有可用的 dex 工具，请重新安装掌上工坊",
                    false, null, null, null));
        }
        return out;
    }

    /** restores a fixable issue from the bundled asset and verifies the result. */
    public static boolean fix(Context ctx, Issue issue, Log log) {
        if (!issue.fixable || issue.asset == null || issue.target == null) {
            return false;
        }
        try {
            File dir = issue.target.getParentFile();
            if (dir != null) {
                dir.mkdirs();
            }
            if (issue.target.exists()) {
                issue.target.delete();
            }
            InputStream in = ctx.getAssets().open(issue.asset);
            try {
                Io.write(issue.target, Io.drain(in));
            } finally {
                in.close();
            }
            boolean ok = jarOk(issue.target, issue.entries);
            if (log != null) {
                log.log((ok ? "   ✔ 已重新解压 " : "   ✘ 解压后校验失败 ") + issue.title);
            }
            if (!ok) {
                issue.target.delete();
            }
            return ok;
        } catch (Throwable t) {
            if (log != null) {
                log.log("   ✘ " + issue.title + " 安装失败: " + t);
            }
            return false;
        }
    }

    /** true when no blocking issue is left. */
    public static boolean allOk(Context ctx) {
        for (Issue i : check(ctx)) {
            if (!i.fixable) {
                return false;
            }
        }
        return true;
    }

    private Preflight() {
    }
}
