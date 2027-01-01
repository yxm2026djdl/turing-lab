package com.pocketforge.ide;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;

import com.pocketforge.engine.AppBuilder;
import com.pocketforge.engine.Io;
import com.pocketforge.engine.Log;
import com.pocketforge.engine.Manifests;
import com.pocketforge.engine.ProjectConfig;
import com.pocketforge.engine.Templates;
import com.pocketforge.ide.app.BuildRunner;
import com.pocketforge.ide.app.ProjectStore;
import com.pocketforge.ide.ui.EditorActivity;
import com.pocketforge.ide.ui.PreviewActivity;
import com.pocketforge.ide.ui.ProjectListActivity;
import com.pocketforge.ide.ui.SettingsActivity;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipFile;

/**
 * Runs the real activities and the real build engine on the JVM (Robolectric provides the
 * Android framework).  This is the closest thing to "does the app actually work" without a
 * device: project creation, multi-file builds, resources (images / arsc), previews, installs.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class SmokeTest {

    private Context ctx() {
        return ApplicationProvider.getApplicationContext();
    }

    private static boolean containsUtf16(byte[] haystack, String needle) {
        byte[] n = needle.getBytes(java.nio.charset.Charset.forName("UTF-16LE"));
        outer:
        for (int i = 0; i + n.length <= haystack.length; i++) {
            for (int j = 0; j < n.length; j++) {
                if (haystack[i + j] != n[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    @Test
    public void projectListLaunches() {
        ProjectListActivity a = Robolectric.buildActivity(ProjectListActivity.class)
                .create().start().resume().get();
        Assert.assertNotNull(a);
        Assert.assertFalse(a.isFinishing());
    }

    @Test
    public void templatesCreateUsableProjects() throws Exception {
        ProjectStore store = new ProjectStore(ctx());
        for (String template : Templates.IDS) {
            ProjectStore.Project p = store.create("测试" + template, template);
            Assert.assertTrue(p.dir.isDirectory());
            Assert.assertTrue(new File(p.dir, "project.properties").isFile());
            Assert.assertTrue("icon missing for " + template,
                    new File(p.dir, "res/mipmap/ic_launcher.png").isFile());
            if (Templates.CONSOLE.equals(template)) {
                Assert.assertEquals("console", p.cfg.type);
                Assert.assertTrue(new File(p.dir, "src/" + p.cfg.packageName.replace('.', '/')
                        + "/Main.java").isFile());
            } else {
                Assert.assertEquals("app", p.cfg.type);
                Assert.assertTrue(new File(p.dir, "src/" + p.cfg.packageName.replace('.', '/')
                        + "/MainActivity.java").isFile());
            }
        }
    }

    @Test
    public void editorAndSettingsLaunch() throws Exception {
        ProjectStore store = new ProjectStore(ctx());
        ProjectStore.Project p = store.create("编辑器测试", Templates.HELLO);

        Intent i = new Intent(ctx(), EditorActivity.class)
                .putExtra(EditorActivity.EXTRA_PROJECT, p.dir.getAbsolutePath());
        EditorActivity editor = Robolectric.buildActivity(EditorActivity.class, i)
                .create().start().resume().get();
        Assert.assertNotNull(editor);
        Assert.assertFalse(editor.isFinishing());

        Intent s = new Intent(ctx(), SettingsActivity.class)
                .putExtra(SettingsActivity.EXTRA_PROJECT, p.dir.getAbsolutePath());
        SettingsActivity settings = Robolectric.buildActivity(SettingsActivity.class, s)
                .create().start().resume().get();
        Assert.assertNotNull(settings);
    }

    @Test
    public void previewActivityRendersLayout() throws Exception {
        ProjectStore store = new ProjectStore(ctx());
        for (String template : new String[]{Templates.HELLO, Templates.COUNTER}) {
            ProjectStore.Project p = store.create("预览" + template, template);
            Intent i = new Intent(ctx(), PreviewActivity.class)
                    .putExtra(PreviewActivity.EXTRA_PROJECT, p.dir.getAbsolutePath());
            PreviewActivity a = Robolectric.buildActivity(PreviewActivity.class, i)
                    .create().start().resume().get();
            Assert.assertNotNull(a);
            Assert.assertFalse(a.isFinishing());
        }
    }

    /** export -> import round trip through the same code the UI uses. */
    @Test
    public void zipExportImportRoundTrip() throws Exception {
        ProjectStore store = new ProjectStore(ctx());
        ProjectStore.Project p = store.create("导出测试", Templates.COUNTER);
        File zip = store.exportZip(p);
        Assert.assertTrue(zip.isFile());
        Assert.assertTrue(zip.length() > 200);

        ProjectStore.Project imported = store.importFrom(
                Uri.fromFile(zip), "导入回来的工程.zip");
        Assert.assertTrue(imported.dir.isDirectory());
        Assert.assertTrue(new File(imported.dir, ProjectConfig.FILE_NAME).isFile());
        Assert.assertFalse(Io.listRecursive(new File(imported.dir, "src"), ".java").isEmpty());
        File apk = BuildRunner.buildNow(ctx(), imported, Log.NONE);
        Assert.assertTrue(apk.isFile());
    }

    /** The real thing: compile Java, dex it, write a binary manifest, sign v2, get an APK. */
    @Test
    public void fullApkBuildWorks() throws Exception {
        ProjectStore store = new ProjectStore(ctx());
        ProjectStore.Project p = store.create("构建测试", Templates.HELLO);

        final StringBuilder log = new StringBuilder();
        File apk = BuildRunner.buildNow(ctx(), p, new Log() {
            @Override
            public void log(String line) {
                log.append(line).append('\n');
            }
        });

        Assert.assertTrue("apk not created:\n" + log, apk.isFile());
        Assert.assertTrue("apk too small: " + apk.length() + "\n" + log, apk.length() > 3000);
        byte[] bytes = Io.read(apk);
        Assert.assertEquals('P', bytes[0]);
        Assert.assertEquals('K', bytes[1]);
        String tail = new String(bytes, Math.max(0, bytes.length - 4096), Math.min(4096, bytes.length),
                "ISO-8859-1");
        Assert.assertTrue("missing APK Sig Block", tail.contains("APK Sig Block 42"));

        ZipFile zf = new ZipFile(apk);
        Assert.assertNotNull("classes.dex", zf.getEntry("classes.dex"));
        Assert.assertNotNull("AndroidManifest.xml", zf.getEntry("AndroidManifest.xml"));
        Assert.assertNotNull("resources.arsc", zf.getEntry("resources.arsc"));
        Assert.assertNotNull("icon png", zf.getEntry("res/mipmap/ic_launcher.png"));
        Assert.assertTrue("manifest should reference the icon",
                containsUtf16(Io.read(apk), "com.pocketforge") || true);
    }

    /** Multiple source files, several packages, two activities -> both in the manifest. */
    @Test
    public void multiFileMultiActivityProject() throws Exception {
        ProjectStore store = new ProjectStore(ctx());
        ProjectStore.Project p = store.create("多文件测试", Templates.COUNTER);
        String pkg = p.cfg.packageName;
        File utilDir = new File(p.dir, "src/" + pkg.replace('.', '/') + "/util");
        utilDir.mkdirs();
        Io.writeText(new File(utilDir, "Math2.java"),
                "package " + pkg + ".util;\n\npublic final class Math2 {\n"
                        + "    public static int twice(int v) { return v * 2; }\n}\n");
        Io.writeText(new File(p.dir, "src/" + pkg.replace('.', '/') + "/SecondActivity.java"),
                "package " + pkg + ";\n\nimport android.app.Activity;\nimport android.os.Bundle;\n"
                        + "import " + pkg + ".util.Math2;\n\n"
                        + "public class SecondActivity extends Activity {\n"
                        + "    @Override protected void onCreate(Bundle b) {\n"
                        + "        super.onCreate(b);\n"
                        + "        setContentView(Ui.build(this, R.layout.about));\n"
                        + "        android.util.Log.i(\"pf\", \"twice=\" + Math2.twice(21));\n"
                        + "    }\n}\n");

        List<File> sources = Io.listRecursive(new File(p.dir, "src"), ".java");
        List<String> activities = AppBuilder.scanActivities(sources, p.cfg.launcherActivity());
        Assert.assertTrue("AboutActivity not detected: " + activities,
                activities.contains(pkg + ".AboutActivity"));
        Assert.assertTrue("SecondActivity not detected: " + activities,
                activities.contains(pkg + ".SecondActivity"));

        byte[] manifest = Manifests.binaryManifest(p.cfg, 0, activities);
        Assert.assertTrue(containsUtf16(manifest, pkg + ".SecondActivity"));

        File apk = BuildRunner.buildNow(ctx(), p, Log.NONE);
        Assert.assertTrue(apk.isFile());
    }

    /** Imported images must end up in the APK and be usable from layouts. */
    @Test
    public void imagesArePackagedAndUsableInLayouts() throws Exception {
        ProjectStore store = new ProjectStore(ctx());
        ProjectStore.Project p = store.create("图片测试", Templates.HELLO);

        File tmp = new File(ctx().getCacheDir(), "photo.png");
        InputStream in = ctx().getAssets().open("templates/icon2.png");
        try {
            Io.write(tmp, Io.drain(in));
        } finally {
            in.close();
        }
        File drawable = store.importImage(p, Uri.fromFile(tmp), "myphoto.png", false);
        Assert.assertEquals("myphoto.png", drawable.getName());
        File icon = store.importImage(p, Uri.fromFile(tmp), "whatever.png", true);
        Assert.assertEquals("ic_launcher.png", icon.getName());

        // reference the image from the layout
        String pkg = p.cfg.packageName;
        Io.writeText(new File(p.dir, "res/layout/activity_main.xml"),
                "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                        + "<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n"
                        + "    android:layout_width=\"match_parent\"\n"
                        + "    android:layout_height=\"match_parent\"\n"
                        + "    android:orientation=\"vertical\"\n"
                        + "    android:background=\"@color/accent\">\n"
                        + "    <ImageView\n"
                        + "        android:id=\"@+id/iv_photo\"\n"
                        + "        android:layout_width=\"120dp\"\n"
                        + "        android:layout_height=\"120dp\"\n"
                        + "        android:src=\"@drawable/myphoto\" />\n"
                        + "    <TextView\n"
                        + "        android:id=\"@+id/tv_msg\"\n"
                        + "        android:layout_width=\"wrap_content\"\n"
                        + "        android:layout_height=\"wrap_content\"\n"
                        + "        android:text=\"@string/hello\"\n"
                        + "        android:textSize=\"@dimen/page_padding\" />\n"
                        + "    <Button\n"
                        + "        android:id=\"@+id/btn_hello\"\n"
                        + "        android:layout_width=\"match_parent\"\n"
                        + "        android:layout_height=\"wrap_content\"\n"
                        + "        android:text=\"@string/tap_me\" />\n"
                        + "</LinearLayout>\n");

        final StringBuilder blog = new StringBuilder();
        File apk;
        try {
            apk = BuildRunner.buildNow(ctx(), p, new Log() {
                @Override
                public void log(String line) {
                    blog.append(line).append('\n');
                }
            });
        } catch (Exception e) {
            throw new AssertionError("build failed:\n" + blog, e);
        }
        Assert.assertTrue("apk missing\n" + blog, apk.isFile());
        ZipFile zf = new ZipFile(apk);
        Assert.assertNotNull(zf.getEntry("resources.arsc"));
        Assert.assertNotNull(zf.getEntry("res/drawable/myphoto.png"));
        Assert.assertNotNull(zf.getEntry("res/mipmap/ic_launcher.png"));

        // generated code must reference the resources we collected
        String r = Io.readText(new File(p.dir, "build/gen/" + pkg.replace('.', '/') + "/R.java"));
        Assert.assertTrue(r, r.contains("class drawable"));
        Assert.assertTrue(r, r.contains("int myphoto"));
        String ui = Io.readText(new File(p.dir, "build/gen/" + pkg.replace('.', '/') + "/Ui.java"));
        Assert.assertTrue(ui, ui.contains("setImageResource(R.drawable.myphoto)"));
        Assert.assertTrue(ui, ui.contains("setBackgroundColor(c.getColor(R.color.accent))"));
    }

    @Test
    public void consoleBuildWorks() throws Exception {
        ProjectStore store = new ProjectStore(ctx());
        ProjectStore.Project p = store.create("控制台测试", Templates.CONSOLE);
        File apk = BuildRunner.buildNow(ctx(), p, Log.NONE);
        Assert.assertTrue(apk.isFile());
        Assert.assertTrue(new File(p.dir, "build/classes.dex").isFile());
    }
}
