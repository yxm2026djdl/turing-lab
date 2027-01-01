package com.pocketforge.engine;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes a real {@code resources.arsc} (ResTable).
 * <p>
 * This is what makes images, icons, colours and strings actually work inside the APKs the
 * IDE produces: Android resolves {@code R.drawable.x} through this table to
 * {@code res/drawable/x.png} inside the zip.  Everything is emitted by hand - no aapt2.
 *
 * <pre>
 * ResTable_header
 *   global value string pool      (paths / string values)
 *   ResTable_package
 *     type string pool            ("color", "drawable", ...)
 *     key string pool             (resource names)
 *     for each type: ResTable_typeSpec + ResTable_type
 * </pre>
 */
public final class ResTable {

    public static final int TYPE_REFERENCE = 0x01;
    public static final int TYPE_STRING = 0x03;
    public static final int TYPE_DIMENSION = 0x05;
    public static final int TYPE_INT_DEC = 0x10;
    public static final int TYPE_INT_BOOLEAN = 0x12;
    public static final int TYPE_INT_COLOR_ARGB8 = 0x1c;

    public static final int UNIT_PX = 0;
    public static final int UNIT_DIP = 1;
    public static final int UNIT_SP = 2;

    private static final int CONFIG_SIZE = 64;

    private final String packageName;
    private final Map<String, Integer> ids = new LinkedHashMap<String, Integer>();
    private final List<Res> resources = new ArrayList<Res>();

    private static final class Res {
        String type;
        String name;
        int typeId;
        int entryIndex;
        int dataType;
        int data;
        String stringValue; // for TYPE_STRING, interned into the global pool at build time
    }

    public ResTable(String packageName) {
        this.packageName = packageName;
    }

    /* --------------------------------- adding -------------------------------- */

    /** @param path zip path such as {@code res/drawable/icon.png} */
    public int addFile(String type, String name, String path) {
        Res r = new Res();
        r.type = type;
        r.name = name;
        r.dataType = TYPE_STRING;
        r.stringValue = path;
        return add(r);
    }

    public int addString(String type, String name, String value) {
        Res r = new Res();
        r.type = type;
        r.name = name;
        r.dataType = TYPE_STRING;
        r.stringValue = value;
        return add(r);
    }

    public int addColor(String type, String name, int argb) {
        Res r = new Res();
        r.type = type;
        r.name = name;
        r.dataType = TYPE_INT_COLOR_ARGB8;
        r.data = argb;
        return add(r);
    }

    public int addInt(String type, String name, int value) {
        Res r = new Res();
        r.type = type;
        r.name = name;
        r.dataType = TYPE_INT_DEC;
        r.data = value;
        return add(r);
    }

    public int addBool(String type, String name, boolean value) {
        Res r = new Res();
        r.type = type;
        r.name = name;
        r.dataType = TYPE_INT_BOOLEAN;
        r.data = value ? 0xFFFFFFFF : 0;
        return add(r);
    }

    public int addDimen(String type, String name, float value, int unit) {
        Res r = new Res();
        r.type = type;
        r.name = name;
        r.dataType = TYPE_DIMENSION;
        // complex value: mantissa<<8 | radix<<4 | unit
        //   radix 0 = "23p0" (no fraction), radix 1 = "16p7" (7 fraction bits) - same as aapt2
        int radix;
        int mantissa;
        if (value == Math.rint(value) && Math.abs(value) < 8388608f) {
            radix = 0;
            mantissa = (int) value;
        } else {
            radix = 1;
            mantissa = (int) Math.round(value * 128f);
        }
        r.data = (mantissa << 8) | (radix << 4) | unit;
        return add(r);
    }

    private int add(Res r) {
        for (Res other : resources) {
            if (other.type.equals(r.type) && other.name.equals(r.name)) {
                return ids.get(r.type + "/" + r.name);
            }
        }
        resources.add(r);
        ids.put(r.type + "/" + r.name, 0); // patched in build()
        return 0;
    }

    /** @return resource id, or 0 when unknown */
    public int idOf(String type, String name) {
        Integer v = ids.get(type + "/" + name);
        return v == null ? 0 : v;
    }

