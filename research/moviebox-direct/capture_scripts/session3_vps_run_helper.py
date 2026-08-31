#!/usr/bin/env python3
"""SSH orchestration helper for MovieBox verification on VPS."""
import sys, paramiko, time

HOST="52.128.238.138"; PORT=12517; USER="root"; PW="rdT0CkVyx6a7"

def run(cmd, timeout=180):
    cli=paramiko.SSHClient()
    cli.set_missing_host_key_policy(paramiko.AutoAddPolicy())
    cli.connect(HOST, port=PORT, username=USER, password=PW, timeout=30, banner_timeout=30)
    stdin,stdout,stderr=cli.exec_command(cmd, timeout=timeout)
    out=stdout.read().decode(errors="replace")
    err=stderr.read().decode(errors="replace")
    cli.close()
    return out, err

if __name__=="__main__":
    cmd=sys.stdin.read() if len(sys.argv)>1 and sys.argv[1]=="-" else " ".join(sys.argv[1:])
    o,e=run(cmd)
    sys.stdout.write(o)
    if e.strip(): sys.stderr.write("\n[STDERR]\n"+e)
