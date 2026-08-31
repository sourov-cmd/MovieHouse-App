#!/usr/bin/env bash
# Deploy the FebBox 4K fix (gateway/worker.js) to the MAIN worker.
#
# The FebBox resolver runs ONLY on the main worker (moviehouse-api, account 2).
# The bees (mh-bee-*) only do probe/cinemaos and never touch FebBox code, so
# for THIS change only moviehouse-api needs the new file. (To keep the whole
# fleet byte-identical you may also push mh-bee-1..8, but it changes no output.)
#
# Requires a Cloudflare API token with Workers Scripts:Edit on account 2.
set -euo pipefail

CF_TOKEN="${CF_TOKEN:?export CF_TOKEN=<token with account-2 access>}"
ACCT2="2a32b6fbe7428f1dda56286a26300bdf"   # moviehouse-api, mh-bee-1..4
ACCT1="77563fc6ddc6972e535f97bfb5e123bc"   # mh-bee-5..8
WORKER="$(dirname "$0")/worker.js"

# keep_bindings is MANDATORY or secrets/KV/D1 get wiped.
cat > /tmp/mh-metadata.json <<'JSON'
{"main_module":"worker.js","compatibility_date":"2026-08-01","compatibility_flags":[],
 "keep_bindings":["secret_text","kv_namespace","d1","plain_text"]}
JSON

deploy () { # $1=account  $2=script name
  echo "-> $2 (account $1)"
  curl -sS -X PUT -H "Authorization: Bearer $CF_TOKEN" \
    -F 'metadata=@/tmp/mh-metadata.json;type=application/json' \
    -F "worker.js=@${WORKER};type=application/javascript+module" \
    "https://api.cloudflare.com/client/v4/accounts/$1/workers/scripts/$2" \
    | node -e "let d='';process.stdin.on('data',c=>d+=c);process.stdin.on('end',()=>{const j=JSON.parse(d);console.log('   success:',j.success,j.success?'':JSON.stringify(j.errors));})"
}

# The one that actually matters for the 4K fix:
deploy "$ACCT2" moviehouse-api

# Optional: keep the fleet identical (no behavioural change for FebBox).
for n in mh-bee-1 mh-bee-2 mh-bee-3 mh-bee-4; do deploy "$ACCT2" "$n"; done
for n in mh-bee-5 mh-bee-6 mh-bee-7 mh-bee-8; do deploy "$ACCT1" "$n"; done

echo "Done. Verify:  curl -s https://api.sourovstore.dev/v1/health"
echo "Then a title:  curl -s 'https://api.sourovstore.dev/v1/play/movie/693134?full=1&febbox=1' | grep -o 'FebBox 4K[^\"]*'"
