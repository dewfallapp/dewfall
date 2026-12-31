# Tasks

One pull request, `fix/363-search-button-jump`, which closes #363.

- [x] 1.1 `:app`: SearchTapAtStartTest taps the place where the search button was, in four cases: just after the inbox's read ends, with the read ending while the finger is down, and just after subscribing to a first channel while the inbox says "No channels yet", and while the app checks by itself. Each expects the sheet, the search button at the same place, and no check from the tap. On Android 10, show the first three failing on the old order, and the fourth failing at the largest font without the title's room.
- [x] 1.2 `:feature:inbox-ui`: "Check for new videos" before the search button. The four cases pass, at the normal and at the largest font.
- [x] 1.3 Record the reference images that show both buttons again, and look at each one. No other image changes. A new preview shows the app's own check running before the phone has answered: at the largest font, search is as high as when the check button shows, because the title keeps that button's room free and wraps the same.
- [x] 1.4 docs/design/screens.md: the order, with its date. docs/testing.md: the new test.
- [x] 1.5 Archive this change as the pull request's last commit, and run the reviewer again on it.
