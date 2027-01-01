import com.pocketforge.engine.AppBuilder;
import com.pocketforge.engine.Io;
import com.pocketforge.engine.Log;
import com.pocketforge.engine.Templates;

import java.io.File;

/** JVM harness: exercises the exact engine code the app runs, then we verify the APK with aapt2/apksigner. */
public class Harness {

    public static void main(String[] args) throws Exception {
        File root = new File(args.length > 0 ? args[0] : "_harness");
        String androidJar = args.length > 1 ? args[1]
                : "D:\\df\\android-sdk\\platforms\\android-34\\android.jar";
        String template = args.length > 2 ? args[2] : Templates.HELLO;

        File proj = new File(root, "proj-" + template);
        Io.deleteTree(proj);
        Io.deleteTree(new File(root, "build-" + template));
        byte[] icon = null;
        if (args.length > 3) {
            File iconFile = new File(args[3]);
            if (iconFile.isFile()) {
                icon = Io.read(iconFile);
            }
        }
        Templates.create(proj, template, "示例·" + template, "com.demo." + template, icon);

        AppBuilder.Request r = new AppBuilder.Request();
        r.projectDir = proj;
        r.buildDir = new File(proj, "build");
        r.apkFile = new File(root, template + ".apk");
        r.androidJar = new File(androidJar);
        r.keyDir = new File(root, "keys");
        if (args.length > 4) {
            File stubs = new File(args[4]);
            if (stubs.isFile()) {
                r.lambdaStubsJar = stubs;
            }
        }
        r.keepIntermediate = true;
        r.log = new Log() {
            @Override
            public void log(String line) {
                System.out.println(line);
            }
        };

        AppBuilder.Result res = AppBuilder.build(r);
        System.out.println("=== APK: " + res.apk.getAbsolutePath() + " (" + res.size + " bytes) ===");
        System.out.println("=== cert sha256: " + res.key.sha256Fingerprint);
    }
}
