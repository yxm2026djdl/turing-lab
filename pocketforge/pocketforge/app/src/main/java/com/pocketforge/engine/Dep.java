package com.pocketforge.engine;

import java.io.StringWriter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A library (or a toolchain component) that a build may need.
 *
 * <p>The catalog drives both the "missing dependency" detection (from ECJ error output / thrown
 * errors) and the "automatic install" step: libraries are fetched from Maven Central into the
 * project's {@code libs/} directory and verified by looking for their classes inside the jar.
 */
public final class Dep {

    public final String id;
    public final String title;
    public final String group;
    public final String artifact;
    public final String version;
    public final String fileName;
    /** "jar" or "aar" (an AAR is installed into libs/ and its classes.jar is extracted by the builder) */
    public final String packaging;
    /** bundled asset (jar) that is used instead of downloading; null for Maven libraries */
    public final String asset;
    /** package prefixes that indicate a project needs this library */
    public final String[] packages;
    /** jar entries that must exist after installing (verification) */
    public final String[] classes;
    /** other catalog ids that must be installed together with this one */
    public final String[] requires;
    /** true for components that live inside the app itself (cannot be fetched at runtime) */
    public final boolean toolchain;
    /** suggestion shown when a toolchain component is missing */
    public final String hint;
    /** SHA-1 of the published Maven artifact (Maven Central .sha1), checked after downloading */
    public String sha1;

    private Dep(String id, String title, String group, String artifact, String version, String asset,
                boolean toolchain, String hint, String[] packages, String[] classes, String[] requires,
                String packaging) {
        this.id = id;
        this.title = title;
        this.group = group;
        this.artifact = artifact;
        this.version = version;
        this.packaging = packaging == null ? "jar" : packaging;
        this.fileName = artifact == null ? null : artifact + "-" + version + "." + this.packaging;
        this.asset = asset;
        this.toolchain = toolchain;
        this.hint = hint;
        this.packages = packages == null ? new String[0] : packages;
        this.classes = classes == null ? new String[0] : classes;
        this.requires = requires == null ? new String[0] : requires;
    }

    public String spec() {
        return group == null ? id : group + ":" + artifact + ":" + version;
    }

    /** Maven Central download URL. */
    public String url() {
        return "https://repo1.maven.org/maven2/" + group.replace('.', '/') + "/" + artifact + "/"
                + version + "/" + artifact + "-" + version + "." + packaging;
    }

    public String describe() {
        if (toolchain) {
            return title + "（内置组件）";
        }
        return title + "  " + spec();
    }

    /* ================================ catalog ================================ */

    private static final List<Dep> ALL = new ArrayList<Dep>();

    private static Dep add(String id, String title, String group, String artifact, String version,
                           String[] packages, String[] classes, String[] requires) {
        return add(id, title, group, artifact, version, packages, classes, requires, null);
    }

    private static Dep add(String id, String title, String group, String artifact, String version,
                           String[] packages, String[] classes, String[] requires, String packaging) {
        Dep d = new Dep(id, title, group, artifact, version, null, false, null, packages, classes,
                requires, packaging);
        ALL.add(d);
        return d;
    }

    private static Dep toolchain(String id, String title, String[] packages, String[] classes,
                                 String hint) {
        Dep d = new Dep(id, title, null, null, null, null, true, hint, packages, classes, null, null);
        ALL.add(d);
        return d;
    }

