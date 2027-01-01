import struct, sys, zipfile

apk = sys.argv[1]
z = zipfile.ZipFile(apk)
data = z.read("AndroidManifest.xml")

def u16(o): return struct.unpack_from("<H", data, o)[0]
def u32(o): return struct.unpack_from("<I", data, o)[0]

print("total", len(data))
t, hs, size = u16(0), u16(2), u32(4)
print("xml chunk type=%#x hs=%d size=%d" % (t, hs, size))

o = 8
pt, phs, psize = u16(o), u16(o+2), u32(o+4)
sc, styc, flags, sstart, stystart = u32(o+8), u32(o+12), u32(o+16), u32(o+20), u32(o+24)
print("pool type=%#x hs=%d size=%d count=%d styleCount=%d flags=%#x stringsStart=%d stylesStart=%d"
      % (pt, phs, psize, sc, styc, flags, sstart, stystart))
offs = [u32(o+phs+4*i) for i in range(sc)]
strings = []
for i, off in enumerate(offs):
    base = o + sstart + off
    ln = u16(base)
    s = data[base+2:base+2+ln*2].decode("utf-16-le")
    strings.append(s)
print("strings:", strings)

o += psize
mt, mhs, msize = u16(o), u16(o+2), u32(o+4)
print("map type=%#x hs=%d size=%d" % (mt, mhs, msize))
ids = [u32(o+8+4*i) for i in range((msize-8)//4)]
print("map ids len", len(ids), ["%#x" % x for x in ids if x])
o += msize

def node(o):
    t, hs, sz = u16(o), u16(o+2), u32(o+4)
    line, comment = u32(o+8), u32(o+12)
    return t, hs, sz, line, comment

while o < len(data):
    t, hs, sz, line, comment = node(o)
    if t == 0x0100 or t == 0x0101:
        print("%04x namespace prefix=%s uri=%s" % (t, strings[u32(o+16)], strings[u32(o+20)]))
    elif t == 0x0102:
        nsidx, name = u32(o+16), u32(o+20)
        astart, asize, acount = u16(o+24), u16(o+26), u16(o+28)
        print("%04x start el name=%s astart=%d asize=%d acount=%d" % (t, strings[name], astart, asize, acount))
        abase = o + 16 + astart
        for i in range(acount):
            a = abase + i * asize
            ans, aname, araw = u32(a), u32(a+4), u32(a+8)
            vsize, vres0, vtype, vdata = u16(a+12), data[a+14], data[a+15], u32(a+16)
            nm = strings[aname]
            raw = "(none)" if araw == 0xFFFFFFFF else strings[araw]
            if vtype == 3:
                val = repr(strings[vdata])
            elif vtype == 1:
                val = "@%#x" % vdata
            elif vtype == 0x10:
                val = str(struct.unpack("<i", struct.pack("<I", vdata))[0])
            elif vtype == 0x12:
                val = "true" if vdata == 0xFFFFFFFF else "false"
            else:
                val = "type=%#x data=%#x" % (vtype, vdata)
            print("     attr %-22s raw=%-14s type=%#04x val=%s" % (nm, raw, vtype, val))
    elif t == 0x0103:
        print("%04x end el name=%s" % (t, strings[u32(o+20)]))
    else:
        print("%04x unknown size=%d" % (t, sz))
        break
    o += sz
