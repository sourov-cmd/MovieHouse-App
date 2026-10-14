"""Deploy a module worker via the CF custom API (multipart).
python deploy_worker.py <cf_n> <account_id> <script> <dir> <main_module> <metadata.json>
metadata.json = Cloudflare upload metadata (bindings, keep_bindings, compatibility_date...); main_module is set here.
Every *.js / *.mjs in <dir> is uploaded as an ES module."""
import asyncio, json, sys, os, base64, importlib, uuid
async def main():
    cf, acct, script, d, main_mod, metaf = sys.argv[1:7]
    meta = json.load(open(metaf)); meta["main_module"] = main_mod
    m = importlib.import_module(f"sdk.tools.custom_api_cloudflare_api_{cf}")
    put = getattr(m, f"custom_api_cloudflare_api_{cf}_put")
    bnd = "----mh" + uuid.uuid4().hex
    parts = [(f'--{bnd}\r\nContent-Disposition: form-data; name="metadata"; filename="metadata.json"\r\nContent-Type: application/json\r\n\r\n').encode() + json.dumps(meta).encode() + b"\r\n"]
    for fn in sorted(os.listdir(d)):
        if not fn.endswith((".js", ".mjs")) or ".test." in fn: continue
        parts.append((f'--{bnd}\r\nContent-Disposition: form-data; name="{fn}"; filename="{fn}"\r\nContent-Type: application/javascript+module\r\n\r\n').encode() + open(os.path.join(d, fn), "rb").read() + b"\r\n")
    body = b"".join(parts) + f"--{bnd}--\r\n".encode()
    r = await put(path=f"/accounts/{acct}/workers/scripts/{script}", headers={"Content-Type": f"multipart/form-data; boundary={bnd}"}, body_base64=base64.b64encode(body).decode(), timeout_ms=120000)
    c = json.loads(r["content"]); b = c.get("body", c)
    res = b.get("result") or {}
    print(json.dumps({"status": c.get("status_code"), "success": b.get("success"), "errors": b.get("errors"), "id": res.get("id"), "etag": res.get("etag"), "modified_on": res.get("modified_on")}, indent=1))
asyncio.run(main())
