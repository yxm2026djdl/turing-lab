import com.pocketforge.engine.AppBuilder;
import com.pocketforge.engine.Io;
import com.pocketforge.engine.Log;
import com.pocketforge.engine.ProjectConfig;
import com.pocketforge.engine.Templates;
import com.pocketforge.visual.BlockProgram;
import com.pocketforge.visual.NodeGraph;
import com.pocketforge.visual.VisualCompiler;

import java.io.File;

public class VisualSmoke {
    public static void main(String[] a) throws Exception {
        File root = new File(a[0]);
        String androidJar = a[1];
        String stubs = a[2];
        String tpl = Io.readText(new File(a[3]));
        for (int mode = 0; mode < 2; mode++) {
            String name = mode == 0 ? "blocks" : "nodes";
            File proj = new File(root, "proj-visual-" + name);
            Io.deleteTree(proj);
            Templates.create(proj, Templates.CODE_UI, "visual-" + name, "com.demo.vis");
            ProjectConfig cfg = ProjectConfig.load(proj);
            String pkg = cfg.packageName;
            String main = mode == 0
                    ? VisualCompiler.mainActivity(pkg, cfg.appName, BlockProgram.sample())
                    : VisualCompiler.mainActivity(pkg, cfg.appName, NodeGraph.sample());
            String rt = VisualCompiler.runtimeSource(tpl, pkg);
            Io.writeText(new File(proj, "src/" + pkg.replace('.', '/') + "/MainActivity.java"), main);
            Io.writeText(new File(proj, "src/" + pkg.replace('.', '/') + "/PfRt.java"), rt);
            cfg.permissions = "android.permission.INTERNET,android.permission.VIBRATE";
            cfg.save(proj);
            AppBuilder.Request r = new AppBuilder.Request();
            r.projectDir = proj;
            r.buildDir = new File(proj, "build");
            r.apkFile = new File(root, "visual-" + name + ".apk");
            r.androidJar = new File(androidJar);
            r.lambdaStubsJar = new File(stubs);
            r.keyDir = new File(root, "keys");
            r.keepIntermediate = true;
            r.log = new Log() { public void log(String line) { System.out.println(line); } };
            AppBuilder.Result res = AppBuilder.build(r);
            System.out.println("=== " + name + " APK " + res.size);
        }
    }
}