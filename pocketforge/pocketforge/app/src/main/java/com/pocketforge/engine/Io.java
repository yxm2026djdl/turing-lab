package com.pocketforge.engine;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Small file helpers (no android.* so the engine can also run on a plain JVM). */
public final class Io {

    private Io() {
    }

    public static String readText(File f) throws IOException {
        byte[] b = read(f);
        if (b.length >= 3 && (b[0] & 0xFF) == 0xEF && (b[1] & 0xFF) == 0xBB && (b[2] & 0xFF) == 0xBF) {
            return new String(b, 3, b.length - 3, "UTF-8");
        }
        return new String(b, "UTF-8");
    }

    public static byte[] read(File f) throws IOException {
        InputStream in = new FileInputStream(f);
        try {
            return drain(in);
        } finally {
            in.close();
        }
    }

    public static void write(File f, byte[] data) throws IOException {
        File parent = f.getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        OutputStream out = new FileOutputStream(f);
        try {
            out.write(data);
        } finally {
            out.close();
        }
    }

    /** Writes UTF-8 without a BOM (ECJ chokes on a BOM). */
    public static void writeText(File f, String text) throws IOException {
        write(f, text.getBytes("UTF-8"));
    }

    public static byte[] drain(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(Math.max(1024, in.available()));
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }

    public static void deleteTree(File f) {
        if (f == null || !f.exists()) {
            return;
        }
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) {
                for (File k : kids) {
                    deleteTree(k);
                }
            }
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    public static List<File> listRecursive(File dir, String suffix) {
        List<File> out = new ArrayList<File>();
        walk(dir, suffix, out);
        return out;
    }

    private static void walk(File dir, String suffix, List<File> out) {
        File[] kids = dir.listFiles();
        if (kids == null) {
            return;
        }
        for (File k : kids) {
            if (k.isDirectory()) {
                walk(k, suffix, out);
            } else if (suffix == null || k.getName().endsWith(suffix)) {
                out.add(k);
            }
        }
    }

    public static void copy(File from, File to) throws IOException {
        write(to, read(from));
    }

    public static void copyTree(File from, File to) throws IOException {
        if (from.isDirectory()) {
            to.mkdirs();
            File[] kids = from.listFiles();
            if (kids != null) {
                for (File k : kids) {
                    copyTree(k, new File(to, k.getName()));
                }
            }
        } else {
            copy(from, to);
        }
    }

    public static void unzip(File zip, File dir) throws IOException {
        ZipInputStream in = new ZipInputStream(new FileInputStream(zip));
        try {
            ZipEntry e;
            byte[] buf = new byte[8192];
            while ((e = in.getNextEntry()) != null) {
                File out = new File(dir, e.getName());
                if (!out.getCanonicalPath().startsWith(dir.getCanonicalPath())) {
                    continue; // zip-slip guard
                }
                if (e.isDirectory()) {
                    out.mkdirs();
                    continue;
                }
                out.getParentFile().mkdirs();
                FileOutputStream fos = new FileOutputStream(out);
                try {
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        fos.write(buf, 0, n);
                    }
                } finally {
                    fos.close();
                }
            }
        } finally {
            in.close();
        }
    }

    public static void zip(File dir, File out) throws IOException {
        ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(out));
        try {
            zipTree(dir, dir, zos);
        } finally {
            zos.close();
        }
    }

    private static void zipTree(File root, File cur, ZipOutputStream zos) throws IOException {
        File[] kids = cur.listFiles();
        if (kids == null) {
            return;
        }
        java.util.Arrays.sort(kids);
        for (File k : kids) {
            String rel = root.toURI().relativize(k.toURI()).getPath();
            if (k.isDirectory()) {
                zos.putNextEntry(new ZipEntry(rel));
                zos.closeEntry();
                zipTree(root, k, zos);
            } else {
                zos.putNextEntry(new ZipEntry(rel));
                zos.write(read(k));
                zos.closeEntry();
            }
        }
    }

    public static String humanSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024 * 1024) {
            return String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0);
        }
        return String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
