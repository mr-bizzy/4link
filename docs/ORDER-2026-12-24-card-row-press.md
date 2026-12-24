# Order: a card's rows can be pressed (section 16b, library 1.4)

Keeper's order, 2026-12-24. Owner, first-hand: "go please" to completing 4Tasks tasks from the
4Keys page. Worktree `4link-impl`, branch `card-row-press` from main. Unit tests only. Push
nothing. Touch no app repository.

## What

1. A row may carry `"id"`: text, opaque to the surface, at most 200 characters (a link id's rule).
   Ill-formed: dropped, the row kept (it is then not pressable).
2. A card may carry `"press"`:

       "press": { "function": "tasks.complete", "argument": "id", "label": "Complete" }

   - `function`: an id of a function in the SAME provider's catalogue. `argument`: the name of
     that function's text argument that takes the row's `id`. `label` (optional, at most 24
     characters): the verb a surface shows and uses in a question ("Complete").
   - A press on a row that has an `id` is the ordinary `invoke` of that function with arguments
     exactly `{ <argument>: <row id> }`, origin user (section 4c). Nothing else is sent.
   - The surface takes the function's effect, `confirm` and schema from the CATALOGUE, never from
     the card, and applies sections 3b and 3d and its own rules for asking the user. A `press`
     naming a function that is not in the catalogue, is `read`, carries a frame, or whose schema
     does not have that argument as text, is ignored: the card is drawn and no row is pressable.
   - One `press` for the whole card: every row with an `id` is pressable in the same way. No
     per-row functions, so nothing floods `links.list`.
   - After a press the surface may mark the row as waiting; it never removes or changes a row on
     its own say. The provider changes the card and touches its key as for any change.
   - Still plumbing: a model is never offered a card or its press (section 15a).
3. `Cards.kt`: the fields, limits, parse with drops, build; a surface-side helper that, given a
   parsed card and the provider's `Catalogue`, returns the pressable function or null by the rules
   above, and one that builds the arguments for a row. `cards.get` becomes function version 1.1
   (new output keys, section 3). `FourLink.VERSION` = "1.4"; section 10 and the status line.
4. The worst legal card must still fit the 64 KiB cap with every row carrying a 200-character
   3-byte id and a `press`: extend that test and state the measured size; if it no longer fits,
   stop and tell me the size rather than changing a limit.

Tests for each rule. Report commit, counts, the exact shapes and helper signatures, conclusion
first.
