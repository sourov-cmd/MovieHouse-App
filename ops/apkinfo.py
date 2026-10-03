#!/usr/bin/env python3
"""
versionCode / versionName / package straight out of an APK — pure Python, no Android SDK.
=============================================================================
`aapt2 dump badging` needs the build-tools; this reads the same facts from the binary
AndroidManifest.xml inside the APK (the "AXML" format), so a release can be checked on
any machine (a laptop, a CI runner, an AI's sandbox).

    python3 ops/apkinfo.py MovieHouse-TV-1.2.1-4.apk
    → {"package": "dev.sourovstore.moviehouse.tv", "versionCode": 4, "versionName": "1.2.1"}

Only the <manifest> element is looked at. Attributes are matched by their Android
resource id (android:versionCode = 0x0101021b, android:versionName = 0x0101021c), with
the attribute's name as a fallback, so a shrunk/obfuscated string pool cannot fool it.
"""

from __future__ import annotations

import json
import struct
import sys
import zipfile

RES_STRING_POOL = 0x0001
RES_XML = 0x0003
RES_XML_RESOURCE_MAP = 0x0180
RES_XML_START_ELEMENT = 0x0102
ATTR_VERSION_CODE = 0x0101021B
ATTR_VERSION_NAME = 0x0101021C
TYPE_STRING = 0x03
TYPE_INT_DEC = 0x10
TYPE_INT_HEX = 0x11


class AxmlError(ValueError):
    pass


def _strings(buf: bytes, off: int) -> list[str]:
    """Decode a ResStringPool chunk starting at `off`."""
    _, hdr_size, chunk_size, count, _style_count, flags, strings_start, _styles_start = struct.unpack_from(
        "<HHIIIIII", buf, off)
    utf8 = bool(flags & (1 << 8))
    offsets = struct.unpack_from("<%dI" % count, buf, off + hdr_size)
    base = off + strings_start
    out = []
    for o in offsets:
        p = base + o
        if utf8:
            # UTF-8 pool: u16 char count (1-2 bytes), then u8 byte length (1-2 bytes), then bytes.
            n = buf[p]
            p += 2 if n & 0x80 else 1
            n = buf[p]
            if n & 0x80:
                n = ((n & 0x7F) << 8) | buf[p + 1]
                p += 2
            else:
                p += 1
            out.append(buf[p:p + n].decode("utf-8", "replace"))
        else:
            n = struct.unpack_from("<H", buf, p)[0]
            p += 2
            if n & 0x8000:
                n = ((n & 0x7FFF) << 16) | struct.unpack_from("<H", buf, p)[0]
                p += 2
            out.append(buf[p:p + 2 * n].decode("utf-16-le", "replace"))
    return out


def parse_manifest(axml: bytes) -> dict:
    if len(axml) < 8 or struct.unpack_from("<H", axml, 0)[0] != RES_XML:
        raise AxmlError("not a binary AndroidManifest.xml")
    strings: list[str] = []
    resmap: list[int] = []
    off = 8
    while off + 8 <= len(axml):
        ctype, hdr_size, size = struct.unpack_from("<HHI", axml, off)
        if size < 8:
            raise AxmlError("corrupt chunk")
        if ctype == RES_STRING_POOL:
            strings = _strings(axml, off)
        elif ctype == RES_XML_RESOURCE_MAP:
            resmap = list(struct.unpack_from("<%dI" % ((size - hdr_size) // 4), axml, off + hdr_size))
        elif ctype == RES_XML_START_ELEMENT:
            _ns, name_idx, attr_start, attr_size, attr_count = struct.unpack_from("<iiHHH", axml, off + hdr_size)
            name = strings[name_idx] if 0 <= name_idx < len(strings) else ""
            if name == "manifest":
                info = {"package": None, "versionCode": None, "versionName": None}
                p = off + hdr_size + attr_start
                for _ in range(attr_count):
                    a_ns, a_name, a_raw, _tsize, _res0, a_type, a_data = struct.unpack_from("<iiiHBBI", axml, p)
                    p += attr_size
                    res_id = resmap[a_name] if 0 <= a_name < len(resmap) else 0
                    aname = strings[a_name] if 0 <= a_name < len(strings) else ""
                    if res_id == ATTR_VERSION_CODE or (not res_id and aname == "versionCode"):
                        if a_type in (TYPE_INT_DEC, TYPE_INT_HEX):
                            info["versionCode"] = a_data
                    elif res_id == ATTR_VERSION_NAME or (not res_id and aname == "versionName"):
                        if a_type == TYPE_STRING and 0 <= a_data < len(strings):
                            info["versionName"] = strings[a_data]
                        elif 0 <= a_raw < len(strings):
                            info["versionName"] = strings[a_raw]
                    elif aname == "package" and a_ns == -1:
                        if 0 <= a_raw < len(strings):
                            info["package"] = strings[a_raw]
                        elif a_type == TYPE_STRING and 0 <= a_data < len(strings):
                            info["package"] = strings[a_data]
                return info
        off += size
    raise AxmlError("no <manifest> element found")


def apk_info(path: str) -> dict:
    with zipfile.ZipFile(path) as z:
        return parse_manifest(z.read("AndroidManifest.xml"))


def main() -> int:
    if len(sys.argv) != 2:
        print(__doc__)
        return 2
    print(json.dumps(apk_info(sys.argv[1])))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
