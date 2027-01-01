import com.pocketforge.engine.Io;
import com.pocketforge.engine.Templates;

import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.List;

/**
 * Proves that the bundled ECJ can compile without any {@code javax.tools} /
 * {@code javax.lang.model} / {@code javax.annotation.processing} class, i.e. exactly the
 * environment Android provides.  Those packages exist on a desktop JVM, which is why the
 * "annotation processing" support of ECJ silently works there but would explode on a phone.
 */
public class EcjCompat {

    static class AndroidLikeLoader extends ClassLoader {
        AndroidLikeLoader(ClassLoader parent) {
            super(parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.startsWith("javax.tools") || name.startsWith("javax.tools.")
                    || name.startsWith("javax.lang.model") || name.startsWith("javax.annotation")
                    || name.startsWith("com.sun.") || name.startsWith("sun.")
                    || name.startsWith("jdk.")) {
                throw new ClassNotFoundException(name);
            }
            return super.loadClass(name, resolve);
        }
    }

    public static void main(String[] args) throws Exception {
        File ecj = new File(args[0]);
        File androidJar = new File(args[1]);
        File work = new File(args[2]);

        File proj = new File(work, "proj");
        Io.deleteTree(proj);
        Templates.create(proj, Templates.COUNTER, "兼容性测试", "com.compat.test");

        File gen = new File(work, "gen");
        File classes = new File(work, "classes");
        Io.deleteTree(gen);
        Io.deleteTree(classes);
        gen.mkdirs();
        classes.mkdirs();
        com.pocketforge.engine.ProjectConfig cfg = com.pocketforge.engine.ProjectConfig.load(proj);
        com.pocketforge.engine.LayoutCompiler.run(proj, cfg, gen, com.pocketforge.engine.Log.NONE);

        List<String> sources = new ArrayList<String>();
        for (File f : Io.listRecursive(new File(proj, "src"), ".java")) {
            sources.add(f.getAbsolutePath());
        }
        for (File f : Io.listRecursive(gen, ".java")) {
            sources.add(f.getAbsolutePath());
        }

        URLClassLoader loader = new URLClassLoader(new URL[]{ecj.toURI().toURL()},
                new AndroidLikeLoader(EcjCompat.class.getClassLoader()));
        Class<?> mainClass = loader.loadClass("org.eclipse.jdt.internal.compiler.batch.Main");
        Class<?> progress = loader.loadClass("org.eclipse.jdt.core.compiler.CompilationProgress");
        Method compile = mainClass.getMethod("compile", String[].class, PrintWriter.class,
                PrintWriter.class, progress);

        List<String> cmd = new ArrayList<String>();
        cmd.add("-1.8");
        cmd.add("-nowarn");
        cmd.add("-proc:none");
        cmd.add("-encoding");
        cmd.add("UTF-8");
        cmd.add("-proceedOnError");
        cmd.add("-bootclasspath");
        cmd.add(androidJar.getAbsolutePath());
        cmd.add("-d");
        cmd.add(classes.getAbsolutePath());
        cmd.addAll(sources);

        StringWriter out = new StringWriter();
        PrintWriter pw = new PrintWriter(out);
        Object result;
        try {
            result = compile.invoke(null, cmd.toArray(new String[0]), pw, pw, null);
        } catch (Throwable t) {
            System.out.println("ECJ THREW: " + t);
            t.printStackTrace(System.out);
            System.exit(2);
            return;
        }
        pw.flush();
        System.out.println("compile returned: " + result);
        System.out.println(out.toString().trim());
        int count = Io.listRecursive(classes, ".class").size();
        System.out.println("class files: " + count);
        System.out.println(Boolean.TRUE.equals(result) && count > 0
                ? "ECJ-ANDROID-OK" : "ECJ-ANDROID-FAIL");
    }
}
