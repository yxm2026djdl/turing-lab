package com.pocketforge.engine;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Orchestrates the whole on-device build: layouts → javac(ecj) → dex(dx) → zip → v2 sign. */
public final class AppBuilder {

    public static final class Request {
        public File projectDir;
        public File buildDir;
        public File apkFile;
        public File androidJar;
        public File keyDir;
        /** optional java.lang.invoke stubs so lambdas compile against android.jar */
        public File lambdaStubsJar;
        /** D8 first, dx as fallback */
        public boolean useD8 = true;
        public String keyAlias = "default";
        public boolean sign = true;
        public boolean keepIntermediate = false;
        public Log log = Log.NONE;
    }

    public static final class Result {
        public File apk;
        public long size;
        public ProjectConfig config;
        public SigningKey key;
        public long millis;
    }

    public static class BuildException extends Exception {
        /** libraries / components the build was missing (may be null) */
        public final List<Dep> missing;

        public BuildException(String message) {
            this(message, null);
        }

        public BuildException(String message, List<Dep> missing) {
            super(message);
            this.missing = missing;
        }
    }

    public static Result build(Request r) throws Exception {
        long t0 = System.currentTimeMillis();
        Log log = r.log == null ? Log.NONE : r.log;
        ProjectConfig cfg = ProjectConfig.load(r.projectDir);
        if ("console".equals(cfg.type) && (cfg.mainClass == null || cfg.mainClass.trim().isEmpty())) {
            cfg.mainClass = cfg.packageName + ".Main";
        }

        File gen = new File(r.buildDir, "gen");
        File classes = new File(r.buildDir, "classes");
        File dex = new File(r.buildDir, "classes.dex");
        Io.deleteTree(gen);
        Io.deleteTree(classes);

        log.log("◆ 工程: " + cfg.appName + "  (" + cfg.packageName + ")");
        log.log("◆ 类型: " + ("console".equals(cfg.type) ? "Java 控制台程序" : "Android 界面程序")
                + "   目标 API " + cfg.targetSdk);

        // ---------- 1. resources (images / strings / colours) ----------
        long t = System.currentTimeMillis();
        ResCollector res = ResCollector.scan(r.projectDir, cfg, log);
        LayoutCompiler.Result lc = LayoutCompiler.run(r.projectDir, cfg, gen, log, res);
        log.log("① 资源转译完成 (" + (System.currentTimeMillis() - t) + " ms)");

        // ---------- 2. sources ----------
        List<File> sources = new ArrayList<File>();
        File srcDir = new File(r.projectDir, "src");
        if (srcDir.isDirectory()) {
            sources.addAll(Io.listRecursive(srcDir, ".java"));
        }
        sources.addAll(lc.files);
        if (sources.isEmpty()) {
            throw new BuildException("工程里没有任何 .java 源文件");
        }
        log.log("② 源文件 " + sources.size() + " 个");

        List<File> libs = new ArrayList<File>();
        File libDir = new File(r.projectDir, "libs");
        if (libDir.isDirectory()) {
            libs.addAll(Io.listRecursive(libDir, ".jar"));
            // AAR files: pull out classes.jar (and any libs/*.jar) so they can be compiled and dexed
            File aarOut = new File(r.buildDir, "aar");
            Io.deleteTree(aarOut);
            for (File aar : Io.listRecursive(libDir, ".aar")) {
                List<File> extracted = extractAar(aar, aarOut, log);
                libs.addAll(extracted);
            }
        }
        if (!libs.isEmpty()) {
            log.log("   引用库 " + libs.size() + " 个");
        }

        // ---------- 3. compile ----------
        t = System.currentTimeMillis();
        JavaCompile.Result cr = JavaCompile.compile(sources, r.androidJar, r.lambdaStubsJar, libs,
                classes, log);
        int classCount = Io.listRecursive(classes, ".class").size();
        if (!cr.ok) {
            throw new BuildException("Java 编译失败，请查看上方错误信息", Dep.detect(cr.output));
        }
        log.log("③ 编译通过 (" + classCount + " 个 class, " + (System.currentTimeMillis() - t) + " ms)");

        // ---------- 4. dex ----------
        t = System.currentTimeMillis();
        List<File> dexInputs = new ArrayList<File>();
        dexInputs.add(classes);
        dexInputs.addAll(libs);
        Dexer.dex(dexInputs, dex, cfg.minSdk, r.androidJar, r.useD8, log);
        log.log("④ 生成 classes.dex (" + Io.humanSize(dex.length()) + ", "
                + (System.currentTimeMillis() - t) + " ms)");

        // ---------- 5. package ----------
        List<String> activities = scanActivities(sources, cfg.launcherActivity());
        if (!activities.isEmpty()) {
            log.log("   额外 Activity: " + activities);
        }
        byte[] manifest = Manifests.binaryManifest(cfg, res.iconId(), activities);
        List<ApkWriter.Entry> entries = new ArrayList<ApkWriter.Entry>();
        entries.add(new ApkWriter.Entry("AndroidManifest.xml", manifest, true));
        String[] dexParts = r.buildDir.list();
        if (dexParts != null) {
            java.util.Arrays.sort(dexParts);
            for (String name : dexParts) {
                if (name.startsWith("classes") && name.endsWith(".dex")) {
                    entries.add(new ApkWriter.Entry(name,
                            Io.read(new File(r.buildDir, name)), true));
                }
            }
        }
        byte[] arsc = res.table.build();
        if (arsc.length > 0 && !res.table.isEmpty()) {
            entries.add(ApkWriter.Entry.resource("resources.arsc", arsc));
        }
        for (ResCollector.ResFile rf : res.files) {
            entries.add(ApkWriter.Entry.resource(rf.zipPath, Io.read(rf.file)));
        }
        addTree(new File(r.projectDir, "assets"), "assets", entries);
        String buildInfo = "app=" + cfg.appName + "\npackage=" + cfg.packageName
                + "\nversion=" + cfg.versionName + " (" + cfg.versionCode + ")\nminSdk=" + cfg.minSdk
                + "\ntargetSdk=" + cfg.targetSdk + "\nresources=" + res.table.ids().size()
                + "\nbuilt-by=掌上工坊 PocketForge\n";
        entries.add(ApkWriter.Entry.text("pf-build.txt", buildInfo));
        log.log("⑤ 打包 " + entries.size() + " 个条目: " + ApkWriter.describe(entries));

        // ---------- 6. sign ----------
        t = System.currentTimeMillis();
        SigningKey key = null;
        if (r.sign) {
            if (r.keyDir == null) {
                throw new BuildException("缺少签名密钥目录");
            }
            key = SigningKey.loadOrCreate(r.keyDir, r.keyAlias);
            log.log("   签名密钥 SHA-256: " + key.sha256Fingerprint);
        }
        if (r.apkFile.getParentFile() != null) {
            r.apkFile.getParentFile().mkdirs();
        }
        long size = ApkWriter.write(r.apkFile, entries, key, log);
        log.log("⑥ 签名完成 (" + (System.currentTimeMillis() - t) + " ms)");

        if (!r.keepIntermediate) {
            Io.deleteTree(classes);
            Io.deleteTree(dex);
        }

        Result result = new Result();
        result.apk = r.apkFile;
        result.size = size;
        result.config = cfg;
        result.key = key;
        result.millis = System.currentTimeMillis() - t0;
        log.log("✔ 构建成功: " + r.apkFile.getName() + "  " + Io.humanSize(size)
                + "  用时 " + result.millis + " ms");
        return result;
    }

