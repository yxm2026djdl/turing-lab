import struct, sys, zipfile, os, re

def read_constant_pool(data):
    """returns (classes, refs) where refs = list of (tag, class_index, name_and_type_index)"""
    n = struct.unpack_from(">H", data, 8)[0]
    i = 10
    classes = []
    methods = []
    pool = {}
    idx = 1
    while idx < n:
        tag = data[i]
        i += 1
        if tag == 1:
            ln = struct.unpack_from(">H", data, i)[0]
            pool[idx] = data[i+2:i+2+ln].decode("utf-8", "replace")
            i += 2 + ln
        elif tag in (7, 8, 16, 19, 20):
            v = struct.unpack_from(">H", data, i)[0]
            pool[idx] = ("ref", tag, v)
            i += 2
        elif tag in (15,):
            i += 3
        elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
            if tag in (9, 10, 11):
                a, b = struct.unpack_from(">HH", data, i)
                methods.append((tag, a, b))
            if tag == 12:
                a, b = struct.unpack_from(">HH", data, i)
                pool[idx] = ("nat", a, b)
            i += 4
        elif tag in (5, 6):
            i += 8
            idx += 1
        else:
            raise ValueError("tag %d" % tag)
        idx += 1
    out = []
    for tag, a, b in methods:
        cls = pool.get(a)
        if isinstance(cls, tuple):
            clsname = pool.get(cls[2])
        else:
            clsname = None
        nat = pool.get(b)
        name = pool.get(nat[1]) if isinstance(nat, tuple) else None
        out.append((clsname, name))
    return out

def scan(jar, android_classes):
    z = zipfile.ZipFile(jar)
    missing = {}
    suspicious = {}
    for n in z.namelist():
        if not n.endswith(".class"):
            continue
        data = z.read(n)
        try:
            refs = read_constant_pool(data)
        except Exception as e:
            continue
        for clsname, name in refs:
            if clsname and (clsname.startswith("java/") or clsname.startswith("javax/")
                            or clsname.startswith("jdk/") or clsname.startswith("sun/")):
                if clsname not in android_classes:
                    missing.setdefault(clsname, set()).add(name or "")
                if name in ("isBlank", "strip", "repeat", "lines", "of", "copyOf",
                            "toUnmodifiableList", "requireNonNullElse", "isEmpty"):
                    suspicious.setdefault(clsname + "." + str(name), set()).add(n)
    return missing, suspicious

jar = sys.argv[1]
android_jar = sys.argv[2]
az = zipfile.ZipFile(android_jar)
android_classes = set()
for n in az.namelist():
    if n.endswith(".class"):
        android_classes.add(n[:-6])
print("android classes:", len(android_classes))
missing, suspicious = scan(jar, android_classes)
print("### missing java.* classes in android.jar (%d)" % len(missing))
for k in sorted(missing)[:40]:
    print("  ", k, "used", len(missing[k]), "x")
print("### suspicious method names (%d)" % len(suspicious))
for k in sorted(suspicious)[:30]:
    print("  ", k)
