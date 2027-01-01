package com.pocketforge.ide.app;

import android.content.Context;
import android.net.Uri;

import com.pocketforge.engine.Io;
import com.pocketforge.engine.ProjectConfig;
import com.pocketforge.engine.Templates;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Owns the project folders under {@code files/projects} and the APK output folder. */
public final class ProjectStore {

    public static final class Project {
        public final File dir;
        public ProjectConfig cfg;

        Project(File dir) {
            this.dir = dir;
            this.cfg = ProjectConfig.load(dir);
        }

        public String name() {
            return cfg.appName == null || cfg.appName.trim().isEmpty() ? dir.getName() : cfg.appName;
        }

        public long modified() {
            long newest = dir.lastModified();
            newest = Math.max(newest, new File(dir, ProjectConfig.FILE_NAME).lastModified());
            File src = new File(dir, "src");
            for (File f : Io.listRecursive(src, null)) {
                newest = Math.max(newest, f.lastModified());
            }
            for (File f : Io.listRecursive(new File(dir, "res"), null)) {
                newest = Math.max(newest, f.lastModified());
            }
            return newest;
        }

        public void reload() {
            cfg = ProjectConfig.load(dir);
        }
    }

    private final Context ctx;

    public ProjectStore(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    public File root() {
        File f = new File(ctx.getFilesDir(), "projects");
        f.mkdirs();
        return f;
    }

    public File outputDir() {
        File f = new File(ctx.getFilesDir(), "output");
        f.mkdirs();
        return f;
    }

    public File keyDir() {
        File f = new File(ctx.getFilesDir(), "keys");
        f.mkdirs();
        return f;
    }

    public File cacheDir() {
        File f = new File(ctx.getCacheDir(), "export");
        f.mkdirs();
        return f;
    }

    public List<Project> list() {
        List<Project> out = new ArrayList<Project>();
        File[] kids = root().listFiles();
        if (kids != null) {
            for (File k : kids) {
                if (k.isDirectory() && !k.getName().startsWith(".")) {
                    out.add(new Project(k));
                }
            }
        }
        Collections.sort(out, new Comparator<Project>() {
            @Override
            public int compare(Project a, Project b) {
                return Long.compare(b.modified(), a.modified());
            }
        });
        return out;
    }

    public Project byDir(File dir) {
        return new Project(dir);
    }

    public Project create(String appName, String templateId) throws IOException {
        String human = appName == null || appName.trim().isEmpty() ? "未命名工程" : appName.trim();
        String dirName = uniqueDirName(ProjectConfig.sanitize(human));
        File dir = new File(root(), dirName);
        dir.mkdirs();
        String pkg = packageFor(dirName);
        Templates.create(dir, templateId, human, pkg, templateIcon(dirName));
        if (Templates.VISUAL.equals(templateId)) {
            try {
                ProjectConfig vc = ProjectConfig.load(dir);
                com.pocketforge.visual.VisualProject.generate(ctx, dir, vc, "blocks",
                        com.pocketforge.visual.BlockProgram.sample(),
                        com.pocketforge.visual.NodeGraph.sample());
            } catch (Exception ignored) {
            }
        }
        return new Project(dir);
    }

    /** one of the four bundled app icons, picked by name so projects look different */
    private byte[] templateIcon(String seed) {
        int idx = (Math.abs(seed.hashCode()) % 4) + 1;
        try {
            InputStream in = ctx.getAssets().open("templates/icon" + idx + ".png");
            try {
                return Io.drain(in);
            } finally {
                in.close();
            }
        } catch (IOException e) {
            return null;
        }
    }

    /** Imports an image into res/drawable (or replaces the launcher icon). */
    public File importImage(Project project, Uri uri, String displayName, boolean asIcon) throws IOException {
        InputStream in = ctx.getContentResolver().openInputStream(uri);
        if (in == null) {
            throw new IOException("无法读取图片");
        }
        byte[] bytes;
        try {
            bytes = Io.drain(in);
        } finally {
            in.close();
        }
        String name = displayName == null ? "image.png" : displayName.trim();
        int dot = name.lastIndexOf('.');
        String ext = dot > 0 ? name.substring(dot + 1).toLowerCase() : "png";
        if (!ext.matches("png|jpg|jpeg|webp|gif|bmp")) {
            ext = "png";
        }
        String base = dot > 0 ? name.substring(0, dot) : name;
        String resName = ProjectConfig.ident(base);
        File dir = asIcon ? new File(project.dir, "res/mipmap") : new File(project.dir, "res/drawable");
        dir.mkdirs();
        File out = new File(dir, (asIcon ? "ic_launcher" : resName) + "." + ext);
        if (asIcon) {
            // drop other icons so the new one wins
            File[] old = dir.listFiles();
            if (old != null) {
                for (File f : old) {
                    if (f.getName().startsWith("ic_launcher.")) {
                        //noinspection ResultOfMethodCallIgnored
                        f.delete();
                    }
                }
            }
        }
        Io.write(out, bytes);
        return out;
    }

    private String uniqueDirName(String base) {
        String name = base;
        int i = 2;
        while (new File(root(), name).exists()) {
            name = base + "_" + i++;
        }
        return name;
    }

    private String packageFor(String dirName) {
        String pkg = "com.pf." + ProjectConfig.ident(dirName);
        int i = 2;
        while (packageTaken(pkg)) {
            pkg = "com.pf." + ProjectConfig.ident(dirName) + i++;
        }
        return pkg;
    }

    private boolean packageTaken(String pkg) {
        for (Project p : list()) {
            if (pkg.equals(p.cfg.packageName)) {
                return true;
            }
        }
        return false;
    }

    public void delete(Project p) {
        Io.deleteTree(p.dir);
    }

    public Project rename(Project p, String newName) throws IOException {
        p.cfg.appName = newName;
        p.cfg.save(p.dir);
        return new Project(p.dir);
    }

    /** Copies the project into a zip inside the cache dir and returns it. */
    public File exportZip(Project p) throws IOException {
        File out = new File(cacheDir(), uniqueZipName(p.name()) + ".zip");
        Io.zip(p.dir, out);
        return out;
    }

    private String uniqueZipName(String base) {
        String name = ProjectConfig.sanitize(base);
        int i = 2;
        while (new File(cacheDir(), name + ".zip").exists()) {
            name = ProjectConfig.sanitize(base) + "_" + i++;
        }
        return name;
    }

    /** Imports a .zip project (or a single .java file) chosen through SAF. */
    public Project importFrom(Uri uri, String displayName) throws IOException {
        String name = displayName == null ? "imported" : displayName;
        String base = name;
        int dot = base.lastIndexOf('.');
        if (dot > 0) {
            base = base.substring(0, dot);
        }
        String dirName = uniqueDirName(ProjectConfig.sanitize(base));
        File dir = new File(root(), dirName);
        dir.mkdirs();

        if (name.toLowerCase().endsWith(".zip")) {
            File tmp = new File(ctx.getCacheDir(), "import.zip");
            InputStream in = ctx.getContentResolver().openInputStream(uri);
            if (in == null) {
                throw new IOException("无法读取文件");
            }
            try {
                Io.write(tmp, Io.drain(in));
            } finally {
                in.close();
            }
            Io.unzip(tmp, dir);
            tmp.delete();
            // a zip may contain a single top level folder - flatten it
            File[] kids = dir.listFiles();
            if (kids != null && kids.length == 1 && kids[0].isDirectory()
                    && !new File(kids[0], ProjectConfig.FILE_NAME).exists()) {
                File inner = kids[0];
                File[] innerKids = inner.listFiles();
                if (innerKids != null) {
                    for (File k : innerKids) {
                        k.renameTo(new File(dir, k.getName()));
                    }
                }
                inner.delete();
            }
        } else {
            // single Java source file: wrap it into a minimal project
            InputStream in = ctx.getContentResolver().openInputStream(uri);
            if (in == null) {
                throw new IOException("无法读取文件");
            }
            byte[] bytes;
            try {
                bytes = Io.drain(in);
            } finally {
                in.close();
            }
            String raw = new String(bytes, "UTF-8");
            if (raw.length() > 0 && raw.charAt(0) == '\uFEFF') {
                raw = raw.substring(1);
            }
            String fileName = name.toLowerCase().endsWith(".java") ? name : name + ".java";
            String className = fileName.substring(0, fileName.length() - 5);
            String pkg = null;
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("(?m)^\\s*package\\s+([A-Za-z_][\\w.]*)\\s*;").matcher(raw);
            if (m.find()) {
                pkg = m.group(1);
            }
            boolean console = raw.contains("static void main");
            if (pkg == null) {
                pkg = packageFor(dirName);
                raw = "package " + pkg + ";\n\n" + raw;
            }
            Templates.create(dir, console ? Templates.CONSOLE : Templates.CODE_UI, base, pkg);
            File srcDir = new File(dir, "src/" + pkg.replace('.', '/'));
            // remove template sources, keep only the imported file
            for (File old : Io.listRecursive(srcDir, ".java")) {
                old.delete();
            }
            Io.writeText(new File(srcDir, className + ".java"), raw);

            ProjectConfig cfg = ProjectConfig.load(dir);
            cfg.packageName = pkg;
            cfg.appName = base;
            if (console) {
                cfg.type = "console";
                cfg.mainClass = pkg + "." + className;
            } else {
                cfg.type = "app";
                cfg.activityName = className;
            }
            cfg.save(dir);
        }

        File cfgFile = new File(dir, ProjectConfig.FILE_NAME);
        if (!cfgFile.exists()) {
            ProjectConfig cfg = ProjectConfig.load(dir);
            cfg.appName = base;
            cfg.save(dir);
        }
        return new Project(dir);
    }

    public File copyOf(File apk, String name) throws IOException {
        File out = new File(outputDir(), name);
        Io.copy(apk, out);
        return out;
    }

    /** Stream copy helper for SAF imports. */
    public static void copyStream(InputStream in, File out) throws IOException {
        Io.write(out, Io.drain(in));
    }

    public static void copyFile(File from, File to) throws IOException {
        InputStream in = new FileInputStream(from);
        try {
            copyStream(in, to);
        } finally {
            in.close();
        }
    }
}
