package com.pocketforge.engine;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

/**
 * Writes a ZIP (the APK container) and, when a {@link SigningKey} is supplied, appends an
 * APK Signature Scheme v2 block.  Doing this by hand keeps the IDE free of aapt/apksigner.
 */
public final class ApkWriter {

    private static final int ID_APK_SIG_SCHEME_V2 = 0x7109871a;
    private static final int SIG_ALG_RSA_PKCS1_SHA256 = 0x0103;
    private static final byte[] SIG_BLOCK_MAGIC = ascii("APK Sig Block 42");
    private static final int CHUNK = 1024 * 1024;

    private ApkWriter() {
    }

    public static final class Entry {
        public final String name;
        public final byte[] data;
        public final boolean compress;
        /** required alignment of the entry data (0 = none). Used for resources.arsc / png. */
        public final int align;

        public Entry(String name, byte[] data, boolean compress) {
            this(name, data, compress, 0);
        }

        public Entry(String name, byte[] data, boolean compress, int align) {
            this.name = name;
            this.data = data;
            this.compress = compress;
            this.align = align;
        }

        /** Uncompressed + 4-byte aligned, as Android requires for resources.arsc and images. */
        public static Entry resource(String name, byte[] data) {
            return new Entry(name, data, false, 4);
        }

        public static Entry text(String name, String text) {
            try {
                return new Entry(name, text.getBytes("UTF-8"), true);
            } catch (java.io.UnsupportedEncodingException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private static final class Cd {
        String name;
        int method;
        int crc;
        int csize;
        int extraLen;
        int usize;
        int offset;
    }

    /**
     * @return the size of the produced file
     */
    public static long write(File out, List<Entry> entries, SigningKey key, Log log) throws Exception {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        List<Cd> dir = new ArrayList<Cd>();
        for (Entry e : entries) {
            Cd c = new Cd();
            c.name = e.name;
            byte[] payload = e.compress ? deflate(e.data) : e.data;
            c.method = e.compress ? 8 : 0;
            c.crc = crc(e.data);
            c.csize = payload.length;
            c.usize = e.data.length;
            c.offset = body.size();
            byte[] nameBytes = e.name.getBytes("UTF-8");
            // align the *data* of uncompressed entries (zipalign style padding in the extra field)
            int extraLen = 0;
            if (!e.compress && e.align > 1) {
                int base = c.offset + 30 + nameBytes.length;
                int pad = (e.align - (base % e.align)) % e.align;
                if (pad > 0 && pad < 4) {
                    pad += e.align;
                }
                extraLen = pad;
            }
            c.extraLen = extraLen;
            putU32(body, 0x04034b50);
            putU16(body, 20);
            putU16(body, 0x0800);       // UTF-8 names
            putU16(body, c.method);
            putU16(body, 0);            // time
            putU16(body, 0x0021);       // date: 1980-01-01
            putU32(body, c.crc);
            putU32(body, c.csize);
            putU32(body, c.usize);
            putU16(body, nameBytes.length);
            putU16(body, extraLen);
            body.write(nameBytes);
            for (int i = 0; i < extraLen; i++) {
                body.write(0);
            }
            body.write(payload);
            dir.add(c);
        }

        byte[] entriesBytes = body.toByteArray();
        byte[] cd = centralDirectory(dir);
        int cdOffset = entriesBytes.length;

        byte[] fileBytes;
        if (key == null) {
            byte[] eocd = eocd(dir.size(), cd.length, cdOffset);
            fileBytes = cat(entriesBytes, cd, eocd);
        } else {
            byte[] eocdForDigest = eocd(dir.size(), cd.length, cdOffset);
            // v2 has a single content digest per algorithm, chained over all three sections
            byte[] contentDigest = contentDigest(entriesBytes, cd, eocdForDigest);
            byte[] signedData = signedData(contentDigest, key.certDer);
            byte[] signature = key.sign(signedData);
            byte[] value = v2Value(signedData, signature, key.pubDer);
            byte[] block = signingBlock(value);
            byte[] eocd = eocd(dir.size(), cd.length, cdOffset + block.length);
            fileBytes = cat(entriesBytes, block, cd, eocd);
            if (log != null) {
                log.log("签名: v2 (RSA-2048 / SHA-256), APK Signature Block " + block.length + " 字节");
            }
        }
        Io.write(out, fileBytes);
        return fileBytes.length;
    }

    /* ------------------------------- zip parts ------------------------------- */

    private static byte[] centralDirectory(List<Cd> dir) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (Cd c : dir) {
            byte[] nameBytes = c.name.getBytes("UTF-8");
            putU32(o, 0x02014b50);
            putU16(o, 20);              // version made by
            putU16(o, 20);              // version needed
            putU16(o, 0x0800);
            putU16(o, c.method);
            putU16(o, 0);
            putU16(o, 0x0021);
            putU32(o, c.crc);
            putU32(o, c.csize);
            putU32(o, c.usize);
            putU16(o, nameBytes.length);
            putU16(o, c.extraLen);      // extra
            putU16(o, 0);               // comment
            putU16(o, 0);               // disk start
            putU16(o, 0);               // internal attrs
            putU32(o, 0);               // external attrs
            putU32(o, c.offset);
            o.write(nameBytes);
            for (int i = 0; i < c.extraLen; i++) {
                o.write(0);
            }
        }
        return o.toByteArray();
    }

    private static byte[] eocd(int count, int cdSize, int cdOffset) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        putU32(o, 0x06054b50);
        putU16(o, 0);
        putU16(o, 0);
        putU16(o, count);
        putU16(o, count);
        putU32(o, cdSize);
        putU32(o, cdOffset);
        putU16(o, 0);
        return o.toByteArray();
    }

