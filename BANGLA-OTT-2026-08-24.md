# 18 - Bangla OTT: Bongo, Hoichoi, Bioscope

**Status: IN PROGRESS. Priority: important and urgent, at the same level as the MovieBox
origin work.** The owner wants Bangladeshi content, in this order: Bongo first, then
Hoichoi, then Bioscope.

**Read this first if you are picking the project up.** A previous assistant started Bongo
and ran out of credits before writing anything down. On 2026-08-24 all five `sourov-cmd`
repositories, every branch, the GitHub code-search API and the account's gists were
searched for `bongo`, `hoichoi` and `bioscope`: **zero results.** That work is gone. This
file exists so it cannot happen twice. Append to it as you go, not at the end.

---

## The finding that makes all three possible

These sites block by IP reputation, and **they block the analysis sandbox but not our
Cloudflare Workers.** Measured 2026-08-24, same URL, same headers, minutes apart:

| site | from the sandbox | from a Cloudflare Worker |
|---|---|---|
| bongobd.com | **403** "You are blocked by our firewall" | **200** |
| hoichoi.tv | **403** Cloudflare challenge | **200** |
| bioscopeplus.com | 200 | **200** |

Bongo's block page is explicit: *"VPN use - Disconnect your VPN"* and *"Disallowed ISP -
Your ISP's IP reputation is poor"*, served by CloudFront. It is not a geo-block on country
alone; it is a datacentre/VPN reputation firewall, and Cloudflare's egress passes it.

**This is the opposite of the vidnest/vidfast/hanerix/MovieBox situation in
`EGRESS-2026-08-24.md`.** Those need a non-Cloudflare egress. These three need
*Cloudflare*. So all three Bangla OTTs can be resolved by the gateway with **no VPS**.

Practical consequence: **you cannot do this recon from the sandbox.** Use `mh-probe`
(`https://mh-probe.sourovstore.workers.dev`), which was upgraded on 2026-08-24 to return
response bodies, run regex greps server-side, send POST bodies and custom methods, and
report response headers. Helper: `/tmp/pb.py` pattern in the session, or POST directly:

```sh
curl -s -X POST https://mh-probe.sourovstore.workers.dev -H 'content-type: application/json' \
 -d '{"urls":[{"url":"https://www.bongobd.com/","body_chars":800,"grep":"/api/v[0-9][A-Za-z0-9_/.-]+","timeout":20000}]}'
```
`timeout` is in **milliseconds**. Passing 25 means 25 ms, which looks exactly like the site
blocking you. That mistake cost time once already.

---

## Bongo (bongobd.com) - what is known

**Front end.** A React SPA, not Next.js. `www.bongobd.com` serves an 8.7 KB shell and a
catch-all: every unknown path, including `/api/v1/epg` and `/config.json`, returns that
same shell. Do not mistake a 200 there for a working endpoint. Chunk list is at
`/asset-manifest.json`, 99 JS chunks under `/static/js/`.

**API paths, read out of chunk `21.4a1ee162.chunk.js`:**

```
/api/v1/packages                        /api/v1/watchList        /api/v1/likes
/api/v1/content/detail/<id>             /api/v1/watchList/       /api/v1/likes/
/api/v1/contents/shorts                 /api/v1/remind-me        /api/v1/remind-me/
/api/v1/epg
/api/v1/artist/<id>                     (chunks 6, 47, 49-52)
/api/v1/consumer/affiliate/all/search   (chunks 6, 47, 49-52)
/api/v1/codes/                          (chunks 22, 35)
/api/v1/subscriptions/free-coupons      (chunks 22, 35)
```

**The base host is not in the bundle.** The client builds it at runtime:
`baseURL: Object(a.o)().api` and `baseURL: Object(i.o)().accounts`, so there are at least
two service bases, `api` and `accounts`. Greps across all 99 chunks for
`api:"https://..."` style literals found nothing, and `index.html` carries no inline
`window.*` config. **Finding where `Object(a.o)()` gets its values is the next concrete
task.** Try: a chunk that defines the config object by property name rather than literal;
a runtime fetch made before the first API call; or a build-time define.

**Candidate hosts probed:**

