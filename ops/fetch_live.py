"""Download the code actually deployed on Cloudflare for a worker: python fetch_live.py <cf_n> <account_id> <script> [...]"""
import asyncio, json, sys, base64, importlib, os, email
from email import policy
async def fetch(cf, acct, name):
    m=importlib.import_module(f"sdk.tools.custom_api_cloudflare_api_{cf}")
    get=getattr(m,f"custom_api_cloudflare_api_{cf}_get")
    r=await get(path=f"/accounts/{acct}/workers/scripts/{name}/content/v2", timeout_ms=60000)
    d=json.loads(r["content"]); raw=base64.b64decode(d["body_base64"])
    ct=d["headers"]["content-type"]
    msg=email.message_from_bytes(b"Content-Type: "+ct.encode()+b"\r\n\r\n"+raw, policy=policy.HTTP)
    out=f"/work/data/moviehouse/live/{name}"; os.makedirs(out,exist_ok=True)
    for part in msg.iter_parts():
        fn=part.get_filename() or part.get_param("name",header="content-disposition")
        p=os.path.join(out,fn); os.makedirs(os.path.dirname(p),exist_ok=True)
        open(p,"wb").write(part.get_payload(decode=True))
        print(name, fn, len(part.get_payload(decode=True)), d.get("body_base64_truncated"))
async def main():
    cf,acct=sys.argv[1],sys.argv[2]
    for n in sys.argv[3:]: await fetch(cf,acct,n)
asyncio.run(main())
