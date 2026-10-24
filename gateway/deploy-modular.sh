#!/usr/bin/env bash
# Deploy a Cloudflare Workers MODULE bundle (multipart PUT), preserving all bindings.
#
# Verified working 2026-10-25 (moviehouse-api 3 modules, mh-lib 1 module).
# Rules learned the hard way (see deployed-snapshot-2026-10-25/README.md):
#   * curl -F uses the FILE NAME as the module name — files must be named
#     exactly `lib.js`, `worker.js`, `mb_adult_snapshot.js`, `lib-worker.js`.
#   * keep_bindings preserves binding TYPES across the PUT.
#
# Usage:
#   deploy-modular.sh <cf-api-token> <account-id> <script-name> <compat-date> \
#                     <main-module-name> <module-file...>
# Example:
#   deploy-modular.sh "$CLOUDFLARE_API_KEY_2" 2a32b6... moviehouse-api 2026-08-01 \
#     worker.js snapshot/worker.js snapshot/lib.js snapshot/mb_adult_snapshot.js
# Each module file must be named its module name (cp it first if not).
set -euo pipefail

TOKEN="$1"; ACCT="$2"; SCRIPT="$3"; COMPAT="$4"; MAIN="$5"; shift 5
[ $# -ge 1 ] || { echo "no modules given" >&2; exit 1; }

DIR=$(mktemp -d)
trap 'rm -rf "$DIR"' EXIT
for f in "$@"; do
  base=$(basename "$f")
  cp "$f" "$DIR/$base"
done

# Binding kinds: add to this list if the script ever gains a new binding type.
printf '{"main_module":"%s","compatibility_date":"%s","compatibility_flags":[],"keep_bindings":["secret_text","kv_namespace","d1","plain_text","ratelimit"]}' \
  "$MAIN" "$COMPAT" > "$DIR/metadata.json"

ARGS=(-F "metadata=@$DIR/metadata.json;type=application/json")
for f in "$@"; do
  base=$(basename "$f")
  ARGS+=(-F "$base=@$DIR/$base;type=application/javascript+module")
done

resp=$(curl -sS -X PUT -H "Authorization: Bearer $TOKEN" "${ARGS[@]}" \
  "https://api.cloudflare.com/client/v4/accounts/$ACCT/workers/scripts/$SCRIPT")

if printf '%s' "$resp" | python3 -c 'import sys,json; sys.exit(0 if json.load(sys.stdin).get("success") else 1)'; then
  echo "deploy OK: $SCRIPT"
else
  echo "deploy FAILED: $SCRIPT" >&2
  printf '%s\n' "$resp" >&2
  exit 1
fi