    /* ------------------------------ v2 signing ------------------------------ */

    private static byte[] signedData(byte[] contentDigest, byte[] certDer) {
        // a "length-prefixed sequence of length-prefixed digests":
        //   outer lp -> concat( lp( u32 algorithm + lp(digest) ) )
        byte[] entry = lp(cat(u32(SIG_ALG_RSA_PKCS1_SHA256), lp(contentDigest)));
        byte[] digests = lp(entry);
        byte[] certificates = lp(lp(certDer));
        byte[] attributes = u32(0);
        return cat(digests, certificates, attributes);
    }

    private static byte[] v2Value(byte[] signedData, byte[] signature, byte[] publicKey) {
        byte[] signatures = lp(lp(cat(u32(SIG_ALG_RSA_PKCS1_SHA256), lp(signature))));
        byte[] signer = cat(lp(signedData), signatures, lp(publicKey));
        return lp(lp(signer));
    }

    private static byte[] signingBlock(byte[] value) {
        int pairLen = 4 + value.length;
        long size = (long) pairLen + 32;
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        putU64(o, size);
        putU64(o, pairLen);
        putU32(o, ID_APK_SIG_SCHEME_V2);
        o.write(value, 0, value.length);
        putU64(o, size);
        o.write(SIG_BLOCK_MAGIC, 0, SIG_BLOCK_MAGIC.length);
        return o.toByteArray();
    }

    /**
     * apksig's "content digest": every 1 MB chunk of every section is hashed as
     * {@code SHA256(0xa5 || u32(len) || chunk)}, then all chunk digests are folded into one
     * {@code SHA256(0x5a || u32(chunkCount) || chunkDigests)}.
     */
    static byte[] contentDigest(byte[]... sections) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] digests = new byte[0];
        int count = 0;
        for (byte[] data : sections) {
            for (int off = 0; off < data.length; off += CHUNK) {
                int len = Math.min(CHUNK, data.length - off);
                md.reset();
                md.update((byte) 0xa5);
                md.update(u32(len));
                md.update(data, off, len);
                byte[] d = md.digest();
                byte[] grown = new byte[digests.length + 32];
                System.arraycopy(digests, 0, grown, 0, digests.length);
                System.arraycopy(d, 0, grown, digests.length, 32);
                digests = grown;
                count++;
            }
        }
        md.reset();
        md.update((byte) 0x5a);
        md.update(u32(count));
        md.update(digests);
        return md.digest();
    }

    /* -------------------------------- helpers -------------------------------- */

    static byte[] lp(byte[] b) {
        return cat(u32(b.length), b);
    }

    static byte[] u32(int v) {
        return new byte[]{(byte) v, (byte) (v >>> 8), (byte) (v >>> 16), (byte) (v >>> 24)};
    }

    static byte[] cat(byte[]... parts) {
        int n = 0;
        for (byte[] p : parts) {
            n += p.length;
        }
        byte[] out = new byte[n];
        int at = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, out, at, p.length);
            at += p.length;
        }
        return out;
    }

    private static void putU16(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF);
        o.write((v >>> 8) & 0xFF);
    }

    private static void putU32(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF);
        o.write((v >>> 8) & 0xFF);
        o.write((v >>> 16) & 0xFF);
        o.write((v >>> 24) & 0xFF);
    }

    private static void putU64(ByteArrayOutputStream o, long v) {
        for (int i = 0; i < 8; i++) {
            o.write((int) ((v >>> (8 * i)) & 0xFF));
        }
    }

    private static byte[] ascii(String s) {
        try {
            return s.getBytes("US-ASCII");
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int crc(byte[] data) {
        CRC32 c = new CRC32();
        c.update(data, 0, data.length);
        return (int) c.getValue();
    }

    private static byte[] deflate(byte[] data) {
        // raw deflate: zip entries must not carry the zlib wrapper
        Deflater d = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
        d.setInput(data);
        d.finish();
        ByteArrayOutputStream o = new ByteArrayOutputStream(Math.max(64, data.length / 2));
        byte[] buf = new byte[8192];
        while (!d.finished()) {
            int n = d.deflate(buf);
            o.write(buf, 0, n);
        }
        d.end();
        return o.toByteArray();
    }

    static String describe(List<Entry> entries) {
        StringBuilder sb = new StringBuilder();
        for (Entry e : entries) {
            sb.append(e.name).append(" (").append(Io.humanSize(e.data.length)).append(") ");
        }
        return sb.toString().trim();
    }

}
