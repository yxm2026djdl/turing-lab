package com.pocketforge.engine;

import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs the Eclipse batch compiler (bundled) without ever calling {@code System.exit}.
 *
 * <p>3.x series ECJ reads class files up to Java 11/17, so libraries that were built with a newer
 * javac can be linked against.  The lambda runtime class ({@code java.lang.invoke.LambdaMetafactory})
 * is not part of android.jar, so a small stub jar is appended to the boot classpath; without it
 * any source using a lambda fails with "LambdaMetafactory cannot be resolved".
 */
public final class JavaCompile {

    public static final class Result {
        public boolean ok;
        public String output = "";
    }

    public static Result compile(List<File> sources, File androidJar, List<File> classpath,
                                 File outDir, Log log) {
        return compile(sources, androidJar, null, classpath, outDir, log);
    }

    /**
     * @param lambdaStubsJar optional jar containing {@code java.lang.invoke} stubs (may be null)
     */
    public static Result compile(List<File> sources, File androidJar, File lambdaStubsJar,
                                 List<File> classpath, File outDir, Log log) {
        Result r = new Result();
        outDir.mkdirs();
        List<String> args = new ArrayList<String>();
        args.add("-1.8");
        args.add("-nowarn");
        // Android has no javax.tools / javax.annotation.processing: keep ECJ away from them
        args.add("-proc:none");
        args.add("-encoding");
        args.add("UTF-8");
        args.add("-proceedOnError");
        StringBuilder boot = new StringBuilder(androidJar.getAbsolutePath());
        if (lambdaStubsJar != null && lambdaStubsJar.isFile()) {
            boot.append(File.pathSeparatorChar).append(lambdaStubsJar.getAbsolutePath());
        }
        args.add("-bootclasspath");
        args.add(boot.toString());
        if (classpath != null && !classpath.isEmpty()) {
            StringBuilder cp = new StringBuilder();
            for (File f : classpath) {
                if (cp.length() > 0) {
                    cp.append(File.pathSeparatorChar);
                }
                cp.append(f.getAbsolutePath());
            }
            args.add("-classpath");
            args.add(cp.toString());
        }
        args.add("-d");
        args.add(outDir.getAbsolutePath());
        for (File f : sources) {
            args.add(f.getAbsolutePath());
        }

        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        try {
            r.ok = org.eclipse.jdt.internal.compiler.batch.Main.compile(
                    args.toArray(new String[0]), pw, pw, null);
        } catch (Throwable t) {
            t.printStackTrace(pw);
            r.ok = false;
        }
        pw.flush();
        r.output = sw.toString();
        if (log != null) {
            for (String line : r.output.split("\n")) {
                if (line.trim().length() > 0) {
                    log.log(line);
                }
            }
        }
        return r;
    }

    private JavaCompile() {
    }
}
