package com.pocketforge.ide.app;

import android.content.Context;

import com.pocketforge.engine.Dep;
import com.pocketforge.engine.Io;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipFile;

/**
 * Installs missing libraries into a project's {@code libs/} directory and verifies them.
 *
 * <p>Order of attempts: already present and valid -&gt; bundled asset -&gt; Maven Central download.
 * Every jar is verified (valid zip, expected classes present, non trivial size) before it is moved
 * into place, so a half written download can never be picked up by the next build.
 */
public final class LibInstaller {

    public interface Fetcher {
        void fetch(String url, File out) throws Exception;
    }

    public interface Log {
        void log(String line);
    }

    public static final class Result {
        public boolean ok;
        public String message;
        public File file;
    }

    /** default fetcher: plain HTTPS download from Maven Central. */
    public static final Fetcher HTTP = new Fetcher() {
        @Override
        public void fetch(String url, File out) throws Exception {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setInstanceFollowRedirects(true);
            c.setConnectTimeout(20000);
            c.setReadTimeout(90000);
            c.setRequestProperty("User-Agent", "PocketForge/1.4");
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IOException("HTTP " + code + " (" + url + ")");
            }
            InputStream in = c.getInputStream();
            FileOutputStream fo = new FileOutputStream(out);
            try {
                byte[] buf = new byte[16384];
                int n;
                long total = 0;
                while ((n = in.read(buf)) > 0) {
                    fo.write(buf, 0, n);
                    total += n;
                    if (total > 64L * 1024 * 1024) {
                        throw new IOException("文件过大");
                    }
                }
            } finally {
                in.close();
                fo.close();
                c.disconnect();
            }
        }
    };

    /** true when the jar exists, is a valid zip and contains every expected class. */
    public static boolean verify(File jar, Dep dep) {
        if (jar == null || !jar.isFile() || jar.length() < 200) {
            return false;
        }
        ZipFile z = null;
        try {
            z = new ZipFile(jar);
            if ("aar".equals(dep.packaging)) {
                // an AAR keeps its classes in an inner classes.jar
                java.util.zip.ZipEntry cj = z.getEntry("classes.jar");
                if (cj == null || cj.getSize() == 0) {
                    return false;
                }
                byte[] inner = Io.drain(z.getInputStream(cj));
                return verifyNested(inner, dep.classes);
            }
            for (String c : dep.classes) {
                if (z.getEntry(c) == null) {
                    return false;
                }
            }
            if (dep.classes.length == 0 && z.size() == 0) {
                return false;
            }
            return true;
        } catch (IOException e) {
            return false;
        } finally {
            if (z != null) {
                try {
                    z.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static boolean verifyNested(byte[] jarBytes, String[] classes) {
        java.util.zip.ZipInputStream zin = null;
        try {
            zin = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(jarBytes));
            Set<String> names = new LinkedHashSet<String>();
            java.util.zip.ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                names.add(e.getName());
            }
            for (String c : classes) {
                if (!names.contains(c)) {
                    return false;
                }
            }
            return !names.isEmpty();
        } catch (IOException t) {
            return false;
        } finally {
            if (zin != null) {
                try {
                    zin.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    public static File libFile(File projectDir, Dep dep) {
        return new File(new File(projectDir, "libs"), dep.fileName);
    }

    /**
     * Installs {@code dep} (and its required companions) into the project's libs directory.
     * Blocking; call from a worker thread.
     */
    public static Result install(Context ctx, File projectDir, Dep dep, Fetcher fetcher, Log log) {
        Result r = install(ctx, projectDir, dep, fetcher, log, new LinkedHashSet<String>());
        return r;
    }

    private static Result install(Context ctx, File projectDir, Dep dep, Fetcher fetcher, Log log,
                                  Set<String> done) {
        if (dep.toolchain) {
            return fail((dep.hint == null ? "内置组件缺失" : dep.hint) + "：" + dep.title);
        }
        if (done.contains(dep.id)) {
            Result ok = new Result();
            ok.ok = true;
            ok.file = libFile(projectDir, dep);
            ok.message = "已就绪";
            return ok;
        }
        done.add(dep.id);

        // required companions first (e.g. okhttp -> okio)
        for (String req : dep.requires) {
            Dep rd = Dep.byId(req);
            if (rd == null) {
                continue;
            }
            Result rr = install(ctx, projectDir, rd, fetcher, log, done);
            if (!rr.ok) {
                return fail("依赖 " + rd.title + " 安装失败：" + rr.message);
            }
        }

        File libs = new File(projectDir, "libs");
        libs.mkdirs();
        File target = libFile(projectDir, dep);
        if (verify(target, dep)) {
            log(log, "   " + dep.title + " 已存在并通过校验");
            Result ok = new Result();
            ok.ok = true;
            ok.file = target;
            ok.message = "已存在";
            return ok;
        }
        if (target.exists()) {
            target.delete();
        }

        File tmp = new File(libs, dep.fileName + ".part");
        if (tmp.exists()) {
            tmp.delete();
        }
        try {
            if (dep.asset != null) {
                log(log, "   从内置资源安装 " + dep.title);
                InputStream in = ctx.getAssets().open(dep.asset);
                try {
                    Io.write(tmp, Io.drain(in));
                } finally {
                    in.close();
                }
            } else {
                log(log, "   下载 " + dep.url());
                fetcher.fetch(dep.url(), tmp);
            }
        } catch (Throwable t) {
            tmp.delete();
            return fail("下载/解压失败：" + (t.getMessage() == null ? t.toString() : t.getMessage()));
        }

        if (fetcher == HTTP && dep.sha1 != null) {
            String got = sha1(tmp);
            log(log, "   SHA-1 " + got);
            if (!dep.sha1.equalsIgnoreCase(got)) {
                tmp.delete();
                return fail("校验失败：SHA-1 不匹配（期望 " + dep.sha1 + "，得到 " + got + "）");
            }
        }
        if (!verify(tmp, dep)) {
            tmp.delete();
            return fail("校验失败：下载到的文件不是有效的 jar，或缺少 " + (dep.classes.length > 0
                    ? dep.classes[0] : "类文件"));
        }
        if (!tmp.renameTo(target)) {
            try {
                Io.copy(tmp, target);
            } catch (IOException e) {
                tmp.delete();
                return fail("写入 libs 失败：" + e.getMessage());
            }
            tmp.delete();
        }
        if (!verify(target, dep)) {
            target.delete();
            return fail("校验失败：写入后的文件不完整");
        }
        log(log, "   ✔ " + dep.title + " 已安装并通过校验（" + Io.humanSize(target.length()) + "）");
        Result ok = new Result();
        ok.ok = true;
        ok.file = target;
        ok.message = "已安装";
        return ok;
    }

    private static Result fail(String msg) {
        Result r = new Result();
        r.ok = false;
        r.message = msg;
        return r;
    }

    private static void log(Log log, String line) {
        if (log != null) {
            log.log(line);
        }
    }

    private static String sha1(File f) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-1");
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            try {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    md.update(buf, 0, n);
                }
            } finally {
                in.close();
            }
            byte[] digest = md.digest();
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                String h = Integer.toHexString(b & 0xff);
                if (h.length() == 1) {
                    sb.append('0');
                }
                sb.append(h);
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }
    /** flattens a dependency list (with companions) into install order. */
    public static List<Dep> withRequires(List<Dep> deps) {
        List<Dep> out = new ArrayList<Dep>();
        Set<String> seen = new LinkedHashSet<String>();
        for (Dep d : deps) {
            addWithRequires(d, out, seen);
        }
        return out;
    }

    private static void addWithRequires(Dep d, List<Dep> out, Set<String> seen) {
        if (d == null || d.toolchain || !seen.add(d.id)) {
            return;
        }
        for (String req : d.requires) {
            addWithRequires(Dep.byId(req), out, seen);
        }
        out.add(d);
    }

    private LibInstaller() {
    }
}
