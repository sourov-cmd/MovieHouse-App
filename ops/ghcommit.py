"""Commit local files to a GitHub branch in ONE commit via the git data API.
python ghcommit.py <owner/repo> <branch> <base_branch_if_new> <message_file> local1=remote1 [local2=remote2 ...]
Creates <branch> from <base_branch> when it does not exist. Never pushes to main unless asked."""
import asyncio, json, sys, base64
from sdk.tools import custom_api_github_classic as c
async def call(fn, p, body=None, q=None):
    f = getattr(c, f"custom_api_github_classic_{fn}")
    kw = {"path": p, "timeout_ms": 120000}
    if body is not None: kw["json_body"] = body
    if q: kw["query_params"] = q
    r = json.loads((await f(**kw))["content"]); return r.get("status_code"), r["body"]
async def main():
    repo, br, base, msgf = sys.argv[1:5]; R = f"/repos/{repo}"
    st, b = await call("get", f"{R}/git/ref/heads/{br}")
    if st != 200:
        st, bb = await call("get", f"{R}/git/ref/heads/{base}"); parent = bb["object"]["sha"]; new = True
    else: parent = b["object"]["sha"]; new = False
    st, pc = await call("get", f"{R}/git/commits/{parent}")
    tree = []
    for pair in sys.argv[5:]:
        loc, rem = pair.split("=", 1)
        st, bl = await call("post", f"{R}/git/blobs", {"content": base64.b64encode(open(loc, "rb").read()).decode(), "encoding": "base64"})
        tree.append({"path": rem, "mode": "100644", "type": "blob", "sha": bl["sha"]})
    st, t = await call("post", f"{R}/git/trees", {"base_tree": pc["tree"]["sha"], "tree": tree})
    st, cm = await call("post", f"{R}/git/commits", {"message": open(msgf).read(), "tree": t["sha"], "parents": [parent]})
    if new: st, r = await call("post", f"{R}/git/refs", {"ref": f"refs/heads/{br}", "sha": cm["sha"]})
    else: st, r = await call("patch", f"{R}/git/refs/heads/{br}", {"sha": cm["sha"]})
    print(st, br, cm["sha"], len(tree), "files")
asyncio.run(main())
