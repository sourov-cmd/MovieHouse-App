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

## Update 2 — clean AOSP AVD tried; the real blocker is ABI, not just anti-tamper

Stood up a full Google-APIs AVD on the VPS via /dev/kvm (SDK cmdline-tools 12,
emulator, system-images;android-30;google_apis;x86_64, platform-tools). Booted
headless with -writable-system -no-snapshot, adb root OK, MovieBox installed OK.

BUT the app never launches on it: `am start-activity -W` -> Status: timeout,
nothing in logcat beyond the Monkey line. Cause found:
- APK ships ONLY arm64-v8a + armeabi-v7a native libs (no x86_64).
- The stock google_apis x86_64 image has NO arm translation (that is a
  google_apis_playstore / specific ndk-translation feature), so libnms.so etc.
  never load and SplashActivity hangs.
- redroid DID have libndk_translation.so, so there at least the app STARTED
  (then self-exited on detection). So redroid is actually closer than a stock AVD.

## Corrected plan (the winning combination, for next session)

Best path = redroid (has arm translation, app runs) + defeat detection at the
NATIVE layer, since Java inject is impossible (packed) and a stock AVD can't even
run the arm libs:

1. On redroid, spawn via a **frida-gadget added to the native lib list** (not
   smali): drop gadget.so into the app's lib dir + a `libgadget.config.so` and
   load it through the packer's own libexec load, OR use `LD_PRELOAD` via a
   wrapper on the app process. Gadget loads before Ijiami's detection thread.
2. Inside the gadget, hook (in libexecmain.so / libc): open/read of
   /proc/self/status (TracerPid), /proc/net/tcp (frida port 27042), access("su"),
   properties ro.kernel.qemu / ro.hardware=goldfish|ranchu, and getppid — return
   clean values so the anti-emulator/anti-debug self-exit never triggers.
3. Once it stays alive, run frida-dexdump to pull the unpacked dex, then read the
   content-API signer + GatewaySignKey to get the HMAC key.
4. Alternative if translation is the pain: pull an **arm64 redroid** image
   (redroid/redroid:11.0.0_arm64) — but that needs an arm64 host; our VPS is
   x86_64, so stay on x86_64 redroid + translation.

## Assets on the VPS (all present, resume-ready)
/root/mb/mb.apk + /root/work/mb.apk (v4.0.02.0903.02)
/root/hook.js (key dumper), /root/bypass.js (native anti-debug)
/root/obj-venv (objection), /root/jadx, /root/android-sdk (emulator+AVD 'mb')
docker container `mb` (redroid) still up; frida-server in /data/local/tmp

## Update 3 — got the app RUNNING and attach mechanics SOLVED; hit frida-detection

Real progress this pass (all on redroid, x86_64 process under ndk-translation):
- APK verified CORRECT & CURRENT: com.community.mbox.in, label MovieBox,
  versionName 4.0.02.0903.02, md5 94829808942a55e233bc612273f4dc8d — identical
  across the user's copy, the VPS copy, and a fresh CDN pull. Not the wrong app.
- The app STARTS and stays alive ~6-10s when launched via
  `am start -n .../com.transsion.subroom.activity.SplashActivity` (monkey launch
  died instantly; am start is the right launcher).
- Attach permissions SOLVED: ptrace_scope=0, frida-server re-run as ROOT (uid 0).
  Confirmed app runs as a single process (no multiprocess split).

## The remaining wall, now precisely identified

The app self-exits in ~2-4s and frida cannot attach inside that window:
`Failed to attach: unable to find process with pid <P>` every time. The kill is
FAST and consistent only when frida-server is running. Strong hypothesis: the
Argus/Ijiami self-check scans for frida — the default frida-server port 27042
and/or the "frida-server" process name — and triggers the fast self-exit.
Evidence: earlier launches with no active frida-server lived 10s+; every launch
with root frida-server present dies in <4s.

## Concrete next levers (in priority order)

1. EVADE frida detection, not attach faster:
   - rename the server binary (not "frida-server") and run on a non-standard port;
   - strip the "frida"/"gum-js-loop"/"gmain" thread-name giveaways (use frida
     "gadget" script-runner or patch the server), then attach.
2. GADGET-ONLY (no server, no port to scan): the earlier gadget preload didn't log
   because wrap.sh isn't honored by this redroid build. Instead inject the gadget
   by adding it to the app's extracted lib dir (extractNativeLibs=true) and forcing
   a load via a patched `libexec` companion, OR via `zygote` LD_PRELOAD through
   `setprop wrap.<pkg>` on a redroid image that honors it.
3. Hook the detection itself inside libexecmain.so (TracerPid read, /proc scan,
   port 27042 connect) with an early gadget so the self-exit never fires, THEN
   frida-dexdump the unpacked dex for the HMAC key.

## Honest status
Environment fully built and RESUMABLE on the VPS (redroid up, app installed &
launching, frida-server+ptrace ready, SDK/AVD/objection/jadx/gadget all present,
hook.js/g.js written). The HMAC signing key is NOT yet extracted. Defeating
Ijiami-packer + ByteDance-Argus frida-detection is a real multi-step effort;
lever 1 (frida-detection evasion) is the most promising next move.

