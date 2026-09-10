"""Read signer certificates from an APK's v2/v3 signing block (no apksigner needed)."""
import hashlib, struct, sys

MAGIC = b"APK Sig Block 42"


def _sig_block(data: bytes) -> bytes:
    i = data.rfind(MAGIC)
    if i < 0:
        raise SystemExit("no APK signing block")
    size_before = struct.unpack_from("<Q", data, i - 8)[0]   # size field at end of block
    start = i + 16 - 8 - size_before                          # points at leading size field
    total = struct.unpack_from("<Q", data, start)[0]
    return data[start + 8:start + 8 + total - 24 + 16]        # pairs region


def _pairs(region: bytes):
    off = 0
    while off + 12 <= len(region):
        ln = struct.unpack_from("<Q", region, off)[0]
        if ln < 4 or off + 8 + ln > len(region):
            break
        pid = struct.unpack_from("<I", region, off + 8)[0]
        yield pid, region[off + 12:off + 8 + ln]
        off += 8 + ln


def _lv(buf, off):
    n = struct.unpack_from("<I", buf, off)[0]
    return buf[off + 4:off + 4 + n], off + 4 + n


def certs(path: str) -> list[str]:
    data = open(path, "rb").read()
    region = _sig_block(data)
    out = []
    for pid, val in _pairs(region):
        if pid not in (0x7109871A, 0xF05368C0):   # v2, v3
            continue
        signers, _ = _lv(val, 0)
        off = 0
        while off < len(signers):
            signer, off = _lv(signers, off)
            signed_data, _ = _lv(signer, 0)
            # signed_data: digests(lv) certificates(lv) attributes(lv)
            _, p = _lv(signed_data, 0)
            certs_blob, _ = _lv(signed_data, p)
            q = 0
            while q < len(certs_blob):
                der, q = _lv(certs_blob, q)
                if der:
                    out.append(hashlib.sha256(der).hexdigest())
    return sorted(set(out))


if __name__ == "__main__":
    for p in sys.argv[1:]:
        print(p, certs(p))
