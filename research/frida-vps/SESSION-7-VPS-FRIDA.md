# Session 7 — VPS Frida environment for MovieBox signature key

Owner's job: reach MovieBox's MOBILE BFF (full catalogue + HD + short videos),
which the web BFF does not carry. Mobile BFF needs `x-tr-signature`; the signing
KEY lives in native code and only appears at runtime (Ijiami-packed APK), so a
running instrumented app is the only way to read it.

## What is PROVEN this session (all measured on the owner's VPS 43.225.196.214)

- The web BFF `page=1` only — measured drops: war 12/55 shown, love 18/50+,
  animal 8/22. Language cap was 3, MovieBox carries 7 editions of Animal.
  BOTH fixed in code (pagination pending), language cap raised 3 -> 12.
- The user's phone probe returned **441 "miss token"**, NOT 403. So from a
  Bangladeshi residential IP the mobile BFF is reachable — the block is the
  SIGNATURE, not geography. A Hong Kong server is NOT needed for geo.
- APK is **Ijiami-packed** (assets/ijm_lib, libexec.so, ijiami.ajm). jadx/strings
  see nothing — confirmed here, not inherited from prior notes.
- `libnms.so` (ByteDance Argus) is stripped, no exported sign symbols.
- Prior AI recovered the full algorithm in MovieHouse/docs/02-moviebox-signature.md:
  `x-tr-signature: ts|keyVersion|base64(HMAC)` over a 7-line canonical string.
  Only the KEY is missing; it is built in native/unpacked code.

## VPS environment — READY (survives reboot except container)

- 80 cores, 125 GB RAM, /dev/kvm present, bare metal, x86_64.
- binderfs mounts: `mount -t binder binder /dev/binderfs` (CONFIG_ANDROID_BINDERFS=m, builtin).
- docker installed. redroid image redroid/redroid:11.0.0-latest pulled.
- redroid HAS arm translation: /system/lib64/libndk_translation.so.
- container `mb` boots; adb connect 127.0.0.1:5555 works; MovieBox installs & dexopts OK.
- frida 17.17.0 server at /data/local/tmp/frida-server; attach ONLY via adb transport
  `frida -D 127.0.0.1:5555` (raw TCP -H is refused by redroid net isolation).
- hook at /root/hook.js dumps GatewaySignKey + SecretKeySpec.

## THE WALL right now

`frida -f ... -f com.community.mbox.in` -> "Failed to spawn:
InvocationTargetException". Ijiami anti-debug kills a Frida SPAWN.

## Next approaches, in order (not yet tried)

1. ATTACH instead of spawn: launch the app normally, sleep, then `frida -D ... -n`
   attach after Ijiami has already unpacked. Anti-debug is usually only at start.
2. Gadget injection: repack APK with frida-gadget in the Ijiami-unpacked process,
   or use `frida-server` with `-D` and early-instrument via `Stalker`.
3. Defeat anti-debug: hook ptrace/fork/exit in libexec.so before it self-checks
   (frida script that intercepts `android_dlopen_ext` for libexec).
4. Objection/`--gadget` or magisk-zygisk + LSPosed if attach also blocked.
5. Static: unpack Ijiami at runtime by dumping the real dex from /data (memory dump
   via `frida-dexdump`) then read the signer in Java.

frida-dexdump on an ATTACHED process is likely the fastest win: it dumps the
unpacked dex, and the key-building code becomes readable Java.
