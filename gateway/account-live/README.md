# account.sourovstore.dev, exactly as deployed

This folder is the source of the Cloudflare Worker `mh-account` (account 2a32b6fb…) **as it
runs live**, build `mh-account-2026-10-02-tvlink`, deployed 2026-10-01 20:59 UTC.

It was downloaded from Cloudflare before the deploy, compared with the repo, and only then
changed. The deploy added:

- `tvlink.js`: sign in on the TV with the phone (`/link`, `/v1/tvlink/*`). Includes
  sign-up and forgot-password on the phone. Tests are in `tvlink.test.mjs`.
- `app.js`: `/v1/app/latest?app=tv` answers with the TV's own release (KV `tv/latest.json`).
  The TV is no longer judged by the phone's version gate. Before this fix, the next phone
  release would have locked every TV out.
- `account-worker.js`: wires the two above.

## Why a separate folder

`gateway/account/` on `main` and the live worker have drifted apart **in both directions**
(measured 2026-10-02):

- Live has changes that `main` lacks:
  - Watch History on by default.
  - The TV download route.
  - Changes in `admin.js` (about 20 lines).
  - The daily download guard at 200.
- `main` has code that was **never deployed**: `/v1/internal/session-check` (auth.js
  `mhSessionCheck`) and `config.api_auth`.

Copying either side over the other would silently drop real work. So the deployed truth is
kept here, and `gateway/account/` is left untouched until the two are reconciled on purpose.

Bindings (no secret values are in this repo):

- Plain text: `ADMIN_EMAILS`, `API_BASE`, `MAIL_FROM`, `MAIL_FROM_NAME`, `PUBLIC_BASE`,
  `USE_ADMIN`, `USE_AUTH`, `USE_DOWNLOADS`.
- Secrets: `ADMIN_PASSWORD_HASH`, `AUTH_SALT`, `OPS_TOKEN`, `SETUP_TOKEN`.
- KV `APK`, D1 `STORE`.
- compatibility_date 2025-04-01.

Tests: `node --test *.test.mjs` (app, downloads, downloads.sync, progress, tvlink: all pass
against this code).

`admin.test.mjs` and `auth.test.mjs` are left in `gateway/account/` only. They test main's
undeployed code: `auth.test` imports `mhSessionCheck`, which live does not have. Run
against live, `admin.test` fails the same 3 checks before and after this deploy. Main has a
hardening that live lacks: an app session alone must not unlock the admin panel. That one
should be shipped on purpose, with the owner's approval.