    public Map<String, Integer> ids() {
        return ids;
    }

    public boolean isEmpty() {
        return resources.isEmpty();
    }

    /* --------------------------------- build --------------------------------- */

    public byte[] build() {
        // ---- assign ids: type ids 1..N (alphabetical), entry index by name ----
        List<String> typeNames = new ArrayList<String>();
        for (Res r : resources) {
            if (!typeNames.contains(r.type)) {
                typeNames.add(r.type);
            }
        }
        java.util.Collections.sort(typeNames);

        Map<String, Integer> typeIds = new LinkedHashMap<String, Integer>();
        for (int i = 0; i < typeNames.size(); i++) {
            typeIds.put(typeNames.get(i), i + 1);
        }
        for (String t : typeNames) {
            List<Res> ofType = new ArrayList<Res>();
            for (Res r : resources) {
                if (r.type.equals(t)) {
                    ofType.add(r);
                }
            }
            java.util.Collections.sort(ofType, new java.util.Comparator<Res>() {
                @Override
                public int compare(Res a, Res b) {
                    return a.name.compareTo(b.name);
                }
            });
            for (int i = 0; i < ofType.size(); i++) {
                Res r = ofType.get(i);
                r.typeId = typeIds.get(t);
                r.entryIndex = i;
                int id = 0x7f000000 | (r.typeId << 16) | i;
                ids.put(r.type + "/" + r.name, id);
            }
        }

        // ---- global value string pool ----
        List<String> valueStrings = new ArrayList<String>();
        Map<String, Integer> valueIndex = new LinkedHashMap<String, Integer>();
        for (Res r : resources) {
            if (r.stringValue != null && !valueIndex.containsKey(r.stringValue)) {
                valueIndex.put(r.stringValue, valueStrings.size());
                valueStrings.add(r.stringValue);
            }
        }

        Buf b = new Buf();
        int tableStart = b.pos();
        b.u16(0x0002);            // RES_TABLE_TYPE
        b.u16(12);                // headerSize
        b.u32(0);                 // size (patched)
        b.u32(1);                 // packageCount

        b.bytes(pool(valueStrings));

        // ---- package ----
        List<String> keyNames = new ArrayList<String>();
        Map<String, Integer> keyIndex = new LinkedHashMap<String, Integer>();
        for (Res r : resources) {
            if (!keyIndex.containsKey(r.name)) {
                keyIndex.put(r.name, keyNames.size());
                keyNames.add(r.name);
            }
        }
        byte[] typePool = pool(typeNames);
        byte[] keyPool = pool(keyNames);

        int pkgStart = b.pos();
        b.u16(0x0200);            // RES_TABLE_PACKAGE_TYPE
        b.u16(0x0120);            // headerSize = 288 (header + typeIdOffset)
        b.u32(0);                 // size (patched)
        b.u32(0x7f);              // package id
        // name: 128 UTF-16 chars
        String pkg = packageName == null ? "app" : packageName;
        for (int i = 0; i < 128; i++) {
            b.u16(i < pkg.length() ? pkg.charAt(i) : 0);
        }
        int typeStringsAt = b.pos();
        b.u32(0);                 // typeStrings (patched)
        b.u32(typeNames.size());  // lastPublicType
        int keyStringsAt = b.pos();
        b.u32(0);                 // keyStrings (patched)
        b.u32(keyNames.size());   // lastPublicKey
        b.u32(0);                 // typeIdOffset
        b.patch32(typeStringsAt, b.pos() - pkgStart);
        b.bytes(typePool);
        b.patch32(keyStringsAt, b.pos() - pkgStart);
        b.bytes(keyPool);

        // ---- one typeSpec + one type per resource type ----
        for (String t : typeNames) {
            List<Res> ofType = new ArrayList<Res>();
            for (Res r : resources) {
                if (r.type.equals(t)) {
                    ofType.add(r);
                }
            }
            java.util.Collections.sort(ofType, new java.util.Comparator<Res>() {
                @Override
                public int compare(Res a, Res b) {
                    return a.entryIndex - b.entryIndex;
                }
            });
            int typeId = typeIds.get(t);
            int count = ofType.size();

            int specStart = b.pos();
            b.u16(0x0202);            // RES_TABLE_TYPE_SPEC_TYPE
            b.u16(16);                // headerSize
            b.u32(0);                 // size (patched)
            b.u8(typeId);
            b.u8(0);
            b.u16(0);                 // res1
            b.u32(count);
            for (int i = 0; i < count; i++) {
                b.u32(0);             // config change flags
            }
            b.patch32(specStart + 4, b.pos() - specStart);

            // entry payloads
            List<byte[]> entries = new ArrayList<byte[]>();
            for (Res r : ofType) {
                Buf e = new Buf();
                e.u16(8);             // ResTable_entry size
                e.u16(0);             // flags: not complex
                e.u32(keyIndex.get(r.name));
                e.u16(8);             // Res_value size
                e.u8(0);
                e.u8(r.dataType);
                e.u32(r.dataType == TYPE_STRING ? valueIndex.get(r.stringValue) : r.data);
                entries.add(e.toBytes());
            }
            int entriesSize = 0;
            for (byte[] e : entries) {
                entriesSize += e.length;
            }

            int typeStart = b.pos();
            b.u16(0x0201);            // RES_TABLE_TYPE_TYPE
            b.u16(20 + CONFIG_SIZE);  // headerSize
            b.u32(0);                 // size (patched)
            b.u8(typeId);
            b.u8(0);
            b.u16(0);                 // res1
            b.u32(count);
            int entriesStartAt = b.pos();
            b.u32(0);                 // entriesStart (patched)
            // config: size + zeros (default config)
            b.u32(CONFIG_SIZE);
            for (int i = 4; i < CONFIG_SIZE; i++) {
                b.u8(0);
            }
            int cursor = 0;
            for (byte[] e : entries) {
                b.u32(cursor);
                cursor += e.length;
            }
            b.patch32(entriesStartAt, b.pos() - typeStart);
            for (byte[] e : entries) {
                b.bytes(e);
            }
            b.patch32(typeStart + 4, b.pos() - typeStart);
            if (entriesSize == 0) {
                // nothing
            }
        }

        b.patch32(pkgStart + 4, b.pos() - pkgStart);
        b.patch32(tableStart + 4, b.pos() - tableStart);
        return b.toBytes();
    }

