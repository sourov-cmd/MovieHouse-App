#!/usr/bin/env python3
"""
Back up everything MovieHouse cannot be rebuilt from source.
=============================================================================
Why this exists: the v4 source was never pushed, and the only copy of that code
was the APK on the download URL. That must never happen again. Source lives in
git; this script captures the rest — the live database, the live configuration,
and the shape of every worker — into one folder you can commit or archive.

What it writes into `backups/<UTC timestamp>/`:

  app_config.json      every row of app_config (what all phones read on startup)
  schema.sql           CREATE statements for every table and index in D1
  counts.json          row count per table, so a restore can be checked
  data/<table>.json    full contents of the small, irreplaceable tables
                       (users, devices, sessions, plans, entitlements, admins…)
  workers.json         every worker in the account: bindings, routes, settings
  kv.json              KV namespaces, and the keys in moviehouse-apk
  MANIFEST.md          what was taken, when, and how to restore it

The huge cache-shaped tables (`kv`, `searches`) are counted but not dumped: they
rebuild themselves and would only make the backup unusable in git.

Usage:
    export CF_API_TOKEN=...
    python3 ops/backup.py                # into backups/<timestamp>/
    python3 ops/backup.py --out /tmp/mh  # somewhere else
"""

from __future__ import annotations

import argparse
import datetime as dt
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import cfapi  # noqa: E402

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# Tables worth keeping byte for byte. Anything not here is counted only.
SMALL_TABLES_SKIP = {"kv", "searches"}


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default=None)
    a = ap.parse_args()

    stamp = dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H%M%SZ")
    out = a.out or os.path.join(REPO, "backups", stamp)
    os.makedirs(os.path.join(out, "data"), exist_ok=True)
    print("writing to " + out)

    # ---- configuration every phone reads
    cfg = cfapi.d1("SELECT k, v, updated_at FROM app_config ORDER BY k")
    write(out, "app_config.json", cfg)

    # ---- schema
    objs = cfapi.d1(
        "SELECT type, name, sql FROM sqlite_master "
        "WHERE sql IS NOT NULL AND name NOT LIKE 'sqlite_%' ORDER BY type DESC, name"
    )
    schema = "\n\n".join((o["sql"] or "").strip().rstrip(";") + ";" for o in objs)
    open(os.path.join(out, "schema.sql"), "w").write(schema + "\n")

    tables = [o["name"] for o in objs if o["type"] == "table"]
    counts = {}
    for t in tables:
        counts[t] = cfapi.d1(f'SELECT COUNT(*) AS n FROM "{t}"')[0]["n"]
    write(out, "counts.json", counts)
    print("tables: " + ", ".join(f"{t}={counts[t]}" for t in tables))

    # ---- the rows that cannot be rebuilt
    for t in tables:
        if t in SMALL_TABLES_SKIP:
            continue
        rows = []
        page = 0
        while True:
            chunk = cfapi.d1(f'SELECT * FROM "{t}" LIMIT 1000 OFFSET {page * 1000}')
            rows.extend(chunk)
            if len(chunk) < 1000:
                break
            page += 1
        write(out, os.path.join("data", t + ".json"), rows)

    # ---- infrastructure shape
    acct = cfapi.ACCOUNT_ID
    workers = []
    for s in cfapi.get(f"/accounts/{acct}/workers/scripts") or []:
        name = s["id"]
        item = {"name": name, "modified_on": s.get("modified_on")}
        for label, path in (
            ("settings", f"/accounts/{acct}/workers/scripts/{name}/settings"),
            ("schedules", f"/accounts/{acct}/workers/scripts/{name}/schedules"),
        ):
            try:
                item[label] = cfapi.get(path)
            except Exception as e:  # a worker with no cron has no schedules
                item[label] = {"error": str(e)[:200]}
        try:
            item["domains"] = [
                d for d in (cfapi.get(f"/accounts/{acct}/workers/domains") or [])
                if d.get("service") == name
            ]
        except Exception as e:
            item["domains"] = {"error": str(e)[:200]}
        workers.append(item)
    write(out, "workers.json", workers)

    kv = {"namespaces": cfapi.get(f"/accounts/{acct}/storage/kv/namespaces")}
    try:
        kv["moviehouse_apk_keys"] = cfapi.get(
            f"/accounts/{acct}/storage/kv/namespaces/{cfapi.KV_APK}/keys"
        )
    except Exception as e:
        kv["moviehouse_apk_keys"] = {"error": str(e)[:200]}
    write(out, "kv.json", kv)

    open(os.path.join(out, "MANIFEST.md"), "w").write(MANIFEST.format(
        stamp=stamp,
        tables=len(tables),
        rows=sum(counts.values()),
        skipped=", ".join(sorted(SMALL_TABLES_SKIP)),
        workers=len(workers),
    ))
    print("done")
    return 0


def write(out: str, name: str, obj) -> None:
    with open(os.path.join(out, name), "w") as f:
        json.dump(obj, f, indent=1, ensure_ascii=False)


MANIFEST = """# MovieHouse backup — {stamp}

Taken by `ops/backup.py` against the live Cloudflare account.

- D1 `moviehouse-store`: {tables} tables, {rows} rows counted.
  Full row dumps in `data/`, except {skipped} (caches — counted, not dumped).
- `schema.sql` recreates every table and index.
- `app_config.json` is the configuration all phones read on startup.
- `workers.json` has each worker's bindings, routes, cron and custom domains.
- `kv.json` lists the KV namespaces and the keys in `moviehouse-apk`
  (the APK itself is not copied here — it is a GitHub Release asset of this repo).

## Restoring

1. D1 schema: `wrangler d1 execute moviehouse-store --file schema.sql`
   (or POST each statement to the D1 query endpoint — see `ops/cfapi.py`).
2. Rows: feed `data/*.json` back as INSERTs. `app_config` first: nothing about
   the app behaves correctly until `min_app_version`, `latest_version`,
   `apk_key`, `apk_sha256` and `apk_size` are right.
3. Workers: recreate the bindings in `workers.json` before uploading code, and
   always upload with `keep_bindings` so secrets survive (see docs/RUNBOOK.md).
4. The APK: download the matching GitHub Release asset and run
   `ops/publish_release.py` on it.

Secrets are never in this backup. `AUTH_SALT`, `OPS_TOKEN`, `IMPORT_TOKEN`,
`SETUP_TOKEN` and the Brevo key exist only in Cloudflare. Losing `AUTH_SALT`
invalidates every session token (everyone signs in again); nothing else breaks.
"""


if __name__ == "__main__":
    raise SystemExit(main())
