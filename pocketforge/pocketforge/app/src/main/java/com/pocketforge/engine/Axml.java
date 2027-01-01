package com.pocketforge.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal writer for Android's binary XML format (AXML).
 * <p>
 * The IDE does not ship aapt/aapt2, so drawing a valid {@code AndroidManifest.xml}
 * (and any other resource XML) is done here.  Only the subset of the format that a
 * manifest needs is implemented: string pool (UTF-16), resource id map and the four
 * node types (start/end namespace, start/end element).
 */
public final class Axml {

    public static final String NS = "http://schemas.android.com/apk/res/android";

    public static final int TYPE_REFERENCE = 0x01;
    public static final int TYPE_STRING = 0x03;
    public static final int TYPE_INT_DEC = 0x10;
    public static final int TYPE_INT_BOOLEAN = 0x12;

    /* ---------------- android.R.attr ids (android-34 platform) ---------------- */
    public static final int ATTR_THEME = 0x01010000;
    public static final int ATTR_LABEL = 0x01010001;
    public static final int ATTR_ICON = 0x01010002;
    public static final int ATTR_NAME = 0x01010003;
    public static final int ATTR_ENABLED = 0x0101000e;
    public static final int ATTR_DEBUGGABLE = 0x0101000f;
    public static final int ATTR_EXPORTED = 0x01010010;
    public static final int ATTR_AUTHORITIES = 0x01010018;
    public static final int ATTR_GRANT_URI_PERMISSIONS = 0x0101001b;
    public static final int ATTR_LAUNCH_MODE = 0x0101001d;
    public static final int ATTR_SCREEN_ORIENTATION = 0x0101001e;
    public static final int ATTR_CONFIG_CHANGES = 0x0101001f;
    public static final int ATTR_WINDOW_SOFT_INPUT_MODE = 0x0101022b;
    public static final int ATTR_MIN_SDK_VERSION = 0x0101020c;
    public static final int ATTR_VERSION_CODE = 0x0101021b;
    public static final int ATTR_VERSION_NAME = 0x0101021c;
    public static final int ATTR_TARGET_SDK_VERSION = 0x01010270;
    public static final int ATTR_ALLOW_BACKUP = 0x01010280;
    public static final int ATTR_HARDWARE_ACCELERATED = 0x010102d3;
    public static final int ATTR_SUPPORTS_RTL = 0x010103af;
    public static final int ATTR_EXTRACT_NATIVE_LIBS = 0x010104ea;
    public static final int ATTR_USES_CLEARTEXT_TRAFFIC = 0x010104ec;
    public static final int ATTR_RESIZEABLE_ACTIVITY = 0x010104f6;
    public static final int ATTR_REQUEST_LEGACY_EXTERNAL_STORAGE = 0x01010603;

    /* ---------------- platform themes (android.R.style ids) ---------------- */
    public static final int STYLE_MATERIAL = 0x01030224;
    public static final int STYLE_MATERIAL_NO_ACTION_BAR = 0x0103022e;
    public static final int STYLE_MATERIAL_LIGHT = 0x01030237;
    public static final int STYLE_MATERIAL_LIGHT_DARK_ACTION_BAR = 0x01030238;
    public static final int STYLE_MATERIAL_LIGHT_NO_ACTION_BAR = 0x01030241;
    public static final int STYLE_DEVICE_DEFAULT = 0x01030128;
    public static final int STYLE_DEVICE_DEFAULT_NO_ACTION_BAR = 0x01030129;
    public static final int STYLE_DEVICE_DEFAULT_LIGHT_NO_ACTION_BAR = 0x0103012c;
    public static final int STYLE_DEVICE_DEFAULT_LIGHT_DARK_ACTION_BAR = 0x0103013f;

    private Axml() {
    }

    /* ================================ model ================================ */

    public static final class Attr {
        final String name;
        final int resId;
        final int type;
        final int data;
        final String str;

        private Attr(String name, int resId, int type, int data, String str) {
            this.name = name;
            this.resId = resId;
            this.type = type;
            this.data = data;
            this.str = str;
        }
    }

    public static final class El {
        final String name;
        final List<El> kids = new ArrayList<El>();
        final List<Attr> attrs = new ArrayList<Attr>();

