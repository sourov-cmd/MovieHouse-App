# 17 - Where the three missing scrapers actually live, and why they are not worth chasing yet

`z2` Rive, `vc` Vidcore and `h0` Xpass were the three cinemaos scrapers whose real upstream
we could not find. Two of the three are now identified. Neither is worth building before
the egress exists, and this file records why so nobody spends the afternoon again.

## vidapi.xyz is a directory

`vidapi.xyz/embed/movie/<tmdbId>` is itself an aggregator. Its server list is a set of
iframes, and the names line up with cinemaos's scraper ids:

| vidapi iframe | cinemaos id | reachable from a Worker |
|---|---|---|
| `stream.vidapi.xyz/xps?tmdb=` | `h0` **Xpass** | 200 |
| `stream.vidapi.xyz/vcr?tmdb=` | `vc` **Vidcore** | 200 |
| `stream.vidapi.xyz/vnest?tmdb=` | `vn` VidNest | 200 |
| `stream.vidapi.xyz/vesy?tmdb=` | Videasy | 200 |
| `stream.vidapi.xyz/vpls?tmdb=` | - | 200 |
| `stream.vidapi.xyz/vsrc?imdb=` | - | 200 |
| `vidfast.pro/movie/<id>` | `vf` Vidfast | 403 from a Worker |
| `embedmaster.link/movie/<imdb>` | - | 403, Cloudflare challenge |
| `multiembed.mov/?video_id=` | - | 403, Cloudflare challenge |

## Vidcore is 2embed.cc

The `vcr` page gives itself away in its own frame-buster:

```js
if (window == window.top) { window.location.replace("https://www.2embed.cc//vcr?tmdb=550&ref=mdrct"); }
```

And `2embed.cc/embed/550` then points at `streamsrcs.2embed.cc/vnest?tmdb=550`.

## Why this is a dead end for now

The chain folds back on itself. `vc` Vidcore resolves through 2embed to **vnest**, and
vnest is one of the four upstreams that answers 403 to a Cloudflare Worker. So owning
Vidcore buys nothing that owning VidNest would not already buy, and both wait on the same
egress.

The value is also low on its own terms. Across every live measurement today, on Fight Club,
The Dark Knight, Spider-Man Homecoming, Oppenheimer, Game of Thrones and Breaking Bad,
`z2`, `vc` and `h0` returned **zero sources every time**. They are called and they are
kept, because nothing is ever removed, but they are not carrying the app.

## Order of work this implies

1. **FebBox account.** One free account finishes the ShowBox 4K family, and that family
   needs no egress at all. Highest value per unit of effort by a wide margin.
2. **Egress.** Unlocks vn, vf, redflix, q4 Nebula and the MovieBox test in one move, and
   `vc` follows for free through vnest.
3. `z2` Rive is still unlocated. Leave it; it produces nothing today.
