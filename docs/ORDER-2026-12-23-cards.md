# Order: cards and art (spec section 16, library 1.2)

Keeper's order, 2026-12-23. Owner, first-hand: "yes, yes" to (1) add the card to the 4Link
library and (2) the card carries the provider's band colours. Work only in the worktree
`4link-impl`, new branch `cards` from main (this commit). JDK 17. Push nothing. Touch no app
repository (4Usage, 4Keys, 4Zones, 4Dictate, 4Tasks, 4Home): they adopt this later.

## Why

The owner wants 4Usage shown on the 4Keys page as ONE card, the whole of its widget including
its painted burn-speed pictures, in 4Usage's own band colours. 4Link carries links (section 14),
one-path pictures and state (section 15); it has no card and no painted picture.

## 1. Spec: a new section 16 "Cards (for control surfaces)" in `docs/4LINK-SPEC.md`

Write it in the manner of sections 14 and 15 (rules, limits, who does what, what was measured).
Plumbing, never listed to a model (section 15a applies). Family callers only in 1.0; say so.

1.1 `cards.list`, version 1.0, effect read, no input. Output `{ "cards": "<JSON array as text>" }`,
each element `{ "id", "title", "state"? }`. `id` as a link id; `state` names one of the provider's
own state keys (section 15c): a ping for it means "read this card again". At most 16 cards.

1.2 `cards.get`, version 1.0, effect read, input `{ "id": "<card id>" }`. Output
`{ "card": "<JSON object as text>" }`:

    { "title": "...", "status": "...",
      "bands": { "go": "#2E7D32", "watch": "#F9A825", "caution": "#EF6C00", "danger": "#C62828" },
      "sections": [ { "title": "...", "picture": "<art id>", "headline": "...",
                      "rows": [ { "name": "...", "values": ["82%", "34.7%/h", "1h 30m"],
                                  "level": 82, "band": "caution" } ] } ],
      "list": { "title": "Upcoming resets", "items": ["...", "..."] },
      "actions": ["<link id>", "..."] }

- Limits: `title`, `status`, `headline`, a row's `name`, a `list.title`: section 14a's name
  length. A value and a list item: 24 characters. At most 8 sections, 8 rows a section, 3 values a
  row, 12 list items, 6 actions. The card's text at most 16 KiB. The reader drops what is over a
  limit or ill-formed and keeps the rest, with a reason for a log line, as `Links.parse` does.
- `level`: 0 to 100, section 15f's rule (`State.isLevel`).
- `band`: a closed set of four wire tokens, `go`, `watch`, `caution`, `danger`. An unknown band
  reads as none.
- `bands` (optional): each of the four tokens to an sRGB colour, exactly `#RRGGBB` (six hex
  digits, no alpha, nothing else accepted). A surface MAY use it for THAT card's bars and figures
  and nothing else; absent, partial or ill-formed, the surface uses its own colour for that token.
  State plainly that this is the card's exception alone: keys, links, `icons.get` pictures and
  state tokens stay uncoloured as section 15b says (the caller colours to its own scheme).
- `actions`: LINK IDS from the same provider's `links.list` (section 14), never link objects. A
  press is the ordinary invoke with origin user. An id that is not in `links.list` is not shown.
- A card is content, never layout: no sizes, positions, fonts or markup. Text is plain text and is
  untrusted like every description (section 8).
- State: the provider touches the card's key when the card's content changed, not on a timer.
  The surface reads at most once per ping (pings already coalesce, section 15c).

1.3 `art.get`, version 1.0, effect read, `"frame": true`, input `{ "id": "<art id>" }`: one
painted picture as a FRAME exactly as section 4a defines it (read-only SharedMemory beside the
reply, described by the reply's json: `width`, `height`, `stride`, `format` "RGBA_8888"). Never
bytes in the Bundle, never a compressed file: the receiver decodes nothing. At most 256 x 256
(262,144 bytes); a larger or mis-described frame is `failed` on the reading side. An unknown id is
`not_found` in the manner section 11 already uses for a missing thing. One picture a call. The
caller MAY keep it by (package, versionCode, id) as it keeps icons.
- Every art id MUST also answer in `icons.get` with a one-path picture (section 15b), the
  fallback for a surface that cannot show a bitmap or has not fetched it yet.
- Amend section 4a: its two rules about "an image of the user's screen" (FLAG_SECURE, never
  persisted) bind `screen.capture`-like frames; an `art.get` frame is the provider's own artwork
  and may be cached. Amend section 14a's "No bitmap and no URL, ever" only to add that a card or
  link still carries an id and never pixels. Section 3c's MUST (a caller that cannot consume a
  frame must not list a frame function to a model or a user) covers `art.get` unchanged.

1.4 Who does what (as 14c and 15e): the provider owns its cards, art and colours; the surface
owns layout, which cards it shows (its own setting) and its fallback colours. A surface asks the
provider directly; nothing requires a relay through another app.

1.5 Section 10/13: library version 1.2; header line of the spec updated as earlier drafts did.

## 2. Library (pure Kotlin beside `Links.kt` and `Icons.kt`, Android glue beside the frame code)

2.1 `Cards.kt`: constants (function ids, versions, limits, band tokens), data classes, `toText`
and `parse` with the limits and a drop callback, `FunctionSpec`s for the three functions, a
`handle`-style helper for a provider (as `Icons.handle`), and a reader-side check of an art
frame's description against the cap. Reuse `State.isLevel`, `Links` id and name rules.

2.2 Art frames: reuse the existing frame path in `ProviderCore`/`ClientCore`/`FourLinkProvider`;
add only what is needed to build an RGBA_8888 frame from pixels on the provider side and to
validate and read one on the caller side. No new transport.

2.3 `FourLink.VERSION` = "1.2". Nothing existing changes behaviour; unknown fields stay ignored.

## 3. Proof

Unit tests in the style of `LinksTest`/`IconsTest`: round trip; every limit (over-long strings,
too many of each, 16 KiB); bands (unknown token, bad colour forms such as `#FFF`, `#RRGGBBAA`,
names, lower/upper case hex); levels; actions; ill-formed JSON; art description checks (size cap,
stride, format). Instrumented or emulator proof with the two test apps the repo already has
(provider and caller, two uids), on your OWN emulator port (start `impl_phone_0231` on
emulator-5584 read-only; never emulator-5554/5556/5558/5580, never a 100.x device): `cards.list`,
`cards.get`, a ping leading to a re-read, and `art.get` delivering a 256 x 256 frame byte for byte
with the caller's writable mapping refused, as section 4a's measurement did. Record what was
measured in the spec's "measured" paragraph with the date. Report: branch, commits, test counts,
what you ran and what you did not, and anything in my text you had to change and why.
