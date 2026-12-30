"""Reads static fields of one class (strings, booleans) from an Android heap dump."""
import struct
SZ = {2: 4, 4: 1, 5: 2, 6: 4, 7: 8, 8: 1, 9: 2, 10: 4, 11: 8}


def statics(path, cls):
    b = open(path, "rb").read(); p = b.index(b"\0") + 1; ids = struct.unpack(">I", b[p:p + 4])[0]; p += 12
    u = lambda o, n: int.from_bytes(b[o:o + n], "big"); names, cname, out, inst, prim, fields = {}, {}, {}, {}, {}, {}
    segs = []
    while p < len(b):
        t, n = b[p], u(p + 5, 4); q = p + 9
        if t == 1: names[u(q, ids)] = b[q + ids:q + n].decode("utf8", "replace")
        elif t == 2: cname[u(q + 4, ids)] = u(q + 8 + ids, ids)
        elif t in (0x0C, 0x1C): segs.append((q, q + n))
        p = q + n
    want = {c for c, n in cname.items() if names.get(n, "").replace("/", ".") == cls}; strc = {c for c, n in cname.items() if names.get(n, "").replace("/", ".") == "java.lang.String"}
    simple = {0xFF: ids, 1: 2 * ids, 2: ids + 8, 3: ids + 8, 4: ids + 4, 5: ids, 6: ids + 4, 7: ids, 8: ids + 8, 0x89: ids, 0x8A: ids, 0x8B: ids, 0x8C: ids, 0x8D: ids, 0x8E: ids + 8, 0xFE: 4 + ids, 0x90: ids}
    for q, e in segs:
        while q < e:
            t = b[q]; q += 1
            if t in simple: q += simple[t]
            elif t == 0x20:
                c = u(q, ids); q += 7 * ids + 8; n = u(q, 2); q += 2
                for _ in range(n): q += 3 + SZ[b[q + 2]]
                n = u(q, 2); q += 2
                for _ in range(n):
                    f, ty = u(q, ids), b[q + ids]; v = b[q + ids + 1:q + ids + 1 + SZ[ty]]; q += ids + 1 + SZ[ty]
                    if c in want: out[names.get(f)] = (ty, v)
                n = u(q, 2); q += 2; fields[c] = [(names.get(u(q + i * (ids + 1), ids)), b[q + i * (ids + 1) + ids]) for i in range(n)]; q += n * (ids + 1)
            elif t == 0x21:
                o, c, n = u(q, ids), u(q + ids + 4, ids), u(q + 2 * ids + 4, 4); q += 2 * ids + 8
                if c in strc: inst[o] = (c, q)
                q += n
            elif t == 0x22: q += 2 * ids + 8 + ids * u(q + ids + 4, 4)
            elif t in (0x23, 0xC3):
                o, n, ty = u(q, ids), u(q + ids + 4, 4), b[q + ids + 8]; q += ids + 9
                if t == 0x23: prim[o] = (q, n * SZ[ty], ty); q += n * SZ[ty]
            else: raise ValueError(f"tag {t:#x} at {q}")
    r = {}
    for k, (ty, v) in out.items():
        i = int.from_bytes(v, "big"); r[k] = i
        if ty == 2 and i in inst:
            c, q = inst[i]
            for f, ft in fields[c]:
                if f == "value": a = prim.get(u(q, ids)); r[k] = b[a[0]:a[0] + a[1]].decode("utf-16-be" if a[2] == 5 else "latin1") if a else "?"
                q += SZ[ft]
    return r
