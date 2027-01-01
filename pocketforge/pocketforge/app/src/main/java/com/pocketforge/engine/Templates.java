package com.pocketforge.engine;

import java.io.File;
import java.io.IOException;

/** Project skeletons offered by the "新建工程" dialog. */
public final class Templates {

    public static final String HELLO = "hello";
    public static final String COUNTER = "counter";
    public static final String CONSOLE = "console";
    public static final String CODE_UI = "codeui";
    public static final String VISUAL = "visual";

    public static final String[] IDS = {HELLO, COUNTER, CONSOLE, CODE_UI, VISUAL};

    public static String title(String id) {
        if (COUNTER.equals(id)) {
            return "计数 + 多页面";
        }
        if (CONSOLE.equals(id)) {
            return "Java 控制台程序";
        }
        if (CODE_UI.equals(id)) {
            return "纯代码界面";
        }
        if (VISUAL.equals(id)) {
            return "可视化编程 (积木 / 节点)";
        }
        return "你好，Android（图片/字符串示例）";
    }

    public static String description(String id) {
        if (COUNTER.equals(id)) {
            return "计数界面 + 第二个页面，演示多文件、多 Activity";
        }
        if (CONSOLE.equals(id)) {
            return "没有界面，写 main() 打印结果，装到手机上看输出";
        }
        if (CODE_UI.equals(id)) {
            return "不用 XML，全部用 Java 代码创建界面";
        }
        if (VISUAL.equals(id)) {
            return "拖积木或连节点来写程序，自动生成 Java 并可构建 APK";
        }
        return "带图标、图片、字符串资源和点击事件的最小工程";
    }

    public static void create(File dir, String template, String appName, String pkg) throws IOException {
        create(dir, template, appName, pkg, null);
    }

    public static void create(File dir, String template, String appName, String pkg, byte[] iconPng)
            throws IOException {
        dir.mkdirs();
        ProjectConfig cfg = new ProjectConfig();
        cfg.type = CONSOLE.equals(template) ? "console" : "app";
        cfg.appName = appName;
        cfg.packageName = pkg;
        cfg.mainClass = CONSOLE.equals(template) ? pkg + ".Main" : "";
        cfg.mainLayout = "activity_main";
        cfg.save(dir);
        new File(dir, "res/layout").mkdirs();
        new File(dir, "res/values").mkdirs();
        new File(dir, "res/mipmap").mkdirs();
        new File(dir, "src/" + pkg.replace('.', '/')).mkdirs();
        new File(dir, "assets").mkdirs();
        new File(dir, "libs").mkdirs();

        if (iconPng != null) {
            writeBytes(dir, "res/mipmap/ic_launcher.png", iconPng);
        }

        write(dir, "res/values/strings.xml", strings(appName));

        if (CONSOLE.equals(template)) {
            write(dir, "src/" + pkg.replace('.', '/') + "/Main.java", consoleMain(pkg));
        } else if (CODE_UI.equals(template) || VISUAL.equals(template)) {
            write(dir, "src/" + pkg.replace('.', '/') + "/MainActivity.java", codeUiActivity(pkg, appName));
        } else if (COUNTER.equals(template)) {
            write(dir, "res/layout/activity_main.xml", counterLayout());
            write(dir, "res/layout/about.xml", aboutLayout());
            write(dir, "src/" + pkg.replace('.', '/') + "/MainActivity.java", counterActivity(pkg));
            write(dir, "src/" + pkg.replace('.', '/') + "/AboutActivity.java", aboutActivity(pkg));
        } else {
            write(dir, "res/layout/activity_main.xml", helloLayout());
            write(dir, "src/" + pkg.replace('.', '/') + "/MainActivity.java", helloActivity(pkg));
        }
        write(dir, "README.md", readme(appName, pkg, template));
    }

    private static void write(File dir, String rel, String content) throws IOException {
        Io.writeText(new File(dir, rel), content);
    }

    private static void writeBytes(File dir, String rel, byte[] data) throws IOException {
        Io.write(new File(dir, rel), data);
    }

