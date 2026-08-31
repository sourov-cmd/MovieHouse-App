import hashlib, time
def xtok(ts=None):
    ts=ts or int(time.time())
    r=str(ts)[::-1]
    return f"{ts},{hashlib.md5(r.encode()).hexdigest()}"
t1=xtok(); time.sleep(2); t2=xtok()
print("TOKEN_1:", t1)
print("TOKEN_2:", t2)
print("SAME_ALGO_DIFF_TIME:", t1!=t2)
# fixed timestamp reproducibility (deterministic)
print("DETERMINISTIC:", xtok(1700000000)==xtok(1700000000))
print("SAMPLE_FIXED:", xtok(1700000000))