    static {
        add("gson", "Gson (JSON 库)", "com.google.code.gson", "gson", "2.10.1",
                new String[]{"com.google.gson"}, new String[]{"com/google/gson/Gson.class"}, null);
        add("eventbus", "EventBus (AAR)", "org.greenrobot", "eventbus", "3.3.1",
                new String[]{"org.greenrobot.eventbus"},
                new String[]{"org/greenrobot/eventbus/EventBus.class"}, null, "aar");
        add("commons-io", "Apache Commons IO", "commons-io", "commons-io", "2.11.0",
                new String[]{"org.apache.commons.io"},
                new String[]{"org/apache/commons/io/IOUtils.class"}, null);
        add("commons-lang3", "Apache Commons Lang3", "org.apache.commons", "commons-lang3", "3.12.0",
                new String[]{"org.apache.commons.lang3"},
                new String[]{"org/apache/commons/lang3/StringUtils.class"}, null);
        add("joda-time", "Joda-Time", "joda-time", "joda-time", "2.10.14",
                new String[]{"org.joda.time"}, new String[]{"org/joda/time/DateTime.class"}, null);
        add("jsoup", "jsoup (HTML 解析)", "org.jsoup", "jsoup", "1.16.1",
                new String[]{"org.jsoup"}, new String[]{"org/jsoup/Jsoup.class"}, null);
        add("okio", "Okio", "com.squareup.okio", "okio", "1.17.5",
                new String[]{"okio"}, new String[]{"okio/Buffer.class"}, null);
        add("okhttp", "OkHttp 3", "com.squareup.okhttp3", "okhttp", "3.12.13",
                new String[]{"okhttp3"}, new String[]{"okhttp3/OkHttpClient.class"},
                new String[]{"okio"});
        add("failureaccess", "Guava FailureAccess", "com.google.guava", "failureaccess", "1.0.1",
                null, new String[]{"com/google/common/util/concurrent/internal/InternalFutureFailureAccess.class"},
                null);
        add("guava", "Guava", "com.google.guava", "guava", "32.1.2-jre",
                new String[]{"com.google.common"},
                new String[]{"com/google/common/collect/Lists.class"}, new String[]{"failureaccess"});

        toolchain("javax-shim", "编译组件 javax.lang.model", new String[]{"javax.lang.model",
                "javax.tools", "javax.annotation.processing"},
                new String[]{"javax/lang/model/SourceVersion.class"},
                "内置编译组件缺失（javax.lang.model），请重新安装掌上工坊");
        toolchain("ecj", "内置编译器 ECJ", new String[]{"org.eclipse.jdt"},
                new String[]{"org/eclipse/jdt/internal/compiler/batch/Main.class"},
                "内置编译器 ECJ 缺失，请重新安装掌上工坊");
        toolchain("d8", "dex 工具 D8", new String[]{"com.android.tools.r8"},
                new String[]{"com/android/tools/r8/D8.class"},
                "D8 缺失，请重新安装掌上工坊（缺少时仍可尝试 dx）");
        // digests published next to the artifacts on Maven Central
        sha("gson", "b3add478d4382b78ea20b1671390a858002feb6c");
        sha("eventbus", "0d1e95a73a95f2c02af363524fa7f90daccbc063");
        sha("commons-io", "a2503f302b11ebde7ebc3df41daebe0e4eea3689");
        sha("commons-lang3", "c6842c86792ff03b9f1d1fe2aab8dc23aa6c6f0e");
        sha("joda-time", "e021f98e50c99ac21796c7ee35eb62a737489127");
        sha("jsoup", "ae551410a16433984cd4a8603622fafa9d8299f0");
        sha("okio", "34336f82f14dde1c0752fd5f0546dbf3c3225aba");
        sha("okhttp", "00528e024f340da35cca5d679b631da85d8db9ed");
        sha("failureaccess", "1dcf1de382a0bf95a3d8b0849546c88bac1292c9");
        sha("guava", "5e64ec7e056456bef3a4bc4c6fdaef71e8ab6318");
    }

    private static void sha(String id, String hex) {
        Dep d = byId(id);
        if (d != null) {
            d.sha1 = hex;
        }
    }

    public static List<Dep> all() {
        return ALL;
    }

    public static Dep byId(String id) {
        for (Dep d : ALL) {
            if (d.id.equals(id)) {
                return d;
            }
        }
        return null;
    }

