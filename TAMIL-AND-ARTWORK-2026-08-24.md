# 13 - Taking back /api/boxart and /api/tamil-blasters

Two of the endpoints PvrPlay still answers and we did not. Both are now served by us, and
both came out better than theirs. Measured 2026-08-24.

## /v1/artwork, which replaces /api/boxart

`/api/boxart?items=movie:550,tv:1399` was never anything but TMDB. Compared live: the
`logo` it returns for Fight Club is `/7Uqhv24pGJs4Ns31NoOPWFJGWNG.png`, which is TMDB's own
top-voted English logo, and its `backdrop` is TMDB's first backdrop. Verified on three
titles, our logo matches theirs exactly on all three.

So this was never a dependency to break, only one to stop paying. We already hold two TMDB
keys.

```
GET /v1/artwork?items=movie:550,tv:1399,movie:315635
-> { "movie:550": { art, logo, backdrop }, ... }
```

`art` prefers the textless backdrop, because a backdrop with burnt-in titles sitting behind
a title card looks wrong. Cached a day at the edge.

## /v1/tamil, which replaces /api/tamil-blasters

Theirs is a scrape of a WordPress site plus TMDB enrichment. We do the same scrape. The
result is strictly larger:

| | PvrPlay | ours |
|---|---|---|
| titles | 110 | **960+ verified, 7,032 claimed by the source** |
| pages | 5 | **40+ verified, 293 claimed** |
| embeds per title | 1 (`embed_url`) | **2** (`embeds[]`, `embed_url` kept for compatibility) |
| Evil Dead Burn (2026) | returns nothing | full record |

That last row is not cherry-picked. Their feed is a 110-title window; anything outside it
simply is not there.

**Honest about the depth.** The source advertises 293 pages, and pages 1 through 40 were
checked and all serve 24 articles. Page 50 answered HTTP 504 after 30 s, twice, so the deep
end of that site is not reliable today. We do not pretend otherwise: `tbFetch` gives the
whole attempt 20 s across all three bases and then returns `503 upstream_empty` or
`upstream_unreachable` rather than hanging, and an empty result is never cached, because
caching one 504 for six hours turns a bad minute into a bad evening. So the honest figure
is 960+ titles verified reachable against their 110, not 7,032.

```
GET /v1/tamil?page=1        -> { movies[], page, pages, total, source }
GET /v1/tamil/<slug>        -> { found, movie }
```

A record carries slug, title, year, languages, poster, tmdb_id, media_type, poster_path,
backdrop_path, release_date, vote_average, and on the detail route also genres, country,
language, director, writer, cast, story and every embed on the page.

### Three things the page teaches you only if you read it

1. **The domain rotates.** `1tamilblasters.pro` redirected to `.sale` on the day this was
   written, so `TB_BASES` is a list and redirects are followed rather than assumed.
2. **The title carries the language, and not always in brackets.** "Irumudi (2026) Telugu"
   leaves "Irumudi Telugu" behind and TMDB matches nothing. Bare trailing language words
   are peeled off and recorded as languages. Bracket contents are only accepted as a
   language when they actually are one: "[Accident on Hill Road]" is an alternate title,
   and filing it as a language poisons the language filter.
3. **The labels are not the obvious ones.** The page writes
   `<strong>Directed and written by:</strong>`, `<strong>Starring by:</strong>`,
   `<strong>Story:</strong>`. A regex written from memory instead of from the page returned
   the string `"s:"` as the entire genre list. Read off the page's own `<strong>` labels.

### Not every title gets a TMDB id, and that is correct

11 of 24 on page 2. The misses are television packs like
"Thukra Ke Mera Pyaar S02 EP (01-41)", which is not a film and has no single TMDB record.
`/search/movie` falls back to `/search/multi`, then to a search without the year, before
giving up. A title with no match still ships, with its own poster and metadata.

### Cache versioning

`TB_CACHE_V` is bumped whenever the parser changes. Without it a parser fix stays invisible
behind the six hour edge cache, which is exactly what happened twice while writing this.

## What is still theirs

Nothing, for these two. `/api/live-matches` is deliberately not rebuilt: the owner does not
want sports or live TV.
