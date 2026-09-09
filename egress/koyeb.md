# Koyeb (free web service, no card) — 3 minutes

1. koyeb.com -> Create Web Service -> GitHub -> pick this repo, path `egress/`
2. Builder: Dockerfile. Port 8080. Instance: Free (nano).
3. Environment variable: `EGRESS_KEY` = the same secret the Worker has.
4. Deploy. The public URL is `https://<name>-<org>.koyeb.app`.
5. Check: `curl https://<name>.koyeb.app/health` -> `{"ok":true,"keyed":true,...}`

Then on the gateway (Cloudflare):
    EGRESS_URLS = https://<name>.koyeb.app        (comma separated for two boxes)
    EGRESS_KEY  = the same value
