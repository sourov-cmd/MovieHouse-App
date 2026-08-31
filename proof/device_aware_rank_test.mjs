// Device-aware FebBox 4K ranking test.
// Mirrors feb4kRank() from gateway/worker.js exactly and proves that:
//  - A Dolby-capable device (hardAudio=true / cap absent): 4K first (byte-for-byte old order).
//  - A non-Dolby device (hardAudio=false): playable copy first, hostile 4K last (no spinner).
// Nothing is dropped in either case; only the order changes.

function feb4kRank(f, cap) {
  const canHardAudio = !cap || cap.hardAudio !== false;
  if (f.is4k && !f.remux && !f.audioHostile) return 0;
  if (f.is4k && !f.remux && f.audioHostile) return canHardAudio ? 1 : 4;
  if (f.is4k && f.remux) return canHardAudio ? 2 : 5;
  return 3;
}

function order(files, cap) {
  return [...files]
    .sort((a, b) => (feb4kRank(a, cap) - feb4kRank(b, cap)) || (b.size - a.size))
    .map((f) => f.name);
}

// Realistic FebBox file set for one title.
const files = [
  { name: "Dune.2160p.HEVC.EAC3",       is4k: true,  remux: false, audioHostile: true,  size: 18e9 },
  { name: "Dune.2160p.HEVC.AAC",        is4k: true,  remux: false, audioHostile: false, size: 14e9 },
  { name: "Dune.2160p.REMUX.TrueHD",    is4k: true,  remux: true,  audioHostile: true,  size: 82e9 },
  { name: "Dune.1080p.x264.AAC",        is4k: false, remux: false, audioHostile: false, size: 3e9 },
  { name: "Dune.720p.x264.AAC",         is4k: false, remux: false, audioHostile: false, size: 1e9 },
];

let pass = 0, fail = 0;
function check(label, got, want) {
  const ok = JSON.stringify(got) === JSON.stringify(want);
  console.log(`${ok ? "PASS" : "FAIL"} | ${label}`);
  if (!ok) { console.log("   got :", got); console.log("   want:", want); fail++; } else pass++;
}

// 1) Dolby-capable device (default / cap absent) => original order preserved.
const dolby = order(files, { hardAudio: true });
check("Dolby device: playable 4K first, hostile 4K next, REMUX, then 1080p/720p", dolby, [
  "Dune.2160p.HEVC.AAC",      // rank 0
  "Dune.2160p.HEVC.EAC3",     // rank 1
  "Dune.2160p.REMUX.TrueHD",  // rank 2
  "Dune.1080p.x264.AAC",      // rank 3 (bigger)
  "Dune.720p.x264.AAC",       // rank 3
]);

// 2) cap absent entirely => identical to Dolby (backward compatible, old apps).
check("cap absent === Dolby order (backward compatible)", order(files, undefined), dolby);

// 3) Non-Dolby device (hardAudio=false) => playable copies first, hostile 4K sinks to bottom.
const cheap = order(files, { hardAudio: false });
check("Non-Dolby device: playable 4K first, then 1080p/720p, hostile 4K + REMUX LAST", cheap, [
  "Dune.2160p.HEVC.AAC",      // rank 0 (still first: plays fine)
  "Dune.1080p.x264.AAC",      // rank 3
  "Dune.720p.x264.AAC",       // rank 3
  "Dune.2160p.HEVC.EAC3",     // rank 4 (undecodable here -> pushed down, no spinner)
  "Dune.2160p.REMUX.TrueHD",  // rank 5 (heaviest + undecodable -> last)
]);

// 4) No source is ever dropped, in either scenario.
check("Non-Dolby keeps ALL 5 sources (nothing removed)", cheap.length, 5);
check("Dolby keeps ALL 5 sources (nothing removed)", dolby.length, 5);

// 5) A title with a playable-audio 4K still leads on a non-Dolby phone (real 4K, no quality loss).
check("Non-Dolby still gets a real 2160p source first", cheap[0].includes("2160p"), true);

console.log(`\n${pass} passed, ${fail} failed`);
process.exit(fail ? 1 : 0);