    private static String join(String... lines) {
        StringBuilder sb = new StringBuilder();
        for (String l : lines) {
            sb.append(l).append('\n');
        }
        return sb.toString();
    }

    /* ------------------------------- resources ------------------------------- */

    private static String strings(String appName) {
        String safe = appName == null ? "我的应用" : appName.replace("&", "&amp;").replace("<", "&lt;");
        return join(
                "<?xml version=\"1.0\" encoding=\"utf-8\"?>",
                "<resources>",
                "    <string name=\"app_name\">" + safe + "</string>",
                "    <string name=\"hello\">你好，掌上工坊</string>",
                "    <string name=\"tip\">改完布局，点下面的按钮试试：</string>",
                "    <string name=\"tap_me\">点我一下</string>",
                "    <string name=\"about\">关于</string>",
                "    <string name=\"about_text\">这个应用完全在手机上编译、打包、签名。\\n\\n布局 XML 会被翻译成 Java，"
                        + "图片和字符串走真正的资源表(resources.arsc)。</string>",
                "    <color name=\"accent\">#FF2F6FED</color>",
                "    <color name=\"text_primary\">#FF16202B</color>",
                "    <color name=\"text_secondary\">#FF5A6673</color>",
                "    <dimen name=\"page_padding\">24dp</dimen>",
                "</resources>");
    }

    /* ------------------------------- templates ------------------------------- */

    private static String helloLayout() {
        return join(
                "<?xml version=\"1.0\" encoding=\"utf-8\"?>",
                "<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"",
                "    android:layout_width=\"match_parent\"",
                "    android:layout_height=\"match_parent\"",
                "    android:orientation=\"vertical\"",
                "    android:padding=\"@dimen/page_padding\"",
                "    android:background=\"#FFF7F9FC\">",
                "",
                "    <ImageView",
                "        android:id=\"@+id/iv_logo\"",
                "        android:layout_width=\"76dp\"",
                "        android:layout_height=\"76dp\"",
                "        android:src=\"@mipmap/ic_launcher\"",
                "        android:scaleType=\"fitCenter\" />",
                "",
                "    <TextView",
                "        android:id=\"@+id/tv_title\"",
                "        android:layout_width=\"wrap_content\"",
                "        android:layout_height=\"wrap_content\"",
                "        android:layout_marginTop=\"18dp\"",
                "        android:text=\"@string/hello\"",
                "        android:textColor=\"@color/text_primary\"",
                "        android:textSize=\"26sp\"",
                "        android:textStyle=\"bold\" />",
                "",
                "    <TextView",
                "        android:id=\"@+id/tv_msg\"",
                "        android:layout_width=\"match_parent\"",
                "        android:layout_height=\"wrap_content\"",
                "        android:layout_marginTop=\"10dp\"",
                "        android:text=\"@string/tip\"",
                "        android:textColor=\"@color/text_secondary\"",
                "        android:textSize=\"15sp\" />",
                "",
                "    <Button",
                "        android:id=\"@+id/btn_hello\"",
                "        android:layout_width=\"match_parent\"",
                "        android:layout_height=\"wrap_content\"",
                "        android:layout_marginTop=\"26dp\"",
                "        android:text=\"@string/tap_me\"",
                "        android:textSize=\"16sp\" />",
                "",
                "</LinearLayout>");
    }

    private static String helloActivity(String pkg) {
        return join(
                "package " + pkg + ";",
                "",
                "import android.app.Activity;",
                "import android.os.Bundle;",
                "import android.view.View;",
                "import android.widget.Button;",
                "import android.widget.TextView;",
                "",
                "public class MainActivity extends Activity {",
                "",
                "    private int count = 0;",
                "",
                "    @Override",
                "    protected void onCreate(Bundle savedInstanceState) {",
                "        super.onCreate(savedInstanceState);",
                "        // Ui / R 由 res/ 目录自动生成",
                "        setContentView(Ui.build(this, R.layout.activity_main));",
                "",
                "        final TextView msg = findViewById(R.id.tv_msg);",
                "        Button btn = findViewById(R.id.btn_hello);",
                "        btn.setOnClickListener(new View.OnClickListener() {",
                "            @Override",
                "            public void onClick(View v) {",
                "                count++;",
                "                msg.setText(\"已经点了 \" + count + \" 次\");",
                "            }",
                "        });",
                "    }",
                "}");
    }