## Update 4 — ROOT CAUSE of the crash found (was NEVER frida)

The self-exit was a red herring caused first by a stuck persistent debug-app wait
(am set-debug-app -w from an earlier probe — cleared via
`settings delete global debug_app`, needed a container restart). After clearing
it the app FATAL-crashes at launch every time with:

    java.lang.UnsatisfiedLinkError: No implementation found for
    java.lang.ClassLoader s.h.e.l.l.N.al(...)  (Java_s_h_e_l_l_N_al)

`s.h.e.l.l.N` is the Ijiami unpack stub; `al()` is its native entry in
libexecmain.so. It is missing because:

- The APK's lib/ dirs contain ONLY arm64-v8a + armeabi-v7a (no x86/x86_64).
- The Ijiami per-abi stubs live in assets/ijm_lib/<abi>/{libexec.so,libexecmain.so}.
- CRUCIAL: assets/ijm_lib/**x86_64**/ EXISTS and is a full, NOT-stripped
  ELF 64-bit x86-64 pair (libexecmain.so 232288 b, libexec.so 840368 b).
  assets/ijm_lib/x86/ also present (32-bit).
- On the x86_64 process the loader looks for the stub in the app lib dir, finds no
  x86_64 there, and the arm64 stub can't provide the x86_64 JNI symbol -> crash.
  (It only ran earlier because the very first redroid boot happened to bridge it;
  that path is not reliable.)

## THE FIX (clean, native, no translation needed)

Repack the APK with the x86_64 packer stubs promoted into lib/x86_64/:

1. cd, unzip mb.apk; mkdir lib/x86_64
2. cp assets/ijm_lib/x86_64/libexec.so    lib/x86_64/
   cp assets/ijm_lib/x86_64/libexecmain.so lib/x86_64/
   (also copy any other assets/ijm_lib/x86_64/*.so if present)
3. Because content libs (libnms.so etc.) are arm64-only, keep arm64 libs too so
   translation still serves those; the STUB just needs a native x86_64 entry so
   s.h.e.l.l.N.al resolves. If the stub then dlopens arm64 content libs, ndk
   translation handles them.
4. zip -r, zipalign -p 4, apksigner sign with a debug key, install.
5. Now the app runs NATIVELY as x86_64 -> stable -> attach frida / dexdump / hook
   GatewaySignKey for the HMAC key.

Alternative if the repacked stub still misbehaves: install on an ARM64 redroid
(redroid/redroid:11.0.0_arm64) so the arm64 stub is native — but that needs an
arm64 host; our VPS is x86_64, so the repack above is the right move here.

## Resume state (all on VPS 43.225.196.214)
Fresh redroid container `mb` on /root/redroid-data2, booted, translation present.
MovieBox installs (crashes at launch until repacked). All tools present.
NEXT ACTION: do the lib/x86_64 repack in Update 4, then attach.

## Update 5 — repack SUCCEEDED past the link error; now hit SIGKILL integrity check

Fixed the launch crash chain:
- resources.arsc must be STORED (Android 11+); my first repack deflated it ->
  install DELETE_FAILED/format error. Rebuilt: zip everything deflated, then
  `zip -0` resources.arsc back in, keep AndroidManifest.xml IN the archive,
  zipalign -p 4, apksigner with a debug key -> installs "Success".
- Promoted assets/ijm_lib/x86_64/{libexec,libexecmain}.so into lib/x86_64/.
  RESULT: the `s.h.e.l.l.N.al` UnsatisfiedLinkError is GONE — the x86_64 stub now
  loads and the ClassLoaderContext line appears.

New wall (further in than ever): the process dies by **signal 9 (SIGKILL)**
immediately after "ClassLoaderContext is a special shared library", in a tight
respawn loop. No Java exception, no s.h.e.l.l error. This is the packer's native
INTEGRITY / anti-tamper self-kill — almost certainly because we re-signed the APK
(signature-hash check) and/or Ijiami detects the modified zip. It is NOT emulator
detection (it got past stub init) and NOT frida (none running).

## Next levers (ordered) for the integrity self-kill

1. Keep the ORIGINAL signature: instead of repacking+resigning, run the app
   UNMODIFIED and provide x86_64 via a different mechanism:
   - Install original arm64 APK, but drop the x86_64 stub into the app's native
     lib dir post-install (adb push into /data/app/.../lib/x86_64 with correct
     perms/selinux context) so the zip/signature is untouched.
   - OR run on an ARM image so no x86_64 stub is needed and signature stays intact.
2. Bypass the integrity check with frida BEFORE it fires: hook the SIGKILL path —
   intercept `kill`/`tgkill`/`syscall(__NR_tgkill)` and `pthread_kill` in libc, and
   the check in libexecmain, via an early gadget baked as a native lib load. Since
   the app is now x86_64-native, a standard x86_64 frida-gadget applies cleanly.
3. Since the app is finally x86_64-native, frida-server attach no longer needs the
   arm-translation timing hack — if we defeat the self-kill, attach + dexdump +
   GatewaySignKey hook should work directly.

The signature-preserving path (lever 1: push x86_64 stub post-install into the
original app) is the cleanest — it removes the integrity trigger entirely.

## Resume state
VPS: fresh redroid `mb` on /root/redroid-data3, booted. Original apk /root/mb/mb.apk
installs+runs-stub-loops; repacked /root/mb-x64.apk installs but SIGKILLs.
Debug keystore /root/debug.ks. All tooling present.

## Update 6 — signature-preserving inject: stub not linked by post-copy; two-fold block

Tried: install ORIGINAL signed apk, then copy the x86_64 libexec/libexecmain into
/data/app/.../lib/x86_64 (chmod 755). RESULT: worse than the repack — now BOTH
`s.h.e.l.l.N.al` UnsatisfiedLinkError AND signal 9 appear together. So merely
copying the .so into lib/x86_64 does not make the loader resolve it: Android
registers an app's native-lib search path at INSTALL time from the APK's own lib/
entries; a file dropped in afterward is not on that path for System.loadLibrary,
and redroid's ndk-translation only bridges libs it mapped at install.

## Net conclusion after a full night (honest)

Two independent walls, and beating one exposes the other:
- REPACK to add x86_64 stub -> loader resolves the stub (link error gone) but the
  packer's native INTEGRITY check SIGKILLs on the changed signature.
- KEEP signature + post-copy stub -> integrity intact but loader won't link the
  stub (not on install-time path) -> link error + SIGKILL.

The clean win needs the x86_64 stub present AT INSTALL TIME inside a zip the packer
still trusts. Options for next session, ordered:
1. ARM64 redroid host is the real unlock — original unmodified APK, arm64 stub is
   native, no repack, no integrity trip, translation not needed. Our VPS is
   x86_64; check if redroid arm64 image runs via qemu-user on it, or rent a
   short arm64 box just for the dump (key is static once dumped).
2. Defeat the integrity check on the repacked x86_64 apk with an early frida
   gadget (now that the app is x86_64-native, gadget injection is straightforward):
   hook kill/tgkill/pthread_kill + the libexecmain integrity routine so the
   self-kill never fires, then dexdump.
3. Patch the packer's signature check in libexecmain.so statically (it's x86_64,
   not stripped) — find the strcmp/hash compare and NOP it, repack.

Recommended: lever 1 (arm64) first — cheapest and avoids fighting the integrity
check at all. The HMAC key, once dumped ANYWHERE, drops into the gateway recipe
and the whole mobile-BFF catalogue opens.

## Resume state
VPS redroid `mb` (/root/redroid-data3) up. /root/mb/mb.apk (orig),
/root/mb-x64.apk (repacked, SIGKILLs), /root/rp (repack workdir), /root/debug.ks.
Full toolchain installed. All findings above.

## Update 7 — frida spawn blocked by redroid "jailed" state

After the x86_64 repack (app native), tried frida SPAWN mode (-f) to install
kill/tgkill/abort/exit hooks before the packer's integrity SIGKILL fires. Blocked:
`Failed to spawn: need Gadget to attach on jailed Android; default location
/root/.cache/frida/gadget-android-arm64.so`. Even with frida-server-x86_64 pushed
and launched via `docker exec -d mb` (uid 0), frida still reports the device as
"jailed" (non-root) for spawn. redroid does not expose the su/root path frida-server
needs for spawn-gate, and cannot write /proc/sys/kernel/yama/ptrace_scope from adb
shell (only from docker exec). So spawn-gating on this redroid is not available.

Confirms the earlier conclusion: the clean extraction host is ARM64 (original
unmodified APK, native stub, no repack -> no integrity trip, and a properly rooted
frida-server for spawn). Alternatively use frida-gadget baked into the repacked apk
(load-time, no server, no spawn needed) and hook the integrity self-kill from
inside — that sidesteps the "jailed" spawn limitation entirely and is the best
next move ON this x86_64 VPS.

## STRATEGIC (answered to user): what the key buys and VPS dependency
- Extracting: the x-tr-signature HMAC secret (base64 string). The signing ALGO is
  already fully recovered from bytecode; only this key is missing.
- Once dumped: drop it into the recovered algo in the on-device signer OR the CF
  gateway -> sign /wefeed-mobile-bff/ requests -> full mobile catalogue + HD +
  short videos (the titles the smaller web BFF lacks).
- VPS dependency: NONE for operation. VPS/emulator is a one-time EXTRACTION lab
  only. The key is a static constant; after dumping once, the app signs on-device
  and streams over the phone's own BD residential IP (mobile BFF returned 441
  "miss token", not 403 -> geo is not the blocker, signature is). No VPS in the
  running product.
- Risk: the algo carries a keyVersion field, so MovieBox CAN rotate the key
  server-side; if they ever do, re-extract. In practice these keys rarely rotate
  (would break shipped app versions), but it is a real, honest caveat.
