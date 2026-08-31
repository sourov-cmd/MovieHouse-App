from androguard.core.dex import DEX
import re, sys

data = open("extracted/classes.dex","rb").read()
print(f"DEX size: {len(data)} bytes", flush=True)
d = DEX(data)
strs = list(d.get_strings())
print(f"Total strings in pool: {len(strs)}", flush=True)

# normalize to text
out = []
for s in strs:
    try:
        out.append(s.decode() if isinstance(s,(bytes,bytearray)) else str(s))
    except:
        pass

with open("dex_strings.txt","w") as f:
    f.write("\n".join(out))
print("written dex_strings.txt", flush=True)

# Interesting patterns
patterns = {
  "hosts": re.compile(r"https?://[\w.\-]+", re.I),
  "api_paths": re.compile(r"^/(?:api|wefeed|v\d|movie|film|play|stream|resource|subject)[\w/\-]*", re.I),
}
hosts = set()
paths = set()
for s in out:
    for m in patterns["hosts"].findall(s):
        hosts.add(re.sub(r"(https?://[^/]+).*", r"\1", m))
    if patterns["api_paths"].match(s):
        paths.add(s)

print("\n===== UNIQUE HOSTS =====")
for h in sorted(hosts):
    print(" ", h)
print(f"\n===== API-LIKE PATHS ({len(paths)}) =====")
for p in sorted(paths)[:80]:
    print(" ", p)
