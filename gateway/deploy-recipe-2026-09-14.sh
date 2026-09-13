#!/usr/bin/env bash
# Deploy gateway/worker.js to the live gateway, and PROVE it changed nothing for the
# phones already in the field.
# ===========================================================================
# What this deploy adds (see MB_COUNTRY_RAILS and routeMbRecipe in worker.js):
#   • 17 national categories — "Bengali Cinema" and the rest — built on the `country`
#     field their list endpoint honours;
#   • `home: true` on the categories that stand on their own, so Home and Categories
#     finally agree.
#
# Both are served ONLY to app version 1.2.0 and later. Every phone in the field today is
# 1.1.9 or lower and must receive a byte-identical recipe. That is not a claim to take on
# trust: this script captures the 1.1.9 answer before the deploy, captures it again after,
# and refuses to report success if the two differ.
#
#   CF_TOKEN=<token with Workers Scripts:Edit on account 2> bash gateway/deploy-recipe-2026-09-14.sh
#
# Only moviehouse-api serves /v1/mb-recipe, so the bees are deliberately not touched.
set -euo pipefail

CF_TOKEN="${CF_TOKEN:?export CF_TOKEN=<token with account-2 Workers Scripts:Edit>}"
ACCT2="2a32b6fbe7428f1dda56286a26300bdf"
WORKER="$(cd "$(dirname "$0")" && pwd)/worker.js"
API="https://api.sourovstore.dev/v1/mb-recipe"
OLD_UA="MovieHouse-Android/1.1.9"
NEW_UA="MovieHouse-Android/1.2.0"

say() { printf '\n== %s\n' "$1"; }

say "1/4  What 1.1.9 gets right now (this is what must not change)"
# cache-busted, because the recipe is edge-cached for ten minutes
before="$(curl -fsS -H "user-agent: $OLD_UA" "$API?t=$RANDOM$RANDOM")"
echo "   $(printf '%s' "$before" | wc -c) bytes, $(printf '%s' "$before" | node -e \
  'let d="";process.stdin.on("data",c=>d+=c).on("end",()=>console.log(JSON.parse(d).rails.length+" rails"))')"

say "2/4  Deploying moviehouse-api"
# keep_bindings is MANDATORY. Without it every secret, KV namespace and D1 binding on the
# live worker is wiped, which takes the whole app down, not just this feature.
cat > /tmp/mh-recipe-metadata.json <<'JSON'
{"main_module":"worker.js","compatibility_date":"2026-08-01","compatibility_flags":[],
 "keep_bindings":["secret_text","kv_namespace","d1","plain_text"]}
JSON
curl -fsS -X PUT -H "Authorization: Bearer $CF_TOKEN" \
  -F 'metadata=@/tmp/mh-recipe-metadata.json;type=application/json' \
  -F "worker.js=@${WORKER};type=application/javascript+module" \
  "https://api.cloudflare.com/client/v4/accounts/$ACCT2/workers/scripts/moviehouse-api" \
  | node -e 'let d="";process.stdin.on("data",c=>d+=c).on("end",()=>{const j=JSON.parse(d);
      console.log("   success:", j.success, j.success ? "" : JSON.stringify(j.errors));
      if (!j.success) process.exit(1);})'
sleep 5

say "3/4  Proving 1.1.9 still gets exactly the same recipe"
after="$(curl -fsS -H "user-agent: $OLD_UA" "$API?t=$RANDOM$RANDOM")"
if [ "$before" = "$after" ]; then
  echo "   IDENTICAL — nothing changed for any phone in the field."
else
  echo "   *** DIFFERENT — the old recipe changed. Investigate before shipping the app. ***"
  diff <(printf '%s' "$before") <(printf '%s' "$after") || true
  exit 1
fi

say "4/4  Proving 1.2.0 gets the new categories"
curl -fsS -H "user-agent: $NEW_UA" "$API?t=$RANDOM$RANDOM" | node -e '
let d=""; process.stdin.on("data",c=>d+=c).on("end",()=>{
  const rails = JSON.parse(d).rails;
  const country = rails.filter(r => r.country);
  const onHome  = rails.filter(r => r.home);
  console.log("   " + rails.length + " rails, " + country.length + " national, " +
              onHome.length + " on home");
  console.log("   national: " + country.map(r => r.title).join(", "));
  if (!country.length) { console.log("   *** no national categories came back ***"); process.exit(1); }
  const named = rails.filter(r => /moviebox/i.test(r.title || ""));
  if (named.length) { console.log("   *** a shelf names the library: " + named.map(r=>r.title)); process.exit(1); }
})'

echo
echo "Done. The app release can go out whenever you are ready; until it does,"
echo "this deploy is invisible to everyone."
