package com.pocketforge.ide;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import com.pocketforge.engine.AppBuilder;
import com.pocketforge.engine.Dep;
import com.pocketforge.engine.Io;
import com.pocketforge.engine.Log;
import com.pocketforge.engine.Templates;
import com.pocketforge.ide.app.BuildRunner;
import com.pocketforge.ide.app.LibInstaller;
import com.pocketforge.ide.app.Preflight;
import com.pocketforge.ide.app.ProjectStore;
import com.pocketforge.ide.app.Toolchain;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Missing-dependency detection, automatic install + verification, and the preflight check. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class DepTest {

    private Context ctx() {
        return ApplicationProvider.getApplicationContext();
    }

    /* ----------------------------- detection ----------------------------- */

    @Test
    public void detectsLibraryFromEjcImportError() {
        String out = "1. ERROR in MainActivity.java (at line 5)\n"
                + "\timport com.google.gson.Gson;\n"
                + "\t       ^^^^^^^^^^^^^^^^\n"
                + "The import com.google.gson.Gson cannot be resolved\n"
                + "----------\n";
        List<Dep> deps = Dep.detect(out);
        Assert.assertEquals(1, deps.size());
        Assert.assertEquals("gson", deps.get(0).id);
        Assert.assertFalse(deps.get(0).toolchain);
    }

    @Test
    public void detectsLibraryFromBareTypeName() {
        String out = "7. ERROR in MainActivity.java (at line 20)\n"
                + "\tGson g = new Gson();\n"
                + "\t^^^^\n"
                + "Gson cannot be resolved to a type\n";
        List<Dep> deps = Dep.detect(out);
        Assert.assertTrue(deps.toString(), deps.contains(Dep.byId("gson")));
    }

    @Test
    public void detectsMissingToolchainComponent() {
        Throwable t = new NoClassDefFoundError("javax/lang/model/SourceVersion");
        List<Dep> deps = Dep.detect(t);
        Assert.assertFalse(deps.isEmpty());
        Dep d = Dep.byId("javax-shim");
        Assert.assertTrue(deps.contains(d));
        Assert.assertTrue("a toolchain component cannot be fetched", d.toolchain);
    }

    @Test
    public void catalogEntriesAreWellFormed() {
        Assert.assertTrue(Dep.all().size() >= 8);
        for (Dep d : Dep.all()) {
            if (d.toolchain) {
                continue;
            }
            Assert.assertNotNull(d.group);
            Assert.assertNotNull(d.artifact);
            Assert.assertNotNull(d.version);
            Assert.assertTrue(d.classes.length > 0);
            Assert.assertTrue(d.url().startsWith("https://repo1.maven.org/maven2/"));
            Assert.assertTrue(d.url().endsWith("/" + d.artifact + "-" + d.version + "." + d.packaging));
        }
        List<Dep> flat = LibInstaller.withRequires(Arrays.asList(Dep.byId("okhttp")));
        Assert.assertEquals("okio comes before okhttp", "okio", flat.get(0).id);
        Assert.assertEquals("okhttp", flat.get(1).id);
    }

    /* ------------------------- install + verify ------------------------- */

    @Test
    public void installAndVerifyRealClassJar() throws Exception {
        ProjectStore store = new ProjectStore(ctx());
        ProjectStore.Project p = store.create("缺库工程", Templates.HELLO);
        String pkg = p.cfg.packageName;

        // a source file that only compiles once Gson is in libs/
        File main = new File(p.dir, "src/" + pkg.replace('.', '/') + "/MainActivity.java");
        String src = Io.readText(main);
        src = src.replace("import android.os.Bundle;", "import android.os.Bundle;\nimport com.google.gson.Gson;");
        src = src.replace("setContentView(R.layout.activity_main);",
                "setContentView(R.layout.activity_main);\n        Gson gson = new Gson();\n"
                        + "        android.util.Log.i(\"pf\", gson.toString());");
        Io.writeText(main, src);

        // 1) build fails and reports gson
        StringBuilder log = new StringBuilder();
        AppBuilder.BuildException err = null;
        try {
            BuildRunner.buildNow(ctx(), p, new Log() {
                @Override
                public void log(String line) {
                    log.append(line).append('\n');
                }
            });
        } catch (AppBuilder.BuildException e) {
            err = e;
        }
        Assert.assertNotNull("build should fail while gson is missing\n" + log, err);
        Assert.assertNotNull("missing list", err.missing);
        Assert.assertTrue("gson detected: " + err.missing, err.missing.contains(Dep.byId("gson")));

        // 2) "automatic install": the jar comes from somewhere (here a fake download)
        final File jar = fakeGsonJar();
        LibInstaller.Fetcher fetcher = new LibInstaller.Fetcher() {
            @Override
            public void fetch(String url, File out) throws Exception {
                Assert.assertEquals(Dep.byId("gson").url(), url);
                Io.copy(jar, out);
            }
        };
        LibInstaller.Result r = LibInstaller.install(ctx(), p.dir, Dep.byId("gson"), fetcher,
                new LibInstaller.Log() {
                    @Override
                    public void log(String line) {
                        log.append(line).append('\n');
                    }
                });
        Assert.assertTrue(r.ok + " " + r.message + "\n" + log, r.ok);
        Assert.assertTrue("installed into libs", new File(p.dir, "libs/gson-2.10.1.jar").isFile());
        Assert.assertTrue("verified", LibInstaller.verify(new File(p.dir, "libs/gson-2.10.1.jar"),
                Dep.byId("gson")));

        // 3) the flow continues: the same project now builds
        File apk = BuildRunner.buildNow(ctx(), p, new Log() {
            @Override
            public void log(String line) {
                log.append(line).append('\n');
            }
        });
        Assert.assertTrue("apk after installing gson\n" + log, apk.isFile());
    }

    @Test
    public void badDownloadIsRejectedAndNotLeftBehind() throws Exception {
        ProjectStore store = new ProjectStore(ctx());
        ProjectStore.Project p = store.create("坏包工程", Templates.HELLO);
        LibInstaller.Fetcher fetcher = new LibInstaller.Fetcher() {
            @Override
            public void fetch(String url, File out) throws Exception {
                FileWriter w = new FileWriter(out);
                w.write("this is not a jar");
                w.close();
            }
        };
        LibInstaller.Result r = LibInstaller.install(ctx(), p.dir, Dep.byId("gson"), fetcher, null);
        Assert.assertFalse(r.ok);
        Assert.assertTrue(r.message.contains("校验失败"));
        Assert.assertFalse("no bad jar in libs", new File(p.dir, "libs/gson-2.10.1.jar").exists());
        Assert.assertFalse("no .part left", new File(p.dir, "libs/gson-2.10.1.jar.part").exists());
    }

    @Test
    public void alreadyInstalledLibraryIsReusedWithoutDownload() throws Exception {
        ProjectStore store = new ProjectStore(ctx());
        ProjectStore.Project p = store.create("已装库", Templates.HELLO);
        File libs = new File(p.dir, "libs");
        libs.mkdirs();
        Io.copy(fakeGsonJar(), new File(libs, "gson-2.10.1.jar"));
        LibInstaller.Fetcher fetcher = new LibInstaller.Fetcher() {
            @Override
            public void fetch(String url, File out) throws Exception {
                throw new AssertionError("must not download again");
            }
        };
        LibInstaller.Result r = LibInstaller.install(ctx(), p.dir, Dep.byId("gson"), fetcher, null);
        Assert.assertTrue(r.ok);
        Assert.assertEquals("已存在", r.message);
    }

    @Test
    public void aarArtifactsAreVerifiedThroughTheirClassesJar() throws Exception {
        Dep eb = Dep.byId("eventbus");
        Assert.assertEquals("aar", eb.packaging);
        Assert.assertTrue(eb.url().endsWith("eventbus-3.3.1.aar"));
        File dir = new File(ctx().getCacheDir(), "aarcheck");
        Io.deleteTree(dir);
        dir.mkdirs();
        // good AAR: classes.jar contains the expected class
        File good = new File(dir, "good.aar");
        ZipOutputStream z = new ZipOutputStream(new FileOutputStream(good));
        z.putNextEntry(new ZipEntry("classes.jar"));
        z.write(jarBytes("org/greenrobot/eventbus/EventBus.class"));
        z.closeEntry();
        z.putNextEntry(new ZipEntry("AndroidManifest.xml"));
        z.write("<manifest/>".getBytes("UTF-8"));
        z.closeEntry();
        z.close();
        Assert.assertTrue(LibInstaller.verify(good, eb));
        // AAR without classes.jar fails verification
        File bad = new File(dir, "bad.aar");
        ZipOutputStream z2 = new ZipOutputStream(new FileOutputStream(bad));
        z2.putNextEntry(new ZipEntry("AndroidManifest.xml"));
        z2.write("<manifest/>".getBytes("UTF-8"));
        z2.closeEntry();
        z2.close();
        Assert.assertFalse(LibInstaller.verify(bad, eb));
    }

    private byte[] jarBytes(String entry) throws Exception {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        ZipOutputStream z = new ZipOutputStream(bos);
        z.putNextEntry(new ZipEntry(entry));
        z.write(new byte[]{1, 2, 3});
        z.closeEntry();
        z.close();
        return bos.toByteArray();
    }
    @Test
    public void toolchainComponentCannotBeInstalledFromNetwork() throws Exception {
        LibInstaller.Result r = LibInstaller.install(ctx(), ctx().getCacheDir(), Dep.byId("javax-shim"),
                LibInstaller.HTTP, null);
        Assert.assertFalse(r.ok);
        Assert.assertTrue(r.message.contains("内置"));
    }

    /* ------------------------------ preflight ------------------------------ */

    @Test
    public void preflightDetectsAndRepairsToolchainFiles() throws Exception {
        // fresh install: android.jar / lambda-stubs.jar are not unpacked yet
        List<Preflight.Issue> issues = Preflight.check(ctx());
        boolean android = false;
        boolean stubs = false;
        for (Preflight.Issue i : issues) {
            if ("android-platform".equals(i.id)) {
                android = i.fixable;
            }
            if ("lambda-stubs".equals(i.id)) {
                stubs = i.fixable;
            }
            Assert.assertTrue("only fixable issues expected on a healthy app: " + i.id, i.fixable);
        }
        Assert.assertTrue("android.jar should be reported fixable", android);
        Assert.assertTrue("lambda-stubs.jar should be reported fixable", stubs);

        // "automatic install"
        for (Preflight.Issue i : issues) {
            Assert.assertTrue("fixed " + i.id, Preflight.fix(ctx(), i, null));
        }
        Assert.assertTrue("nothing missing after the repair", Preflight.check(ctx()).isEmpty());
        Assert.assertTrue("android jar unpacked", Toolchain.androidJar(ctx()).isFile());
    }

    @Test
    public void corruptAndroidJarIsDetected() throws Exception {
        File f = Toolchain.androidJar(ctx());
        FileWriter w = new FileWriter(f);
        w.write("broken");
        w.close();
        List<Preflight.Issue> issues = Preflight.check(ctx());
        boolean found = false;
        for (Preflight.Issue i : issues) {
            if ("android-platform".equals(i.id)) {
                found = true;
                Assert.assertTrue(Preflight.fix(ctx(), i, null));
            }
        }
        Assert.assertTrue("corrupt android.jar reported", found);
        Assert.assertTrue(Toolchain.androidJar(ctx()).length() > 1024 * 1024);
    }

    /* ------------------------------ helpers ------------------------------ */

    /** builds a real (tiny) com.google.gson.Gson class with the bundled compiler. */
    private File fakeGsonJar() throws Exception {
        File tmp = new File(ctx().getCacheDir(), "fake-gson");
        Io.deleteTree(tmp);
        File src = new File(tmp, "src/com/google/gson/Gson.java");
        Io.writeText(src, "package com.google.gson;\n\npublic class Gson {\n"
                + "    public Gson() {}\n"
                + "    @Override public String toString() { return \"fake-gson\"; }\n}\n");
        File cls = new File(tmp, "cls");
        cls.mkdirs();
        List<File> sources = new ArrayList<File>();
        sources.add(src);
        boolean ok = com.pocketforge.engine.JavaCompile.compile(sources, Toolchain.androidJar(ctx()),
                Toolchain.lambdaStubs(ctx()), null, cls, null).ok;
        Assert.assertTrue("compile fake Gson", ok);
        File jar = new File(tmp, "gson-2.10.1.jar");
        ZipOutputStream z = new ZipOutputStream(new FileOutputStream(jar));
        z.putNextEntry(new ZipEntry("com/google/gson/Gson.class"));
        z.write(Io.read(new File(cls, "com/google/gson/Gson.class")));
        z.closeEntry();
        z.close();
        return jar;
    }
}
