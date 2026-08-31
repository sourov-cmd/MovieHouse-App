import json, base64, time
raw=open("/tmp/jwt.txt").read().strip()
obj=json.loads(raw)
tok=obj["token"]
parts=tok.split(".")
def b64d(s):
    s+="="*(-len(s)%4)
    return base64.urlsafe_b64decode(s)
payload=json.loads(b64d(parts[1]))
now=int(time.time())
print("PAYLOAD:", json.dumps(payload))
if "exp" in payload:
    exp=payload["exp"]; iat=payload.get("iat",0)
    print("NOW:",now,"IAT:",iat,"EXP:",exp)
    print("VALID_FOR_SEC:", exp-now, "= days:", round((exp-now)/86400,2))
    if iat: print("TOTAL_LIFETIME_days:", round((exp-iat)/86400,2))
else:
    print("NO_EXP_CLAIM (may never expire)")
