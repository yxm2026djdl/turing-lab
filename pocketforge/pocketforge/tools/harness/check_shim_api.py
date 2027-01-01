"""Checks that every java.* class / method / field referenced by a jar exists in android.jar.

Android's java.* is not the JDK: code compiled against a JDK may call APIs that do not exist on the
phone (Runtime.version() is the mistake that broke PocketForge 1.4/1.5).  Compiling sources against
android.jar avoids this; for prebuilt jars this script verifies the same property.

usage: python check_shim_api.py <jar> <android.jar>
"""
import struct
import sys
import zipfile


def parse(data):
    cp = {}
    n = struct.unpack_from(">H", data, 8)[0]
    i = 10
    idx = 1
    while idx < n:
        tag = data[i]
        i += 1
        if tag == 1:
            ln = struct.unpack_from(">H", data, i)[0]
            cp[idx] = ("U", data[i + 2:i + 2 + ln].decode("utf-8", "replace"))
            i += 2 + ln
        elif tag in (3, 4):
            i += 4
        elif tag in (5, 6):
            i += 8
            idx += 1
        elif tag in (7, 8, 16, 19, 20):
            cp[idx] = (tag, struct.unpack_from(">H", data, i)[0])
            i += 2
        elif tag == 15:
            i += 3
        elif tag in (9, 10, 11, 12, 17, 18):
            cp[idx] = (tag, struct.unpack_from(">HH", data, i))
            i += 4
        else:
            raise ValueError("constant tag %d" % tag)
        idx += 1
    return cp, i


def utf(cp, i):
    v = cp.get(i)
    return v[1] if v and v[0] == "U" else None


def class_name(cp, i):
    v = cp.get(i)
    if v and v[0] == 7:
        a = v[1][0] if isinstance(v[1], tuple) else v[1]
        return utf(cp, a)
    return None


def nat(cp, i):
    v = cp.get(i)
    if v and v[0] == 12:
        a, b = v[1]
        return utf(cp, a), utf(cp, b)
    return None, None


def structure(data):
    """returns (info, refs) where info has super, interfaces, methods, fields and refs are
    (kind, owner, name, descriptor) for Fieldref/Methodref/InterfaceMethodref (kind 9/10/11)."""
    cp, i = parse(data)
    access, this_i, super_i, icount = struct.unpack_from(">HHHH", data, i)
    i += 8
    interfaces = []
    for _ in range(icount):
        interfaces.append(class_name(cp, struct.unpack_from(">H", data, i)[0]))
        i += 2

    def members(i):
        cnt = struct.unpack_from(">H", data, i)[0]
        i += 2
        out = []
        for _ in range(cnt):
            acc, ni, di, ac = struct.unpack_from(">HHHH", data, i)
            i += 8
            for _ in range(ac):
                alen = struct.unpack_from(">HI", data, i)[1]
                i += 6 + alen
            out.append((utf(cp, ni), utf(cp, di)))
        return i, out

    i, fields = members(i)
    i, methods = members(i)
    refs = []
    for v in cp.values():
        if isinstance(v, tuple) and v[0] in (9, 10, 11):
            a, b = v[1]
            owner = class_name(cp, a)
            name, desc = nat(cp, b)
            refs.append((v[0], owner, name, desc))
    info = {
        "super": class_name(cp, super_i),
        "interfaces": interfaces,
        "methods": set(methods),
        "fields": set(fields),
    }
    return info, refs


def main():
    jar_path, android_path = sys.argv[1], sys.argv[2]
    az = zipfile.ZipFile(android_path)
    cache = {}

    def load(name):
        if name in cache:
            return cache[name]
        try:
            info, _ = structure(az.read(name + ".class"))
        except Exception:
            info = None
        cache[name] = info
        return info

    def has_member(cls, member, table, seen=None):
        if seen is None:
            seen = set()
        if cls in seen or cls is None:
            return False
        seen.add(cls)
        info = load(cls)
        if info is None:
            return False
        if member in info[table]:
            return True
        if has_member(info["super"], member, table, seen):
            return True
        for iface in info["interfaces"]:
            if has_member(iface, member, table, seen):
                return True
        return False

    z = zipfile.ZipFile(jar_path)
    missing = []
    checked = 0
    for n in z.namelist():
        if not n.endswith(".class"):
            continue
        data = z.read(n)
        info, refs = structure(data)
        # the class itself must exist on Android when it lives in java.*
        for kind, owner, name, desc in refs:
            if not owner or not owner.startswith("java/"):
                continue
            checked += 1
            entry = owner + ".class"
            if entry not in az.NameToInfo:
                missing.append("%s -> %s.%s%s (class missing in android.jar)" % (n, owner, name, desc))
                continue
            table = "fields" if kind == 9 else "methods"
            if not has_member(owner, (name, desc), table):
                missing.append("%s -> %s.%s%s (%s missing in android.jar)" % (
                    n, owner, name, desc, "field" if kind == 9 else "method"))
    print("checked %d java.* references in %s" % (checked, jar_path))
    if missing:
        print("!! %d incompatible references:" % len(missing))
        for m in missing[:40]:
            print("  ", m)
        return 1
    print("OK: every referenced java.* class/member exists in android.jar")
    return 0


if __name__ == "__main__":
    sys.exit(main())
