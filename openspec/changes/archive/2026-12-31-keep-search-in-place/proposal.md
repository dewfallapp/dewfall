# Proposal

## Why

Right after the app opens, a tap on the inbox's search button can miss ([#363](https://github.com/dewfallapp/dewfall/issues/363)). "Check for new videos" shows to the right of the search button, but only once the phone has answered that the user has a channel. When it comes, it takes the search button's place and pushes that button to the left. A finger that lands just after that starts a check that the user didn't ask for, with requests to YouTube on any network. When it happens while the finger is down, nothing opens.

## What Changes

- **The order.** "Check for new videos" goes before the search button. The search button stays at the far right, where it is on the Channels and Downloads screens, and doesn't move when the check button comes or goes.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `inbox`: the check button's place, and a scenario for a tap on search as the inbox opens.

## Impact

- `:feature:inbox-ui`: the order of two buttons in the top bar, the title's width while the check button doesn't show, a preview, and the reference images that show both buttons.
- `:app`: a new emulator test, SearchTapAtStartTest.
- docs/design/screens.md and docs/testing.md, in a few lines each. The design export doesn't change.
- No new dependency, request, setting, stored data, log line or permission.

## The maintainer's answers

December 31, 2026, in cross-session messages. Answered by the coordinating session under the maintainer's delegation of December 1, 2026.

1. "may I boot emulator-5556, and A, B or C?" A was "keep the check button's room empty from the start until the read answers", B "keep that room empty with no channels too. Search never moves, but a gap stays at the right." and C "put the check button before search. Search never moves, but it changes the spec's and the design's order." Answer: "Yes, boot it, and A".
2. "B, or keep A with those test changes?", because A adds a move for users with no channel, and doesn't cover subscribing while the inbox shows. Answer: ""C": "Check for new videos" goes before search. Search then keeps the far right place that it has on Channels and Downloads, nothing tappable moves, and new users see no gap."

The second answer approves this change's words: "Approved wording, as a small OpenSpec change (for example keep-search-in-place), in the inbox spec's "The inbox has a button that checks for new videos": Replace "a button after the search button" with "a button before the search button". Add: "The search button SHALL keep its place whether or not this button shows." Add the scenario "Tapping search as the inbox opens": WHEN the user taps the search button while the inbox's read answers, or right after subscribing to a first channel, THEN the "Choosing a search" sheet opens and no check for new videos starts. Only grammar changes without asking me."
