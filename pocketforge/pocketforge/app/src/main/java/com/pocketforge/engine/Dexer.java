package com.pocketforge.engine;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Converts {@code .class} files into a {@code classes.dex}.
 *
 * <p>The old {@code dx} only understands class files up to Java 8, so any library compiled with a
 * newer javac was rejected.  D8 (from the bundled R8) is used first and handles newer class files,
 * lambdas and records; if D8 is unavailable on the device it falls back to dx.
 */
public final class Dexer {

    private static Boolean d8Present;

    /** true when the R8/D8 classes are on the classpath. */
    public static synchronized boolean hasD8() {
        if (d8Present == null) {
            try {
                Class.forName("com.android.tools.r8.D8");
                d8Present = Boolean.TRUE;
            } catch (Throwable t) {
                d8Present = Boolean.FALSE;
            }
        }
        return d8Present;
    }

    public static void dex(List<File> inputs, File outDex, int minSdk, Log log) throws Exception {
        dex(inputs, outDex, minSdk, null, true, log);
    }

    /**
     * @param libraryJar optional android.jar, so D8 knows the platform API level
     */
    public static void dex(List<File> inputs, File outDex, int minSdk, File libraryJar,
                           boolean preferD8, Log log) throws Exception {
        outDex.getParentFile().mkdirs();
        if (preferD8 && hasD8()) {
            try {
                if (dexWithD8(inputs, outDex, minSdk, libraryJar, log)) {
                    if (log != null) {
                        log.log("   使用 D8 生成 dex");
                    }
                    return;
                }
            } catch (Throwable t) {
                if (log != null) {
                    log.log("   D8 不可用，回退 dx: " + t);
                }
            }
        }
        dexWithDx(inputs, outDex, minSdk, log);
    }

    /* --------------------------------- D8 --------------------------------- */

    private static boolean dexWithD8(List<File> inputs, File outDex, int minSdk, File libraryJar,
                                     Log log) throws Exception {
        List<Path> program = new ArrayList<Path>();
        for (File f : inputs) {
            if (f.isDirectory()) {
                for (File c : Io.listRecursive(f, ".class")) {
                    program.add(c.toPath());
                }
            } else if (f.isFile() && (f.getName().endsWith(".jar") || f.getName().endsWith(".zip"))) {
                program.add(f.toPath());
            }
        }
        if (program.isEmpty()) {
            return false;
        }
        File outDir = new File(outDex.getParentFile(), "d8out");
        Io.deleteTree(outDir);
        outDir.mkdirs();

        final StringBuilder captured = new StringBuilder();
        PrintStream originalOut = System.out;
        PrintStream originalErr = System.err;
        PrintStream tee = new PrintStream(new Tee(captured), true, "UTF-8");
        boolean ok;
        try {
            System.setOut(tee);
            System.setErr(tee);
            com.android.tools.r8.D8Command.Builder b = com.android.tools.r8.D8Command.builder();
            for (Path p : program) {
                b.addProgramFiles(p);
            }
            if (libraryJar != null && libraryJar.isFile()) {
                b.addLibraryFiles(libraryJar.toPath());
            }
            b.setMinApiLevel(Math.max(21, minSdk));
            b.setOutput(outDir.toPath(), com.android.tools.r8.OutputMode.DexIndexed);
            com.android.tools.r8.D8.run(b.build());
            ok = true;
        } finally {
            tee.flush();
            System.setOut(originalOut);
            System.setErr(originalErr);
        }
        if (log != null) {
            for (String line : captured.toString().split("\n")) {
                if (line.trim().length() > 0 && line.trim().startsWith("Warning")) {
                    log.log("D8: " + line.trim());
                }
            }
        }
        if (!ok) {
            return false;
        }
        // move classes.dex (and any multidex companions) next to outDex
        File main = new File(outDir, "classes.dex");
        if (!main.isFile() || main.length() == 0) {
            return false;
        }
        File[] parts = outDir.listFiles();
        if (parts != null) {
            for (File p : parts) {
                if (p.isFile() && p.getName().startsWith("classes") && p.getName().endsWith(".dex")) {
                    Io.copy(p, new File(outDex.getParentFile(), p.getName()));
                }
            }
        }
        return outDex.isFile() && outDex.length() > 0;
    }

    /* --------------------------------- dx --------------------------------- */

    /** dx is loaded reflectively so the engine also builds on hosts without the dx jar. */
    private static void dexWithDx(List<File> inputs, File outDex, int minSdk, Log log) throws Exception {
        outDex.getParentFile().mkdirs();
        Class<?> mainClass;
        try {
            mainClass = Class.forName("com.android.dx.command.dexer.Main");
        } catch (Throwable t) {
            throw new IllegalStateException("没有可用的 dex 工具（D8 和 dx 都加载失败）", t);
        }
        final StringBuilder captured = new StringBuilder();
        PrintStream originalOut = System.out;
        PrintStream originalErr = System.err;
        PrintStream tee = new PrintStream(new Tee(captured), true, "UTF-8");
        try {
            System.setOut(tee);
            System.setErr(tee);
            Class<?> argsClass = Class.forName("com.android.dx.command.dexer.Main$Arguments");
            Object args = argsClass.newInstance();
            List<String> files = new ArrayList<String>();
            for (File f : inputs) {
                files.add(f.getAbsolutePath());
            }
            setField(argsClass, args, "fileNames", files.toArray(new String[0]));
            setField(argsClass, args, "outName", outDex.getAbsolutePath());
            setFieldInt(argsClass, args, "minSdkVersion", Math.max(13, minSdk));
            setFieldBool(argsClass, args, "verbose", false);
            setFieldBool(argsClass, args, "warnings", false);
            setFieldBool(argsClass, args, "debug", false);
            setFieldBool(argsClass, args, "optimize", false);
            java.lang.reflect.Method run = mainClass.getMethod("run", argsClass);
            int rc = (Integer) run.invoke(null, args);
            if (rc != 0) {
                throw new IllegalStateException("dx 失败 (code " + rc + ")\n" + captured);
            }
        } finally {
            tee.flush();
            System.setOut(originalOut);
            System.setErr(originalErr);
        }
        if (log != null) {
            for (String line : captured.toString().split("\n")) {
                if (line.trim().length() > 0 && !line.startsWith("UNEXPECTED")) {
                    log.log("dx: " + line);
                }
            }
        }
        if (!outDex.isFile() || outDex.length() == 0) {
            throw new IllegalStateException("dx 没有产出 classes.dex");
        }
    }

    private static void setField(Class<?> c, Object target, String name, Object value) throws Exception {
        c.getField(name).set(target, value);
    }

    private static void setFieldInt(Class<?> c, Object target, String name, int value) throws Exception {
        c.getField(name).setInt(target, value);
    }

    private static void setFieldBool(Class<?> c, Object target, String name, boolean value) throws Exception {
        c.getField(name).setBoolean(target, value);
    }

    private static final class Tee extends OutputStream {
        private final StringBuilder sink;

        Tee(StringBuilder sink) {
            this.sink = sink;
        }

        @Override
        public void write(int b) {
            sink.append((char) b);
            if (sink.length() > 200000) {
                sink.delete(0, 100000);
            }
        }

        @Override
        public void write(byte[] b, int off, int len) {
            sink.append(new String(b, off, len));
            if (sink.length() > 200000) {
                sink.delete(0, 100000);
            }
        }
    }

    private Dexer() {
    }
}