        public El(String name) {
            this.name = name;
        }

        public El str(String attr, int resId, String value) {
            attrs.add(new Attr(attr, resId, TYPE_STRING, 0, value == null ? "" : value));
            return this;
        }

        public El num(String attr, int resId, int value) {
            attrs.add(new Attr(attr, resId, TYPE_INT_DEC, value, null));
            return this;
        }

        public El bool(String attr, int resId, boolean value) {
            attrs.add(new Attr(attr, resId, TYPE_INT_BOOLEAN, value ? 0xFFFFFFFF : 0, null));
            return this;
        }

        public El ref(String attr, int resId, int target) {
            attrs.add(new Attr(attr, resId, TYPE_REFERENCE, target, null));
            return this;
        }

        /** attribute without the android namespace (e.g. {@code package="..."}). */
        public El plain(String attr, String value) {
            attrs.add(new Attr(attr, 0, TYPE_STRING, 0, value));
            return this;
        }

        public El add(El kid) {
            kids.add(kid);
            return this;
        }
    }

    /* ================================ writer ================================ */

    public static byte[] build(El root) {
        // pass 1: string pool content, in stable order
        Map<String, Integer> pool = new LinkedHashMap<String, Integer>();
        intern(pool, "android");
        intern(pool, NS);
        collect(pool, root);

        Buf b = new Buf();
        int fileStart = b.pos();
        b.u16(0x0003);      // RES_XML_TYPE
        b.u16(0x0008);      // header size
        b.u32(0);           // size, patched later

        // ---- string pool ----
        // layout: header (28) | offsets (4*count) | string data | padding
        int count = pool.size();
        List<String> ordered = new ArrayList<String>(pool.keySet());
        int[] stringOffsets = new int[count];
        int cursor = 0;
        for (int i = 0; i < count; i++) {
            stringOffsets[i] = cursor;
            cursor += 2 + ordered.get(i).length() * 2 + 2;
        }
        int poolStart = b.pos();
        b.u16(0x0001);      // RES_STRING_POOL_TYPE
        b.u16(0x001c);      // header size
        b.u32(0);           // chunk size (patched)
        b.u32(count);       // string count
        b.u32(0);           // style count
        b.u32(0);           // flags: UTF-16
        b.u32(28 + 4 * count); // strings start
        b.u32(0);           // styles start
        for (int i = 0; i < count; i++) {
            b.u32(stringOffsets[i]);
        }
        for (int i = 0; i < count; i++) {
            String s = ordered.get(i);
            b.u16(s.length());
            for (int c = 0; c < s.length(); c++) {
                b.u16(s.charAt(c));
            }
            b.u16(0);
        }
        while ((b.pos() - poolStart) % 4 != 0) {
            b.u8(0);
        }
        b.patch32(poolStart + 4, b.pos() - poolStart);

        // ---- resource map (attribute name -> framework resource id) ----
        int[] resIds = new int[pool.size()];
        for (Attr a : allAttrs(root)) {
            if (a.resId != 0) {
                resIds[pool.get(a.name)] = a.resId;
            }
        }
        int mapStart = b.pos();
        b.u16(0x0180);      // RES_XML_RESOURCE_MAP_TYPE
        b.u16(0x0008);
        b.u32(8 + 4 * resIds.length);
        for (int id : resIds) {
            b.u32(id);
        }

        // ---- nodes ----
        startNamespace(b, pool.get("android"), pool.get(NS));
        writeElement(b, root, pool);
        endNamespace(b, pool.get("android"), pool.get(NS));

        b.patch32(fileStart + 4, b.pos() - fileStart);
        return b.toBytes();
    }

