package com.pocketforge.ide;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import com.pocketforge.ide.app.Toolchain;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Guards the bundled javax.lang.model shim and the ECJ dependency against the bug that broke
 * PocketForge 1.4/1.5 on phones: classes taken from a desktop JDK that call APIs Android does not
 * have (Runtime.version() etc.).  The shim is compiled against android.jar and this test re-checks
 * the bytecode, because the JVM test runtime would happily provide those JDK-only APIs.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ShimApiTest {

    private Context ctx() {
        return ApplicationProvider.getApplicationContext();
    }

    @Test
    public void sourceVersionBehaves() throws Exception {
        // load the shim class from the jar itself (the JVM would otherwise answer from its own
        // java.compiler module, hiding exactly the properties we want to verify)
        final File shim = findShim();
        final ZipFile z = new ZipFile(shim);
        ClassLoader loader = new ClassLoader(ShimApiTest.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (name.startsWith("javax.lang.model.")) {
                    try {
                        ZipEntry e = z.getEntry(name.replace('.', '/') + ".class");
                        if (e != null) {
                            byte[] b = readAll(z.getInputStream(e));
                            Class<?> c = defineClass(name, b, 0, b.length);
                            if (resolve) {
                                resolveClass(c);
                            }
                            return c;
                        }
                    } catch (Exception ex) {
                        throw new ClassNotFoundException(name, ex);
                    }
                }
                return super.loadClass(name, resolve);
            }
        };
        Class<?> sv = loader.loadClass("javax.lang.model.SourceVersion");
        Assert.assertTrue(sv.isEnum());
        Assert.assertTrue(sv.getMethod("valueOf", String.class).invoke(null, "RELEASE_12") != null);
        Assert.assertEquals("RELEASE_17", sv.getMethod("latestSupported").invoke(null).toString());
        Assert.assertEquals(true, sv.getMethod("isIdentifier", CharSequence.class).invoke(null, "abc_1"));
        Assert.assertEquals(false, sv.getMethod("isIdentifier", CharSequence.class).invoke(null, "1abc"));
        Assert.assertEquals(true, sv.getMethod("isKeyword", CharSequence.class).invoke(null, "class"));
        Assert.assertEquals(true, sv.getMethod("isKeyword", CharSequence.class).invoke(null, "_"));
        Assert.assertEquals(false, sv.getMethod("isName", CharSequence.class).invoke(null, "a b"));
        Assert.assertTrue(sv.getEnumConstants().length >= 18);
        z.close();
    }

    @Test
    public void shimContainsOnlyAndroidCompatibleSources() throws Exception {
        File shim = findShim();
        Assert.assertTrue("shim jar not found: " + shim.getAbsolutePath(), shim.isFile());
        ZipFile z = new ZipFile(shim);
        ZipFile android = new ZipFile(Toolchain.androidJar(ctx()));
        Set<String> androidClasses = new HashSet<String>();
        for (java.util.Enumeration<? extends ZipEntry> en = android.entries(); en.hasMoreElements(); ) {
            String n = en.nextElement().getName();
            if (n.endsWith(".class")) {
                androidClasses.add(n.substring(0, n.length() - 6));
            }
        }
        Set<String> forbidden = new HashSet<String>();
        forbidden.add("java/lang/Module");
        forbidden.add("java/lang/Runtime$Version");
        forbidden.add("java/lang/invoke/LambdaMetafactory");
        forbidden.add("java/lang/invoke/StringConcatFactory");
        Set<String> owners = new HashSet<String>();
        boolean sawSourceVersion = false;
        for (java.util.Enumeration<? extends ZipEntry> en = z.entries(); en.hasMoreElements(); ) {
            ZipEntry e = en.nextElement();
            if (!e.getName().endsWith(".class")) {
                continue;
            }
            if (e.getName().equals("javax/lang/model/SourceVersion.class")) {
                sawSourceVersion = true;
            }
            byte[] b = readAll(z.getInputStream(e));
            int major = ((b[6] & 0xFF) << 8) | (b[7] & 0xFF);
            Assert.assertTrue("shim must be Java 8 bytecode, got " + major + " for " + e.getName(),
                    major <= 52);
            ClassInfo info = ClassInfo.parse(b);
            for (String c : info.classRefs) {
                Assert.assertFalse(e.getName() + " references JDK-only class " + c,
                        forbidden.contains(c));
                if (c.startsWith("java/")) {
                    owners.add(c);
                    Assert.assertTrue(e.getName() + " references " + c
                            + " which is not in android.jar", androidClasses.contains(c));
                }
            }
            for (String m : info.methodRefs) {
                Assert.assertFalse(e.getName() + " calls JDK-only " + m,
                        m.startsWith("java/lang/Runtime.version") || m.startsWith("java/lang/Class.getModule")
                                || m.startsWith("java/lang/invoke/"));
            }
        }
        z.close();
        android.close();
        Assert.assertTrue("SourceVersion must be part of the shim", sawSourceVersion);
    }

    private static byte[] readAll(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) {
            bos.write(buf, 0, n);
        }
        in.close();
        return bos.toByteArray();
    }

    private static File findShim() {
        File f = new File("libs/javax-shim.jar");
        if (!f.isFile()) {
            f = new File("app/libs/javax-shim.jar");
        }
        return f;
    }

    /** minimal constant pool reader: class refs and Methodref owner.name */
    private static final class ClassInfo {
        final Set<String> classRefs = new HashSet<String>();
        final Set<String> methodRefs = new HashSet<String>();

        static ClassInfo parse(byte[] b) {
            ClassInfo ci = new ClassInfo();
            ByteBuffer buf = ByteBuffer.wrap(b);
            buf.position(8);
            int count = buf.getShort() & 0xFFFF;
            Map<Integer, Object> cp = new HashMap<Integer, Object>();
            int idx = 1;
            while (idx < count) {
                int tag = buf.get() & 0xFF;
                switch (tag) {
                    case 1: { // Utf8
                        int len = buf.getShort() & 0xFFFF;
                        byte[] s = new byte[len];
                        buf.get(s);
                        cp.put(idx, new String(s, java.nio.charset.StandardCharsets.UTF_8));
                        break;
                    }
                    case 3:
                    case 4:
                        buf.position(buf.position() + 4);
                        break;
                    case 5:
                    case 6:
                        buf.position(buf.position() + 8);
                        idx++;
                        break;
                    case 7: { // Class
                        int nameIdx = buf.getShort() & 0xFFFF;
                        cp.put(idx, new int[]{tag, nameIdx});
                        break;
                    }
                    case 8:
                    case 16:
                    case 19:
                    case 20:
                        buf.position(buf.position() + 2);
                        break;
                    case 9:
                    case 10:
                    case 11:
                    case 12:
                    case 17:
                    case 18: { // two shorts
                        int a = buf.getShort() & 0xFFFF;
                        int c = buf.getShort() & 0xFFFF;
                        cp.put(idx, new int[]{tag, a, c});
                        break;
                    }
                    case 15:
                        buf.position(buf.position() + 3);
                        break;
                    default:
                        throw new IllegalStateException("bad constant tag " + tag);
                }
                idx++;
            }
            for (Object o : cp.values()) {
                if (!(o instanceof int[])) {
                    continue;
                }
                int[] v = (int[]) o;
                if (v[0] == 7) {
                    Object name = cp.get(v[1]);
                    if (name instanceof String) {
                        ci.classRefs.add((String) name);
                    }
                } else if (v[0] == 10 || v[0] == 11) {
                    int[] nat = (int[]) cp.get(v[2]);
                    int[] cls = (int[]) cp.get(v[1]);
                    if (nat != null && cls != null) {
                        Object owner = cp.get(cls[1]);
                        Object name = cp.get(nat[1]);
                        if (owner instanceof String && name instanceof String) {
                            ci.methodRefs.add(owner + "." + name);
                        }
                    }
                }
            }
            return ci;
        }
    }
}