    private static String counterLayout() {
        return join(
                "<?xml version=\"1.0\" encoding=\"utf-8\"?>",
                "<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"",
                "    android:layout_width=\"match_parent\"",
                "    android:layout_height=\"match_parent\"",
                "    android:background=\"#FF0F1720\"",
                "    android:gravity=\"center\"",
                "    android:orientation=\"vertical\"",
                "    android:padding=\"@dimen/page_padding\">",
                "",
                "    <TextView",
                "        android:layout_width=\"wrap_content\"",
                "        android:layout_height=\"wrap_content\"",
                "        android:text=\"@string/app_name\"",
                "        android:textColor=\"#FF8B98A5\"",
                "        android:textSize=\"15sp\" />",
                "",
                "    <TextView",
                "        android:id=\"@+id/tv_count\"",
                "        android:layout_width=\"wrap_content\"",
                "        android:layout_height=\"wrap_content\"",
                "        android:layout_marginTop=\"8dp\"",
                "        android:text=\"0\"",
                "        android:textColor=\"#FF4DA3FF\"",
                "        android:textSize=\"72sp\"",
                "        android:textStyle=\"bold\" />",
                "",
                "    <LinearLayout",
                "        android:layout_width=\"match_parent\"",
                "        android:layout_height=\"wrap_content\"",
                "        android:layout_marginTop=\"24dp\"",
                "        android:orientation=\"horizontal\">",
                "",
                "        <Button",
                "            android:id=\"@+id/btn_minus\"",
                "            android:layout_width=\"0dp\"",
                "            android:layout_height=\"wrap_content\"",
                "            android:layout_marginRight=\"8dp\"",
                "            android:layout_weight=\"1\"",
                "            android:text=\"－ 1\"",
                "            android:textSize=\"18sp\" />",
                "",
                "        <Button",
                "            android:id=\"@+id/btn_plus\"",
                "            android:layout_width=\"0dp\"",
                "            android:layout_height=\"wrap_content\"",
                "            android:layout_marginLeft=\"8dp\"",
                "            android:layout_weight=\"1\"",
                "            android:text=\"＋ 1\"",
                "            android:textSize=\"18sp\" />",
                "    </LinearLayout>",
                "",
                "    <Button",
                "        android:id=\"@+id/btn_reset\"",
                "        android:layout_width=\"match_parent\"",
                "        android:layout_height=\"wrap_content\"",
                "        android:layout_marginTop=\"12dp\"",
                "        android:text=\"归零\"",
                "        android:textSize=\"15sp\" />",
                "",
                "    <Button",
                "        android:id=\"@+id/btn_about\"",
                "        android:layout_width=\"match_parent\"",
                "        android:layout_height=\"wrap_content\"",
                "        android:layout_marginTop=\"8dp\"",
                "        android:onClick=\"openAbout\"",
                "        android:text=\"@string/about\"",
                "        android:textSize=\"15sp\" />",
                "",
                "</LinearLayout>");
    }

    private static String aboutLayout() {
        return join(
                "<?xml version=\"1.0\" encoding=\"utf-8\"?>",
                "<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"",
                "    android:layout_width=\"match_parent\"",
                "    android:layout_height=\"match_parent\"",
                "    android:background=\"#FF0F1720\"",
                "    android:orientation=\"vertical\"",
                "    android:padding=\"@dimen/page_padding\">",
                "",
                "    <ImageView",
                "        android:layout_width=\"64dp\"",
                "        android:layout_height=\"64dp\"",
                "        android:scaleType=\"fitCenter\"",
                "        android:src=\"@mipmap/ic_launcher\" />",
                "",
                "    <TextView",
                "        android:layout_width=\"wrap_content\"",
                "        android:layout_height=\"wrap_content\"",
                "        android:layout_marginTop=\"16dp\"",
                "        android:text=\"@string/about_text\"",
                "        android:textColor=\"#FFC8D2DD\"",
                "        android:textSize=\"15sp\" />",
                "",
                "</LinearLayout>");
    }

