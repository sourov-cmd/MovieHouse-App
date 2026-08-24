# MovieHouse relay

Four Cloudflare Workers we own, deployed 2026-08-24:

```
mh-relay-1, mh-relay-2   account 1  77563fc6…   *.sourovstore.workers.dev
mh-relay-3, mh-relay-4   account 2  2a32b6fb…   *.snrgngbd.workers.dev
```

`RELAY_URLS` on the gateway interleaves the two accounts, so consecutive picks sit in
different daily-request pools.

## Schema

Drop-in compatible with the cinemaos-relay schema, so a resolved URL only needs its host
swapped:

```
GET https://<relay>/?url=<urlencoded target>[&headers=<urlencoded json>]&s=<signature>
GET https://<relay>/health
```

`s` is `base64url(HMAC-SHA256(RELAY_KEY, target + "|" + headersJson))`. Without a valid
signature the relay answers 403, so it can never be used as an open proxy against our own
account limits. Verified: no signature 403, wrong signature 403.

## Three things it does that the captured reference relay does not

1. **Recognises a playlist by its bytes, not its name.** The origins we peel to serve
   playlists at `/pl/<gzip blob>` and `master.txt`, and their segments arrive named
   `.woff2`. Extension and content-type sniffing see none of that.
2. **Requires a signature.** An open relay on the free plan is a way to lose the account's
   100k daily requests to a stranger in an afternoon.
3. **Signs the URIs it rewrites**, so a player can follow a master playlist all the way to
   its segments without the gateway minting anything. Verified live: a gateway-minted URL
   returns a playlist whose child URIs are themselves `mh-relay-*` URLs.

Bodies over 512 KB are streamed straight through, so a segment is never buffered to be
checked for playlist-ness.

## What it is worth, measured

Honest answer: **today it buys ownership, not coverage.** Over six live sources on
2026-08-24, from Cloudflare ORD, following manifest to variant to first segment:

| path | reached a real video segment |
|---|---|
| the third-party relay the resolver handed us | 4 / 6 |
| the bare origin behind it | 5 / 6 |
| our own relay | 5 / 6 |
| **ours worked where the bare origin did not** | **0** |

It could not be otherwise. Our relay is a Cloudflare Worker calling the same origin from
the same kind of place, so it sees what the origin shows a datacentre. The peeler is what
won coverage; this wins the path.

It is therefore wired in as the **last mirror on every source**, never as a route. The
route list and `measure()` are untouched, so it cannot regress anything, and the app walks
mirrors only after everything else has failed. What it does guarantee: when a proxy is
genuinely needed, it is ours, and it can never answer 429 because somebody else spent
their quota.

## Known behaviour: same-account loopback

A Worker cannot reach a `workers.dev` sibling on its own account. Measured:

| caller | mh-relay-1,2 (acct 1) | mh-relay-3,4 (acct 2) |
|---|---|---|
| ordinary external client, ie the phone | 200 | 200 |
| a Worker on account 1 | **404** | 200 |

This does not affect playback, because the phone is always an external client. It only
means a bee may fail to verify a relay on its own account. Since the relay is a mirror and
never a measured route, nothing depends on that verification.

## Deploying

```sh
curl -X PUT -H "Authorization: Bearer $CF_TOKEN" \
  -F 'metadata=@metadata.json;type=application/json' \
  -F 'worker.js=@worker.js;type=application/javascript+module' \
  ".../accounts/$ACCOUNT/workers/scripts/mh-relay-N"
```

The multipart part's **filename** must be `worker.js`, matching `main_module`. A rollback
attempt on 2026-08-24 using a file named `rollback.js` returned `success:false` for all
nine gateway scripts. Always include
`"keep_bindings":["secret_text","kv_namespace","d1","plain_text"]`.
