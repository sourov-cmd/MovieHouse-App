# account.sourovstore.dev, exactly as deployed

This folder is the source of the Cloudflare Worker `mh-account` (account 2a32b6fb…) **as it
runs live**, build `mh-account-2026-10-05-tvlink2`, deployed 2026-10-05
(previous builds `mh-account-2026-10-02-hardening`, 2026-10-02 05:16 UTC, and
`mh-account-2026-10-02-tvlink`, 2026-10-01 20:59 UTC).

## 2026-10-05 tvlink2 (owner-approved, with phone 1.2.41 / TV 1.2.3)

Downloaded from Cloudflare first and compared with this folder (identical), then patched,
tested, deployed, downloaded again and compared.

- `tvlink.js`: one live code per TV (`start` deletes the device's older rows; measured live
  before: both codes stayed alive), `POST /v1/tvlink/cancel {code,poll}` (the TV leaves the
  page → code dies; an approved-but-uncollected session is revoked), `POST /v1/tvlink/approve
  {code}` with the phone's Bearer session (the signed-in phone app signs the TV in with one
  tap; same `ahIssueSession` door, so device limit / bans / plan apply; under the app version
  gate). The `/link` page offers "Have the MovieHouse app? Open it there" on Android
  (`intent://link?c=…` → `moviehouse://link`, browser fallback back to the page).
- `account-worker.js`: `/.well-known/assetlinks.json` for the release package and signing
  certificate (same as share.sourovstore.dev) so `https://account.sourovstore.dev/link?c=…`
  opens straight in the app from any camera or scanner (Android App Links).
- `auth.js`: exports `ahIssueSession` as `mhIssueSession`. No behaviour change.
- Tests: `tvlink.test.mjs` 74 checks (section 7 is the new behaviour), `hardening.test.mjs`
  build string updated.

## 2026-10-02 hardening (owner-approved)

Downloaded from Cloudflare first, patched, tested, deployed, then downloaded again and
compared byte for byte with this folder.

- `admin.js`: `/v1/admin/login/session` is closed. An app token from an `ADMIN_EMAILS`
  account no longer gives an admin session; the answer is 401 `password_required` and the
  attempt is written to the audit log. The phone app (1.1.1+) never used this route; the
  owner signs in with the panel password or the e-mail code as before.
- `auth.js` + `account-worker.js`: `/v1/internal/session-check` (POST, Bearer token) for
  moviehouse-api. 200 `{ok,userId,deviceId}` for a real session, 401 otherwise. It is routed
  before the version gate, so tokens from older app versions are still judged correctly.
- `config.js`: `api_auth` default `"off"` (the api reads it from D1 `app_config`).
- `downloads.js`: `dlPickSource` forwards the caller's Bearer token to `/v1/play`, so the
  download routes keep working when `api_auth` is `on`.
- Tests: `hardening.test.mjs` (36 checks; 17 of them fail against the previous build, which
  proves the two problems were real).

Do not switch `api_auth` to `on` before the phone app calls `Account.init` in
`MovieHouseApp.onCreate`: in a cold background process `DownloadRefresher` has no token yet.

## Earlier deploy (tvlink)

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
- `main` had code that was never deployed: `/v1/internal/session-check` and
  `config.api_auth`. Both are deployed now (see above), with `api_auth` still `off`.

Copying either side over the other would silently drop real work. So the deployed truth is
kept here, and `gateway/account/` is left untouched until the two are reconciled on purpose.

Bindings (no secret values are in this repo):

- Plain text: `ADMIN_EMAILS`, `API_BASE`, `MAIL_FROM`, `MAIL_FROM_NAME`, `PUBLIC_BASE`,
  `USE_ADMIN`, `USE_AUTH`, `USE_DOWNLOADS`.
- Secrets: `ADMIN_PASSWORD_HASH`, `AUTH_SALT`, `OPS_TOKEN`, `SETUP_TOKEN`.
- KV `APK`, D1 `STORE`.
- compatibility_date 2025-04-01.

Tests: run each with `node --experimental-sqlite <file>.test.mjs` (admin, app, auth, downloads,
downloads.sync, hardening, progress, tvlink: all pass against this code).

`admin.test.mjs` and `auth.test.mjs` now pass against the deployed code too (the admin
hardening from `main` is live).