    private static String counterActivity(String pkg) {
        return join(
                "package " + pkg + ";",
                "",
                "import android.app.Activity;",
                "import android.content.Intent;",
                "import android.os.Bundle;",
                "import android.view.View;",
                "import android.widget.TextView;",
                "",
                "public class MainActivity extends Activity {",
                "",
                "    private int count = 0;",
                "    private TextView label;",
                "",
                "    @Override",
                "    protected void onCreate(Bundle savedInstanceState) {",
                "        super.onCreate(savedInstanceState);",
                "        setContentView(Ui.build(this, R.layout.activity_main));",
                "",
                "        label = findViewById(R.id.tv_count);",
                "        findViewById(R.id.btn_plus).setOnClickListener(new View.OnClickListener() {",
                "            @Override public void onClick(View v) { change(1); }",
                "        });",
                "        findViewById(R.id.btn_minus).setOnClickListener(new View.OnClickListener() {",
                "            @Override public void onClick(View v) { change(-1); }",
                "        });",
                "        findViewById(R.id.btn_reset).setOnClickListener(new View.OnClickListener() {",
                "            @Override public void onClick(View v) {",
                "                count = 0;",
                "                render();",
                "            }",
                "        });",
                "        render();",
                "    }",
                "",
                "    /** 布局里 android:onClick=\"openAbout\" 会调用这里 */",
                "    public void openAbout(View v) {",
                "        startActivity(new Intent(this, AboutActivity.class));",
                "    }",
                "",
                "    private void change(int delta) {",
                "        count += delta;",
                "        render();",
                "    }",
                "",
                "    private void render() {",
                "        label.setText(String.valueOf(count));",
                "    }",
                "}");
    }

    private static String aboutActivity(String pkg) {
        return join(
                "package " + pkg + ";",
                "",
                "import android.app.Activity;",
                "import android.os.Bundle;",
                "",
                "/** 第二个页面：构建时会自动注册进 AndroidManifest。 */",
                "public class AboutActivity extends Activity {",
                "",
                "    @Override",
                "    protected void onCreate(Bundle savedInstanceState) {",
                "        super.onCreate(savedInstanceState);",
                "        setContentView(Ui.build(this, R.layout.about));",
                "    }",
                "}");
    }

    private static String codeUiActivity(String pkg, String appName) {
        return join(
                "package " + pkg + ";",
                "",
                "import android.app.Activity;",
                "import android.graphics.Color;",
                "import android.graphics.Typeface;",
                "import android.os.Bundle;",
                "import android.view.Gravity;",
                "import android.view.View;",
                "import android.widget.Button;",
                "import android.widget.ImageView;",
                "import android.widget.LinearLayout;",
                "import android.widget.TextView;",
                "",
                "/** 不使用 XML 布局，全部用 Java 代码创建界面。 */",
                "public class MainActivity extends Activity {",
                "",
                "    @Override",
                "    protected void onCreate(Bundle savedInstanceState) {",
                "        super.onCreate(savedInstanceState);",
                "        int pad = (int) (24 * getResources().getDisplayMetrics().density);",
                "",
                "        LinearLayout root = new LinearLayout(this);",
                "        root.setOrientation(LinearLayout.VERTICAL);",
                "        root.setGravity(Gravity.CENTER);",
                "        root.setBackgroundColor(Color.parseColor(\"#0F1720\"));",
                "        root.setPadding(pad, pad, pad, pad);",
                "",
                "        ImageView logo = new ImageView(this);",
                "        logo.setImageResource(R.mipmap.ic_launcher);",
                "        LinearLayout.LayoutParams llp =",
                "                new LinearLayout.LayoutParams(pad * 3, pad * 3);",
                "        root.addView(logo, llp);",
                "",
                "        TextView title = new TextView(this);",
                "        title.setText(\"" + appName + "\");",
                "        title.setTextSize(26);",
                "        title.setTextColor(Color.WHITE);",
                "        title.setTypeface(Typeface.DEFAULT_BOLD);",
                "        title.setGravity(Gravity.CENTER);",
                "        root.addView(title);",
                "",
                "        final TextView msg = new TextView(this);",
                "        msg.setText(\"界面完全由 Java 代码创建\");",
                "        msg.setTextSize(15);",
                "        msg.setTextColor(Color.parseColor(\"#8B98A5\"));",
                "        msg.setGravity(Gravity.CENTER);",
                "        root.addView(msg);",
                "",
                "        Button btn = new Button(this);",
                "        btn.setText(\"换个颜色\");",
                "        btn.setOnClickListener(new View.OnClickListener() {",
                "            @Override public void onClick(View v) {",
                "                msg.setText(\"现在时间：\" + System.currentTimeMillis() % 100000);",
                "            }",
                "        });",
                "        root.addView(btn);",
                "",
                "        setContentView(root);",
                "    }",
                "}");
    }