    /* ------------------------------ string pool ------------------------------ */

    /** UTF-16 string pool chunk (same layout aapt2 produces). */
    static byte[] pool(List<String> strings) {
        int count = strings.size();
        int[] offsets = new int[count];
        int cursor = 0;
        for (int i = 0; i < count; i++) {
            offsets[i] = cursor;
            cursor += 2 + strings.get(i).length() * 2 + 2;
        }
        Buf b = new Buf();
        int start = b.pos();
        b.u16(0x0001);              // RES_STRING_POOL_TYPE
        b.u16(0x001c);
        b.u32(0);                   // size (patched)
        b.u32(count);
        b.u32(0);                   // styleCount
        b.u32(0);                   // flags: UTF-16
        b.u32(28 + 4 * count);      // stringsStart
        b.u32(0);                   // stylesStart
        for (int i = 0; i < count; i++) {
            b.u32(offsets[i]);
        }
        for (int i = 0; i < count; i++) {
            String s = strings.get(i);
            b.u16(s.length());
            for (int c = 0; c < s.length(); c++) {
                b.u16(s.charAt(c));
            }
            b.u16(0);
        }
        while ((b.pos() - start) % 4 != 0) {
            b.u8(0);
        }
        b.patch32(start + 4, b.pos() - start);
        return b.toBytes();
    }

    /* -------------------------------- buffer -------------------------------- */

    static final class Buf {
        private byte[] a = new byte[1024];
        private int n;

        void need(int k) {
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

        void bytes(byte[] d) {
            need(d.length);
            System.arraycopy(d, 0, a, n, d.length);
            n += d.length;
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

    static byte[] toBytes(ByteArrayOutputStream o) {
        return o.toByteArray();
    }
}