| host | result |
|---|---|
| `api.bongo-solutions.com` | **exists.** 404 with an empty body on most paths, `/health` returns **500**, `/content/detail/1` returns a Flask-style `<h1>Not Found</h1>`. Different 404 shapes mean different routers, so the prefix is close but not yet right |
| `cdn.bongo-solutions.com` | 403, serves their images. Their own favicon is `cdn.bongo-solutions.com/logo/bongo.jpg` |
| `cdn.bongobd.com` | 403 AccessDenied, S3-style |
| `api.bongobd.com`, `bimini.`, `gateway.`, `apigw.`, `prod.` | Cloudflare error 1016, origin DNS not configured |
| `bongo.live`, `api.bongo.live` | **unrelated.** A tracker/redirect domain with a fingerprint script, not the OTT. Do not chase it |

**Useful background.** Bongo's own engineers name the pieces publicly on LinkedIn: the API
gateway is codenamed **Bimini**, the CMS **Billy**, the subscription service **Breker**.
Bongo is Bangladesh-based, 15,000+ hours of content, 900+ Bangla films, and has Android,
Android TV and Chromecast clients.

**Routes worth trying next**, in order of likely payoff:
1. Find the runtime config. It is the direct answer and everything else follows from it.
2. Decompile the Bongo Android APK. The mobile client hard-codes its base URL, and it will
   be the same gateway. This is how the MovieBox work progressed.
3. Brute the prefix on `api.bongo-solutions.com`: the two different 404 bodies say two
   different frameworks are mounted, so try `/bimini/`, `/consumer/`, `/web/`, `/v2/`,
   and versioned combinations, and watch for a body shape change rather than the status.

---

## The APK route: package names, and why the owner is sending it

Package names, confirmed from the Play Store listings:

| client | package |
|---|---|
| phone | **`com.bongo.bongobd`** (Bongo Solutions / BONGO HOLDINGS PTE. LTD., 10M+ installs) |
| Android TV | `com.bongo.bongobdandroidtv` |

Mirror download was attempted on 2026-08-24 and is **not** a reliable route from here:

| mirror | from the sandbox |
|---|---|
| apkcombo.com / .app | 200, and it lists the current version **6.10.0**, but the download link is minted by JS and never appeared, even driving it in headless Chromium |
| apkmirror.com | listing 200, but `/uploads/?appcategory=...` 403, and its newest build is **5.4.27 from May 2024**, over a year stale |
| apkpure, apkpure.net, m.apkpure, apkfab, apk.support | **403** |

So the owner extracts the current Play Store build with MT Manager and uploads it. That is
strictly better than any mirror: it is the live version, and it is genuine rather than
repackaged.

**What is needed:** `base.apk`. If the install is a split bundle there will be several
files, and the one that matters is the one containing `classes*.dex`; the `split_config.*`
files are only resources and ABI libraries and are not needed.

**Tooling available here:** `unzip`, `strings`, `xxd` and Python. No `java`, so no jadx or
apktool, but the MovieBox work in `11-moviebox-origin-direct-progress.md` was carried on
`strings` over `classes*.dex` and that is exactly what is needed to recover a hard-coded
base URL. Grep the dex for `https://`, for `bongo-solutions`, and for the `/api/v1/` paths
already known, and the host that appears beside them is the answer.

---

## Hoichoi (hoichoi.tv) - not started

Answers **200 from a Cloudflare Worker** while the sandbox gets a Cloudflare challenge, so
the same rule applies: probe through `mh-probe`. Nothing else attempted yet.

## Bioscope - not started

`bioscopelive.com` redirects to **`www.bioscopeplus.com`**, which answers 200 from both the
sandbox and a Worker, 492 KB of HTML. It is the least defended of the three. Nothing else
attempted yet.

---

## Rules for whoever continues

- Nothing is ever removed. These are added beside cinemaos and PvrPlay, exactly as
  everything else has been.
- Write findings into this file **as you discover them**, not at the end of the session,
  and mirror the important ones into org knowledge. That is a standing instruction from
  the owner and it exists because it was already broken once.
- Take a snapshot before changing the resolver, per `MovieHouse2/snapshots/`.
- Measure from a Cloudflare Worker, never from the sandbox, for these three.