    private static String consoleMain(String pkg) {
        return join(
                "package " + pkg + ";",
                "",
                "import java.util.List;",
                "import java.util.ArrayList;",
                "",
                "/** 控制台程序：装到手机上运行，输出会显示在屏幕里。 */",
                "public class Main {",
                "",
                "    public static void main(String[] args) {",
                "        System.out.println(\"Hello，掌上工坊！\");",
                "        System.out.println(\"这段 Java 代码正在你的手机上运行。\");",
                "        System.out.println();",
                "",
                "        for (int i = 1; i <= 5; i++) {",
                "            System.out.println(\"第 \" + i + \" 次循环，平方 = \" + (i * i));",
                "        }",
                "",
                "        int sum = 0;",
                "        for (int i = 1; i <= 100; i++) {",
                "            sum += i;",
                "        }",
                "        System.out.println();",
                "        System.out.println(\"1 + 2 + ... + 100 = \" + sum);",
                "",
                "        List<String> list = new ArrayList<String>();",
                "        list.add(\"第一个\");",
                "        list.add(\"第二个\");",
                "        System.out.println(\"集合内容: \" + list);",
                "        System.out.println();",
                "        System.out.println(\"改改代码，重新构建，看看变化。\");",
                "    }",
                "}");
    }

    private static String readme(String appName, String pkg, String template) {
        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(appName).append("\n\n");
        sb.append("- 包名: `").append(pkg).append("`\n");
        sb.append("- 模板: ").append(title(template)).append("\n\n");
        sb.append("## 目录\n\n");
        sb.append("```\n");
        sb.append("src/                    Java 源码（可以有任意多个包和文件）\n");
        sb.append("res/layout/             XML 布局（构建时自动转成 Java）\n");
        sb.append("res/drawable/           图片（png/jpg，直接放进 APK）\n");
        sb.append("res/mipmap/             应用图标（ic_launcher.png）\n");
        sb.append("res/values/strings.xml  字符串、颜色、尺寸\n");
        sb.append("assets/                 原样打包的文件\n");
        sb.append("libs/                   第三方 jar\n");
        sb.append("project.properties      工程配置\n");
        sb.append("```\n\n");
        sb.append("## 说明\n\n");
        sb.append("1. 布局用 `setContentView(Ui.build(this, R.layout.activity_main))` 加载，\n");
        sb.append("   `Ui.java` / `R.java` 由 res/ 目录自动生成。\n");
        sb.append("2. 图片：把 png 放进 `res/drawable/`，布局里写 `android:src=\"@drawable/名字\"`。\n");
        sb.append("3. 多页面：再写一个 `extends Activity` 的类，构建时会自动注册进清单，\n");
        sb.append("   用 `startActivity(new Intent(this, XxxActivity.class))` 跳转。\n");
        sb.append("4. 编译使用 ECJ（Java 8 语法），不支持 lambda、`var`。\n");
        return sb.toString();
    }

    private Templates() {
    }
}
