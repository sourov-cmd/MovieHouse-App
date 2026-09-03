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

## Update — instrumentation attempts against Ijiami (all measured)

APK: com.community.mbox.in versionName 4.0.02.0903.02, versionCode 50020128,
launcher com.transsion.subroom.activity.SplashActivity.

Tried, in order, all FAILED at the packer:
1. frida SPAWN + native anti-debug bypass (ptrace/abort/exit/kill neutralised
   in bypass.js) -> "Failed to spawn: InvocationTargetException". Ijiami blocks
   at zygote specialize, before the JS runs.
2. frida ATTACH after normal launch -> process dies within ~10s (self-exit on
   emulator/root detection), gone before attach.
3. am set-debug-app -w (JDWP wait) -> process never parks in redroid; nothing to
   attach to.
4. objection patchapk (gadget injection), --skip-resources+--ignore-nativelibs
   AND full-resource decode -> "Unable to find smali to patch!" because the real
   SplashActivity smali is NOT in the plaintext dex; Ijiami ships a stub loader
   and the true classes are encrypted in assets/ijm_lib + libexec*.so, unpacked
   only at runtime. So there is no launcher smali to wrap with System.loadLibrary.

## The correct next attack (for a fresh, careful session — NOT rushed)

The packer must be defeated at the NATIVE unpack boundary, not in Java:
1. Hook the Ijiami stub's own loader: Interceptor on android_dlopen_ext, wait for
   libexecmain.so, then on its JNI_OnLoad let it unpack, and dump the real dex
   from memory with **frida-dexdump** (attach mode, right after unpack, before the
   detection thread fires — race but winnable with a spawn+early-suspend gadget
   baked into the native lib list rather than smali).
2. OR defeat detection first: hook the emulator/root/ptrace checks INSIDE
   libexecmain.so (string refs: /proc/self/status TracerPid, ro.kernel.qemu,
   /dev/socket/qemud, su, magisk) so the app stops self-exiting, THEN attach.
3. OR run in a Google-API x86 AVD via /dev/kvm (we have it) instead of redroid —
   a real AOSP emulator trips fewer Ijiami device heuristics than redroid.
4. Frida-gadget via **native lib injection** (add gadget to lib/x86_64 + a
   companion in the packer's own load list) sidesteps the missing-smali problem.

Environment is LEFT READY on the VPS: docker container `mb` up, redroid booted,
MovieBox installed, frida-server present, jadx/apktool/objection/aapt installed,
APK at /root/mb/mb.apk and /root/work/mb.apk. Resume from step 3 (clean AVD) —
most likely to beat the device heuristics.
