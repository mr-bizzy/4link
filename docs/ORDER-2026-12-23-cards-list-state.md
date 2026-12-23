# Order: a state key for the LIST of cards (section 16a, library 1.3)

Keeper's order, 2026-12-23. Worktree `4link-impl`, branch `cards-list-state` from main. Unit tests
only. Push nothing. Touch no app repository.

## Why

Measured by the 4Keys team against 4Tasks 0.1.21: a card that is off in the provider when a page
opens, and is then switched on, is never noticed. Its key was not in `cards.list`, so the surface
had nothing to subscribe to, and surfaces do not poll. 4Usage has the same gap.

## What

1. `cards.list`'s reply may carry a second field beside `cards`: `"state": "<one of the
   provider's own state keys>"` (plain text field of the reply, section 15c's name rule). A ping
   for it means "the LIST changed: read `cards.list` again". The provider touches it when a card is
   added, removed, or its `id`, `title` or `state` in the list changes, and never for a card's
   content. A surface that shows, or has placed, any card of that provider subscribes to it.
   Absent or ill-formed: ignored, and everything is as in 1.2.
2. Say in 16a that a provider SHOULD keep `cards.list` in its catalogue even when it currently
   offers no card (an empty array and the list's `state`), so a surface can wait for the first one.
3. `Cards.kt`: the provider helper takes an optional list key; the reader returns it beside the
   cards (keep the existing `parseList` signature working, add what is needed next to it).
   `FourLink.VERSION` = "1.3"; section 10's sentence on minors gains 1.3; spec status line.
4. While in section 15c: where it says a key's seq rises "with every change of that key", make
   the contract explicit: a key's seq only rises, a different seq means the value may have changed,
   and a reader must not expect consecutive values (the store uses one floor across keys).

Tests for each. Report commit and counts, conclusion first, and the exact reply shape.
