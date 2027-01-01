import struct, sys

apk = sys.argv[1]
data = open(apk, "rb").read()
eocd = data.rfind(b"PK\x05\x06")
cd_size, cd_off = struct.unpack_from("<II", data, eocd + 12)
magic = b"APK Sig Block 42"
mpos = data.rfind(magic)
size2 = struct.unpack_from("<Q", data, mpos - 8)[0]
block_start = mpos + 16 - 8 - size2
print("eocd", eocd, "cd_off", cd_off, "cd_size", cd_size, "block_start", block_start,
      "size", size2, "file", len(data))
o = block_start + 8
end = mpos - 8
pairs = {}
while o < end:
    pair_len = struct.unpack_from("<Q", data, o)[0]
    pid = struct.unpack_from("<I", data, o + 8)[0]
    val = data[o + 12:o + 8 + pair_len]
    pairs[pid] = val
    print("pair id=%#x len=%d vallen=%d" % (pid, pair_len, len(val)))
    o += 8 + pair_len

def u32(b, o): return struct.unpack_from("<I", b, o)[0]
def lp(b, o):
    n = u32(b, o)
    return b[o+4:o+4+n], o+4+n

val = pairs[0x7109871a]
print("--- v2 value ---")
print("value len", len(val), "first", val[:8].hex())
signers, p = lp(val, 0)
print("signers field len", len(signers), "consumed", p, "of", len(val))
off = 0
while off < len(signers):
    signer, off = lp(signers, off)
    print(" signer len", len(signer))
    sd, p1 = lp(signer, 0)
    print("  signedData", len(sd))
    dg, p2 = lp(sd, 0)
    d = 0
    while d < len(dg):
        alg = u32(dg, d); d += 4
        dig, d = lp(dg, d)
        print("   digest alg=%#x len=%d %s" % (alg, len(dig), dig.hex()[:16]))
    certs, p3 = lp(sd, p2)
    print("   certs seq len", len(certs))
    c = 0
    while c < len(certs):
        cert, c = lp(certs, c)
        print("    cert len", len(cert))
    attrs, p4 = lp(sd, p3)
    print("   attrs len", len(attrs))
    print("   signedData consumed", p4, "of", len(sd))
    sigs, p5 = lp(signer, p1)
    s = 0
    while s < len(sigs):
        alg = u32(sigs, s); s += 4
        sg, s = lp(sigs, s)
        print("   sig alg=%#x len=%d" % (alg, len(sg)))
    pk, p6 = lp(signer, p5)
    print("   pubkey len", len(pk), "signer consumed", p6, "of", len(signer))