    private static void writeElement(Buf b, El el, Map<String, Integer> pool) {
        int start = b.pos();
        b.u16(0x0102);                      // RES_XML_START_ELEMENT_TYPE
        b.u16(0x0010);
        b.u32(0);
        b.u32(1);                           // line
        b.u32(0xFFFFFFFF);                  // comment = -1
        b.u32(0xFFFFFFFF);                  // ns  (manifest elements are not namespaced)
        b.u32(idx(pool, el.name));
        b.u16(20);                          // attribute start (relative to attrExt)
        b.u16(20);                          // attribute size
        b.u16(el.attrs.size());             // attribute count
        b.u16(0);                           // id index
        b.u16(0);                           // class index
        b.u16(0);                           // style index
        for (Attr a : el.attrs) {
            boolean ns = a.resId != 0;
            b.u32(ns ? idx(pool, NS) : 0xFFFFFFFF);
            b.u32(idx(pool, a.name));
            int valueData = a.type == TYPE_STRING ? idx(pool, a.str) : a.data;
            if (a.type == TYPE_STRING) {
                b.u32(valueData);               // raw value = string index
            } else {
                b.u32(0xFFFFFFFF);
            }
            b.u16(8);                       // Res_value size
            b.u8(0);
            b.u8(a.type);
            b.u32(valueData);
        }
        b.patch32(start + 4, b.pos() - start);

        for (El kid : el.kids) {
            writeElement(b, kid, pool);
        }

        int end = b.pos();
        b.u16(0x0103);                      // RES_XML_END_ELEMENT_TYPE
        b.u16(0x0010);
        b.u32(0);
        b.u32(1);
        b.u32(0xFFFFFFFF);
        b.u32(0xFFFFFFFF);
        b.u32(idx(pool, el.name));
        b.patch32(end + 4, b.pos() - end);
    }

    private static void startNamespace(Buf b, int prefix, int uri) {
        int s = b.pos();
        b.u16(0x0100);
        b.u16(0x0010);
        b.u32(0);
        b.u32(1);
        b.u32(0xFFFFFFFF);
        b.u32(prefix);
        b.u32(uri);
        b.patch32(s + 4, b.pos() - s);
    }

    private static void endNamespace(Buf b, int prefix, int uri) {
        int s = b.pos();
        b.u16(0x0101);
        b.u16(0x0010);
        b.u32(0);
        b.u32(1);
        b.u32(0xFFFFFFFF);
        b.u32(prefix);
        b.u32(uri);
        b.patch32(s + 4, b.pos() - s);
    }

    private static int idx(Map<String, Integer> pool, String s) {
        Integer i = pool.get(s);
        if (i == null) {
            throw new IllegalStateException("string not interned: " + s);
        }
        return i;
    }

    private static void intern(Map<String, Integer> pool, String s) {
        if (!pool.containsKey(s)) {
            pool.put(s, pool.size());
        }
    }

    private static void collect(Map<String, Integer> pool, El el) {
        intern(pool, el.name);
        for (Attr a : el.attrs) {
            intern(pool, a.name);
            if (a.type == TYPE_STRING) {
                intern(pool, a.str);
            }
        }
        for (El kid : el.kids) {
            collect(pool, kid);
        }
    }

    private static List<Attr> allAttrs(El el) {
        List<Attr> out = new ArrayList<Attr>();
        walk(el, out);
        return out;
    }

    private static void walk(El el, List<Attr> out) {
        out.addAll(el.attrs);
        for (El kid : el.kids) {
            walk(kid, out);
        }
    }

    /* ============================ byte buffer ============================ */

    private static final class Buf {
        private byte[] a = new byte[1024];
        private int n;

        private void need(int k) {
            if (n + k > a.length) {
                a = Arrays.copyOf(a, Math.max(a.length * 2, n + k));
            }
        }

        void u8(int v) {
            need(1);
            a[n++] = (byte) v;
        }

        void u16(int v) {
            need(2);
            a[n++] = (byte) v;
            a[n++] = (byte) (v >>> 8);
        }

        void u32(int v) {
            need(4);
            a[n++] = (byte) v;
            a[n++] = (byte) (v >>> 8);
            a[n++] = (byte) (v >>> 16);
            a[n++] = (byte) (v >>> 24);
        }

        void patch32(int at, int v) {
            a[at] = (byte) v;
            a[at + 1] = (byte) (v >>> 8);
            a[at + 2] = (byte) (v >>> 16);
            a[at + 3] = (byte) (v >>> 24);
        }

        int pos() {
            return n;
        }

        byte[] toBytes() {
            return Arrays.copyOf(a, n);
        }
    }
}
