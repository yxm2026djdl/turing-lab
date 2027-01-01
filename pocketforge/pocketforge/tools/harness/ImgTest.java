import com.pocketforge.engine.*;
import java.io.File;

public class ImgTest {
    public static void main(String[] a) throws Exception {
        File root = new File(a[0]);
        File icon = new File(a[1]);
        File proj = new File(root, "proj-img");
        Io.deleteTree(proj);
        Templates.create(proj, Templates.HELLO, "图片测试", "com.pf.imgtest", Io.read(icon));
        byte[] img = Io.read(icon);
        Io.write(new File(proj, "res/drawable/myphoto.png"), img);
        Io.write(new File(proj, "res/mipmap/ic_launcher.png"), img);
        Io.writeText(new File(proj, "res/layout/activity_main.xml"),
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
            + "        android:layout_width=\"wrap_content\"\n"
            + "        android:layout_height=\"wrap_content\"\n"
            + "        android:text=\"@string/hello\"\n"
            + "        android:textSize=\"@dimen/page_padding\" />\n"
            + "</LinearLayout>\n");
        AppBuilder.Request r = new AppBuilder.Request();
        r.projectDir = proj;
        r.buildDir = new File(proj, "build");
        r.apkFile = new File(root, "imgtest.apk");
        r.androidJar = new File(a[2]);
        r.keyDir = new File(root, "keys");
        r.keepIntermediate = true;
        r.log = new Log() { public void log(String s) { System.out.println(s); } };
        try {
            AppBuilder.build(r);
        } catch (Throwable t) {
            System.out.println("BUILD FAILED: " + t.getMessage());
            System.out.println("---- generated Ui.java ----");
            File ui = new File(proj, "build/gen/com/pf/imgtest/Ui.java");
            if (ui.isFile()) System.out.println(Io.readText(ui));
        }
    }
}