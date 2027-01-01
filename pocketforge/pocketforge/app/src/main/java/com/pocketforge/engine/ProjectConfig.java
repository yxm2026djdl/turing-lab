package com.pocketforge.engine;

import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** Per-project settings, stored as plain {@code key=value} text at the project root. */
public final class ProjectConfig {

    public static final String FILE_NAME = "project.properties";

    /** "app" = activity + optional XML layout, "console" = plain Java {@code main()} app. */
    public String type = "app";
    public String appName = "我的应用";
    public String packageName = "com.example.myapp";
    public int versionCode = 1;
    public String versionName = "1.0";
    public int minSdk = 24;
    public int targetSdk = 34;
    /** light | light_noactionbar | dark_noactionbar | device */
    public String theme = "light";
    /** Fully qualified entry class for "console" projects. */
    public String mainClass = "";
    /** Comma separated fully qualified permission names, e.g. android.permission.INTERNET */
    public String permissions = "";
    public boolean debuggable = false;
    /** layout resource name used as the activity content, e.g. "activity_main". */
    public String mainLayout = "activity_main";
    /** simple class name of the launcher activity (default MainActivity). */
    public String activityName = "MainActivity";

    public File fileIn(File projectDir) {
        return new File(projectDir, FILE_NAME);
    }

    public static ProjectConfig load(File projectDir) {
        ProjectConfig c = new ProjectConfig();
        File f = new File(projectDir, FILE_NAME);
        if (!f.isFile()) {
            c.guess(projectDir);
            return c;
        }
        try {
            Properties p = new Properties();
            p.load(new StringReader(Io.readText(f).replace("\r\n", "\n")));
            c.type = p.getProperty("type", c.type).trim();
            c.appName = p.getProperty("appName", c.appName).trim();
            c.packageName = p.getProperty("packageName", c.packageName).trim();
            c.versionCode = parseInt(p.getProperty("versionCode"), c.versionCode);
            c.versionName = p.getProperty("versionName", c.versionName).trim();
            c.minSdk = parseInt(p.getProperty("minSdk"), c.minSdk);
            c.targetSdk = parseInt(p.getProperty("targetSdk"), c.targetSdk);
            c.theme = p.getProperty("theme", c.theme).trim();
            c.mainClass = p.getProperty("mainClass", c.mainClass).trim();
            c.permissions = p.getProperty("permissions", c.permissions).trim();
            c.debuggable = "true".equalsIgnoreCase(p.getProperty("debuggable", "false").trim());
            c.mainLayout = p.getProperty("mainLayout", c.mainLayout).trim();
            c.activityName = p.getProperty("activityName", c.activityName).trim();
        } catch (IOException e) {
            c.guess(projectDir);
        }
        return c;
    }

    private void guess(File projectDir) {
        appName = projectDir.getName();
        packageName = "com.example." + sanitize(projectDir.getName());
        if (new File(projectDir, "src").isDirectory()) {
            List<File> js = Io.listRecursive(new File(projectDir, "src"), ".java");
            String pkg = null;
            File main = null;
            for (File j : js) {
                if (j.getName().equals("Main.java") || j.getName().equals("MainActivity.java")) {
                    main = j;
                }
            }
            if (main != null) {
                try {
                    pkg = readPackage(main);
                } catch (IOException e) {
                    pkg = null;
                }
                if (main.getName().equals("Main.java")) {
                    type = "console";
                }
            }
            if (pkg != null && pkg.length() > 0) {
                packageName = pkg;
                mainClass = pkg + ".Main";
            }
        }
    }

    static String readPackage(File javaFile) throws IOException {
        String src = Io.readText(javaFile);
        // Java allows unicode identifiers, so accept \p{L} as well
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(?m)^\\s*package\\s+([\\p{L}_$][\\p{L}\\p{N}_$]*(?:\\.[\\p{L}_$][\\p{L}\\p{N}_$]*)*)\\s*;")
                .matcher(src);
        return m.find() ? m.group(1) : null;
    }

    /** filesystem friendly name (may keep unicode letters). */
    public static String sanitize(String name) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char ch = name.charAt(i);
            if (Character.isLetterOrDigit(ch) || ch == '_') {
                sb.append(ch);
            } else if (ch == ' ' || ch == '-' || ch == '.') {
                sb.append('_');
            }
        }
        String s = sb.toString();
        if (s.length() == 0) {
            s = "app";
        }
        if (Character.isDigit(s.charAt(0))) {
            s = "a" + s;
        }
        return s;
    }

    /**
     * ASCII-only identifier fragment for package / resource names, which must not contain
     * arbitrary unicode. Falls back to {@code appXXXX} when the name has no ascii letters.
     */
    public static String ident(String name) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char ch = Character.toLowerCase(name.charAt(i));
            if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9')) {
                sb.append(ch);
            } else if (ch == '_' || ch == '-' || ch == ' ') {
                if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '_') {
                    sb.append('_');
                }
            }
        }
        while (sb.length() > 0 && sb.charAt(sb.length() - 1) == '_') {
            sb.setLength(sb.length() - 1);
        }
        String s = sb.toString();
        if (s.length() == 0) {
            s = "app" + Integer.toHexString(Math.abs(name.hashCode()) % 0xFFFF);
        }
        if (Character.isDigit(s.charAt(0))) {
            s = "a" + s;
        }
        return s.length() > 24 ? s.substring(0, 24) : s;
    }

    private static int parseInt(String s, int def) {
        if (s == null) {
            return def;
        }
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public String save(File projectDir) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("# 掌上工坊 工程配置\n");
        sb.append("type=").append(type).append('\n');
        sb.append("appName=").append(appName).append('\n');
        sb.append("packageName=").append(packageName).append('\n');
        sb.append("versionCode=").append(versionCode).append('\n');
        sb.append("versionName=").append(versionName).append('\n');
        sb.append("minSdk=").append(minSdk).append('\n');
        sb.append("targetSdk=").append(targetSdk).append('\n');
        sb.append("theme=").append(theme).append('\n');
        sb.append("activityName=").append(activityName).append('\n');
        sb.append("mainLayout=").append(mainLayout).append('\n');
        sb.append("mainClass=").append(mainClass).append('\n');
        sb.append("permissions=").append(permissions).append('\n');
        sb.append("debuggable=").append(debuggable).append('\n');
        Io.writeText(new File(projectDir, FILE_NAME), sb.toString());
        return sb.toString();
    }

    public List<String> permissionList() {
        List<String> out = new ArrayList<String>();
        for (String s : permissions.split(",")) {
            s = s.trim();
            if (s.length() > 0) {
                out.add(s);
            }
        }
        return out;
    }

    /** Class that the launcher starts. */
    public String launcherActivity() {
        if ("console".equals(type)) {
            return packageName + ".PfConsole";
        }
        String a = activityName == null || activityName.trim().isEmpty() ? "MainActivity" : activityName.trim();
        return packageName + "." + a;
    }

    public int themeStyleId() {
        String t = theme == null ? "light" : theme.trim();
        if ("light_noactionbar".equals(t)) {
            return Axml.STYLE_MATERIAL_LIGHT_NO_ACTION_BAR;
        }
        if ("dark_noactionbar".equals(t)) {
            return Axml.STYLE_MATERIAL_NO_ACTION_BAR;
        }
        if ("device".equals(t)) {
            return Axml.STYLE_DEVICE_DEFAULT_LIGHT_DARK_ACTION_BAR;
        }
        if ("light".equals(t)) {
            return Axml.STYLE_MATERIAL_LIGHT;
        }
        return Axml.STYLE_MATERIAL_LIGHT;
    }
}
