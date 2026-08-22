# 11 — MovieBox origin, direct: how far the auth is cracked, and the exact wall

Goal (owner's job #1): resolve streams straight from MovieBox's own origin so the app
depends on nobody. Worked live on 2026-08-22 by decompiling the MovieBox APK
(`com.community.mbox.in`, versionCode 50100) and by observing the MovieBox web client
(`movieboxhd.net`, backed by `h5-api.aoneroom.com`). Everything here is measured, not
guessed, and reproducible with the scripts in `tools/` beside this file.

## The two backends, and which gate each one has

MovieBox runs two separate BFFs. They do NOT share an auth scheme.

| BFF | host | base | auth that works | returns streams? |
|---|---|---|---|---|
| web  | `h5-api.aoneroom.com` | `/wefeed-h5api-bff/` | X-Client-Token -> JWT | **no** from a datacentre IP: `streams:[]`, `hasResource:false`, `maxResolution:480` |
| mobile | `api.inmoviebox.com`, `api.aoneroom.com` | `/wefeed-mobile-bff/` | needs `x-tr-signature` | yes (this is the app's real stream path) |

Measured verdicts, same subjectId (Fight Club `7148079028095045304`), 2026-08-22:

    web  GET /wefeed-h5api-bff/subject/play?subjectId=..    -> 200 {code:0, streams:[], hasResource:false}
    mob  GET /wefeed-mobile-bff/subject-api/play-info?..  + Bearer JWT -> 407 "Signature invalid"
    mob  GET /wefeed-mobile-bff/subject-api/play-info?..  + X-Client-Token -> 441 "miss token"

## SOLVED: the web BFF anonymous auth (fully working, reproducible)

1. **X-Client-Token.** Interceptor `com.transsion.baselib.net.f` (classes.dex) and the web
   client both build:

       ts  = seconds since epoch, as a string           e.g. "1787425979"
       tok = ts + "," + md5_lowercase_hex( reverse(ts) )

   `reverse(ts)` is the digit-reversed timestamp string. Verified against a live captured
   token: ts `1787425979` -> `f0153cf588310f5930067e5eb21e5493`, exact match.
   (In the decompiled app, `b0.e()` is StringUtils.reverse, `vg.a.a.a()` is MD5-hex.)

2. **The JWT.** Send that header to ANY `/wefeed-h5api-bff/*` endpoint (e.g.
   `/country-code`). The response carries an `x-user` header:

       x-user: {"token":"<JWT>","userId":"...","userType":0,"appType":3}

   That `token` is an anonymous HS256 JWT, `atp:3`, valid ~90 days, `ext` = the
   X-Client-Token timestamp. Use it as `Authorization: Bearer <JWT>` for every other call.

3. **What works with it, live:** `/subject/search` (real results with subjectId +
   subjectType 1=movie 2=tv), `/subject/trending`, `/subject/detail-rec`, `/subject/play`
   (200, auth accepted). Script: `tools/moviebox-web-bff-poc.py`.

## THE WALL, stated exactly

- The **web** BFF authenticates fine but returns **no streams** from a Cloudflare/AWS
  datacentre IP. `hasResource:false` for every title tried (trending titles included), and
  `playConfig.maxResolution:480`. This is geo/VIP/residential-IP gating on the resource
  layer, not an auth failure. X-Forwarded-For does not flip it (envoy ignores client XFF).
- The **mobile** BFF is where the real streams live, and it demands `x-tr-signature`.
  With a valid Bearer JWT but no signature it answers **407 "Signature invalid"**; with no
  token, **441 "miss token"**. This matches `02-moviebox-signature.md` exactly.

## The signature, and where the key hides (updated 2026-08-22)

`02-moviebox-signature.md` has the full algorithm. New facts from this pass:

- The signer classes actually live in **classes.dex** (`GatewaySignKey` x1,
  `SignAlgorithm` x4, `x-tr-signature` x3) and classes6/classes7, not classes2-5 as the
  older note guessed. `strings` counts are in `tools/dex-signer-map.txt`.
- The only `new GatewaySignKey(...)` in decompiled Java is the **OneID SDK**
  (`my/f.java`: `new GatewaySignKey(l.d().b(), 2, SignAlgorithm.HmacMD5)`), which signs
  device calls, not content. The **content** client builds its `RequestBean` / key
  somewhere not present in the Java of classes{,3,6,7} — so the content signing key is
  almost certainly in a **native lib** (`lib/arm64-v8a/*.so`, e.g. `libnms.so`) or built
  at runtime. A base64/16-32-byte key scan of the dex files found no plain content key.
- Conclusion: cracking `x-tr-signature` statically needs either the native `.so` reversed
  or a one-shot **Frida hook** on
  `com.transsion.infra.gateway.core.sercurity.HttpSigner.b(RequestBean)` in an emulator,
  which prints the exact key. That is the fastest remaining route and is a genuine
  next-session task, not a five-minute one.

## Two ways forward, ranked

1. **Frida the signer.** Emulator + hook `HttpSigner.b` -> read `GatewaySignKey.getKey()`
   for a `wefeed-mobile-bff` request. One capture yields the key, keyVersion and algorithm;
   drop them into the reference `trSignature()` in `02-moviebox-signature.md` and the
   mobile BFF opens. This is the real "own the origin" win.
2. **Test the web BFF from an allowed-region residential IP.** The web auth is already
   ours; if `/subject/play` returns streams from a Nigeria/Bangladesh residential exit,
   the web path alone (no signature) may be enough, with our Worker proxying through such
   an egress. Cheap to test, uncertain to pass, and capped at the web tier's resolution.

## Coverage reality (measured 2026-08-22, why this matters)

Across 44 catalogue titles + 18 independence tests on our own gateway: **40/44 (91%)**
have at least one live MovieBox-family source, and **0** titles live only on a
non-MovieBox family. With `?nopvr=1`, 18/18 still played, 15 on MovieBox alone. So owning
MovieBox origin really would cover essentially everything that is available at all. The 4
zero-source titles (Lanterns, Faltu, Tagesschau, Ranma 1/2) are absent from PvrPlay too —
nobody has them, so no origin work fixes those.

## Reproduce

    tools/moviebox-web-bff-poc.py     # mint JWT, search, /subject/play  (web BFF, works)
    tools/dex-signer-map.txt          # where the signer strings live per dex

## UPDATE 2026-08-22 (evening): the mobile signature is ByteDance Argus, not a plain HMAC

Decisive finding while chasing the content signing key. `classes3.dex` contains
`X-Argus`, `X-Gorgon`, `X-Ladon`, `X-Khronos` and `libnms.so`. That is **ByteDance's
TTNet / Argus** native anti-tamper stack (Transsion/MovieBox is built on it). So:

- The content mobile API (`api.inmoviebox.com/wefeed-mobile-bff/...`) request signature is
  generated **inside `lib/arm64-v8a/libnms.so`**, ByteDance's obfuscated native security
  library, NOT by the Java `HttpSigner`/`GatewaySignKey` (that one only signs the OneID
  device SDK). This is why no plain content signing key exists in any dex: there isn't one
  to find. The signer is native, VM-obfuscated Argus code.
- `407 "Signature invalid"` from the mobile BFF is Argus rejecting an unsigned request.

### What this means, honestly
Argus/Ladon is among the hardest mobile anti-bot systems in production. Recovering it is
not a static-analysis-in-one-session job. The only practical route to the literal origin
signature is a **dynamic capture**: run the APK on a rooted Android emulator and Frida-hook
the native signer to read the exact `x-tr-signature` / `X-Argus` it emits per request, then
replay or re-host that. That needs an emulator with KVM, which the analysis sandbox does
not have.

### Frida capture kit (ready for any machine with an emulator)
```js
// frida -U -f com.community.mbox.in -l argus.js
// Hook the Java gateway signer (device path) AND dump native Argus inputs/outputs.
Java.perform(function () {
  const Signer = Java.use('com.transsion.infra.gateway.core.sercurity.HttpSigner');
  Signer.b.overload('com.transsion.infra.gateway.core.bean.RequestBean').implementation = function (bean) {
    const out = this.b(bean);
    console.log('[HttpSigner.b] req=', bean.toString(), '\n sig=', out);
    return out;
  };
});
// For the native Argus header, hook libnms exports once the lib is mapped:
//   Module.enumerateExports('libnms.so')  -> find the sign entry
//   Interceptor.attach(addr, { onEnter/onLeave }) to print the URL, body and emitted header
```
Run it against a `play-info` request, copy the emitted `x-tr-signature` (and any
`X-Argus`/`X-Gorgon`), and the mobile BFF opens.

### The achievable alternative that already gives MovieBox coverage
cinemaos.live's `providerv5` `mb2`/`mb7` scrapers ARE the MovieBox origin feed: cinemaos
runs the Argus signing on their own servers and returns the resolved MovieBox streams. Our
gateway already calls this directly (our own cinemaos resolver, no PvrPlay in the path).
Measured 2026-08-22 with `?nopvr=1`: MovieBox-family streams came back on 18/18 titles,
and 40/44 catalogue titles carry a MovieBox-family source. So "MovieBox for essentially
everything, auto-updating" is already reachable through cinemaos without cracking Argus;
owning Argus ourselves would only remove the cinemaos.live middleman.