    /** @param internalName e.g. {@code com/google/gson/Gson} */
    public static Dep byClass(String internalName) {
        if (internalName == null) {
            return null;
        }
        String name = internalName.replace('.', '/');
        int dollar = name.indexOf('$');
        if (dollar > 0) {
            name = name.substring(0, dollar);
        }
        String dot = name.replace('/', '.');
        Dep best = null;
        int bestLen = -1;
        for (Dep d : ALL) {
            for (String c : d.classes) {
                if (name.equals(c) || name.startsWith(c.substring(0, c.length() - 6) + "$")) {
                    return d;
                }
            }
            for (String p : d.packages) {
                if ((dot.equals(p) || dot.startsWith(p + ".")) && p.length() > bestLen) {
                    best = d;
                    bestLen = p.length();
                }
            }
        }
        return best;
    }

    /* ================================ detection ================================ */

    private static final Pattern IMPORT_RE = Pattern.compile(
            "(?:The import|import)\\s+([A-Za-z0-9_$.]+)\\s+cannot be resolved");
    private static final Pattern PACKAGE_RE = Pattern.compile(
            "package\\s+([A-Za-z0-9_$.]+)\\s+does not exist");
    private static final Pattern TYPE_RE = Pattern.compile(
            "([A-Za-z0-9_$.]+)\\s+cannot be resolved to a type");
    private static final Pattern MISSING_RE = Pattern.compile(
            "(?:NoClassDefFoundError|ClassNotFoundException|NoSuchMethodError|NoSuchFieldError)\\s*:?\\s*([A-Za-z0-9_$/$.]+)");
    private static final Pattern FAILED_RESOLUTION = Pattern.compile(
            "Failed resolution of:\\s*L([A-Za-z0-9_/$]+);");

    /**
     * Looks at compiler / runtime output for missing packages, types or classes and maps them to
     * catalog libraries.  Only libraries that can be installed automatically are returned first.
     */
    public static List<Dep> detect(String output) {
        if (output == null) {
            return new ArrayList<Dep>();
        }
        Set<Dep> out = new LinkedHashSet<Dep>();
        Matcher m = IMPORT_RE.matcher(output);
        while (m.find()) {
            addMatch(out, m.group(1));
        }
        m = PACKAGE_RE.matcher(output);
        while (m.find()) {
            addMatch(out, m.group(1));
        }
        m = TYPE_RE.matcher(output);
        while (m.find()) {
            addMatch(out, m.group(1));
        }
        m = MISSING_RE.matcher(output);
        while (m.find()) {
            addMatch(out, m.group(1));
        }
        m = FAILED_RESOLUTION.matcher(output);
        while (m.find()) {
            addMatch(out, m.group(1));
        }
        return new ArrayList<Dep>(out);
    }

    private static void addMatch(Set<Dep> out, String token) {
        if (token == null || token.length() == 0) {
            return;
        }
        // exact class first
        Dep d = byClass(token);
        if (d != null) {
            out.add(d);
            return;
        }
        // a package prefix: e.g. "com.google.gson" or "com.google.gson.Gson" written with dots
        String t = token;
        while (true) {
            Dep byFix = byClass(t);
            if (byFix != null && !t.equals(token)) {
                out.add(byFix);
                return;
            }
            int dot = t.lastIndexOf('.');
            if (dot <= 0) {
                break;
            }
            t = t.substring(0, dot);
        }
        // a bare simple name such as "Gson": match the simple name of a catalog class
        String simple = token.substring(token.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        for (Dep dep : ALL) {
            for (String c : dep.classes) {
                String name = c.substring(c.lastIndexOf('/') + 1, c.length() - 6).toLowerCase(Locale.ROOT);
                if (name.equals(simple)) {
                    out.add(dep);
                    return;
                }
            }
        }
    }

    public static List<Dep> detect(Throwable t) {
        StringWriter sw = new StringWriter();
        t.printStackTrace(new java.io.PrintWriter(sw));
        String text = sw.toString();
        Throwable c = t;
        while (c != null) {
            if (c.getMessage() != null) {
                text += "\n" + c.getClass().getName() + ": " + c.getMessage();
            }
            c = c.getCause();
        }
        return detect(text);
    }

    @Override
    public String toString() {
        return describe();
    }
}
