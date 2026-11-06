# mh-account — fix candidate 2026-11-06 (NOT yet deployed)

Source of truth for this copy: `gateway/account-live-2026-10-31/` — the exact
mh-account code deployed 2026-10-31 (production was ahead of `gateway/account/`).
This folder is that code plus the Admin Panel fix set below. Deploy it the same
way the 2026-10-31 code was deployed (deploy-modular.sh, main module
account-worker.js), then snapshot what actually shipped into a new
`account-live-<date>` folder and point this note at it.

## Why

The owner (2026-11-05): the Admin Panel shows "no realtime and correct
information anywhere". The panel's defences were written for the FREE D1 plan
(the 2026-10-25 last_seen throttle exists because identical row-writes pushed
the free 100k-writes/day budget into sign-in 503s; the stats caches exist
because one GROUP BY ate 2.9M of 5M free reads/day). The account has since
been verified on the paid plan (D1 usage sustained above the free caps,
2026-11-06), so the defences can relax to near-realtime while keeping their
budget shape:

- `auth.js` — sessions.last_seen refreshes when >60 s stale (was 15 min):
  at most one write a minute per session, and "last seen" stops lying.
- `admin.js` — stats isolate cache 60 s -> 15 s; stats edge cache 60 s -> 20 s;
  most-watched edge cache 900 s -> 300 s (the expensive GROUP BY stays cached,
  just fresher).
- `admin.js` — NEW `livePhones` / `liveTvs` in the stats body: distinct live
  users per platform over the whole live set. The app counted phones/TVs over
  the 60 rows the list is sliced to while the headline counted every live
  user, so the tiles could never agree (107 people vs 50 phones + 10 TVs).
  The app (AdminScreen/AdminApi, same fix branch) now reads these fields.
- `abuse.js` — abuse view cache 60 s -> 20 s.
- `activity.js` — default beat 600 s -> 120 s (server minimum is 60 s;
  `app_config.activity_beat_sec` still rules when set — set it to 120 in the
  panel's Controls at deploy time so running clients pick it up), and the
  "live" window 15 min -> 5 min, so Live means live.

Unchanged on purpose: the lab/emulator exclusion in usage sums (AD_LAB), the
beat's write shape (one UPSERT per beat), and every auth flow.
