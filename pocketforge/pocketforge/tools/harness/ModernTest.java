import com.pocketforge.engine.AppBuilder;
import com.pocketforge.engine.Io;
import com.pocketforge.engine.Log;
import com.pocketforge.engine.Templates;
import java.io.File;

/** Regression: a project that uses a lambda and a Java 11 library must still build. */
public class ModernTest {
    public static void main(String[] args) throws Exception {
        File root = new File(args[0]);
        String androidJar = args[1];
        String stubs = args[2];
        String libJar = args[3];
        File proj = new File(root, "proj-modern");
        Io.deleteTree(proj);
        Templates.create(proj, Templates.HELLO, "modern", "com.demo.modern");
        new File(proj, "libs").mkdirs();
        Io.copy(new File(libJar), new File(proj, "libs/util.jar"));
        File main = new File(proj, "src/com/demo/modern/MainActivity.java");
        String src = Io.readText(main);
        // add a lambda based click handler and a call into the Java 11 library
        src = src.replace("setContentView(R.layout.activity_main);",
                "setContentView(R.layout.activity_main);\n"
                + "        findViewById(android.R.id.content).post(new Runnable() {\n"
                + "            public void run() {\n"
                + "                Runnable r = () -> android.util.Log.i(\"m\", \"lambda\" + p.Util.hi());\n"
                + "                r.run();\n"
                + "                System.out.println(p.Util.hi());\n"
                + "            }\n"
                + "        });");
        Io.writeText(main, src);

        AppBuilder.Request r = new AppBuilder.Request();
        r.projectDir = proj;
        r.buildDir = new File(proj, "build");
        r.apkFile = new File(root, "modern.apk");
        r.androidJar = new File(androidJar);
        r.lambdaStubsJar = new File(stubs);
        r.keyDir = new File(root, "keys");
        r.keepIntermediate = true;
        r.log = new Log() { public void log(String line) { System.out.println(line); } };
        AppBuilder.Result res = AppBuilder.build(r);
        System.out.println("=== modern apk: " + res.apk + " " + res.size);
    }
}