    /**
     * Extracts the class jars out of an AAR into {@code outDir/<name>/}.  AAR resources and manifests
     * are not merged (the engine's resource writer only knows the project's own res/ tree).
     */
    private static List<File> extractAar(File aar, File outDir, Log log) {
        List<File> out = new ArrayList<File>();
        java.util.zip.ZipFile zip = null;
        try {
            zip = new java.util.zip.ZipFile(aar);
            String base = aar.getName();
            if (base.endsWith(".aar")) {
                base = base.substring(0, base.length() - 4);
            }
            File dir = new File(outDir, base);
            dir.mkdirs();
            int n = 0;
            java.util.Enumeration<? extends java.util.zip.ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                java.util.zip.ZipEntry e = en.nextElement();
                String name = e.getName();
                if (e.isDirectory()) {
                    continue;
                }
                boolean wanted = name.equals("classes.jar")
                        || (name.startsWith("libs/") && name.endsWith(".jar"));
                if (!wanted) {
                    continue;
                }
                File f = new File(dir, name.replace('/', '_'));
                Io.write(f, Io.drain(zip.getInputStream(e)));
                out.add(f);
                n++;
            }
            log.log("   AAR " + aar.getName() + " → 提取 " + n + " 个 jar（资源/清单不合并）");
        } catch (Throwable t) {
            log.log("   AAR 解析失败 " + aar.getName() + ": " + t);
        } finally {
            if (zip != null) {
                try {
                    zip.close();
                } catch (Throwable ignored) {
                }
            }
        }
        return out;
    }

    private static void addTree(File dir, String prefix, List<ApkWriter.Entry> out) throws Exception {
        if (!dir.isDirectory()) {
            return;
        }
        for (File f : Io.listRecursive(dir, null)) {
            String rel = dir.toURI().relativize(f.toURI()).getPath();
            out.add(new ApkWriter.Entry(prefix + "/" + rel, Io.read(f), true));
        }
    }

    /** Finds every class in the project that extends an Activity, so it gets into the manifest. */
    public static List<String> scanActivities(List<File> sources, String launcher) {
        List<String> out = new ArrayList<String>();
        java.util.regex.Pattern p = java.util.regex.Pattern.compile(
                "(?m)^\\s*(?:public\\s+|final\\s+|abstract\\s+)*class\\s+(\\w+)[^{]*?extends\\s+([\\w.]+)");
        for (File f : sources) {
            if (!f.getName().endsWith(".java")) {
                continue;
            }
            try {
                String src = Io.readText(f);
                String pkg = ProjectConfig.readPackage(f);
                java.util.regex.Matcher m = p.matcher(src);
                while (m.find()) {
                    String cls = m.group(1);
                    String sup = m.group(2);
                    String simple = sup.substring(sup.lastIndexOf('.') + 1);
                    if (!simple.endsWith("Activity")) {
                        continue;
                    }
                    String fqn = (pkg == null || pkg.length() == 0) ? cls : pkg + "." + cls;
                    if (!fqn.equals(launcher) && !out.contains(fqn)) {
                        out.add(fqn);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return out;
    }

    private AppBuilder() {
    }
}
