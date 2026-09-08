# Server snapshot — 2026-09-08 (UTC)

Taken with the Cloudflare API, not by hand. What it is for: if the D1 database, a KV
namespace or a Worker's bindings are lost or changed by accident, this folder says what
they were. It is **not** a user-data backup and must never become one — `users`,
`devices`, `sessions`, `auth_codes`, `searches`, `kv` and the other personal tables are
deliberately left out; only their row counts are kept.

| file | what |
| --- | --- |
| `app_config.json` | every value the app reads on startup (version, APK hash, notes) |
| `schema.sql` | full D1 schema: tables, indexes, triggers |
| `row_counts.json` | how many rows each table had, to spot an empty restore |
| `config_tables.json` | the small configuration tables in full (plans, sources, etc.) |
| `workers.json` | every Worker's bindings and compatibility date — secret VALUES are not readable, only their names |
| `cloudflare_resources.json` | KV namespace and D1 database ids |

Re-take it with `skills/moviehouse` → `scripts/backup_config.py`, or the owner's own
`ops/backup.py` (which also dumps user tables locally, and must stay out of git).
