# Tasks

One pull request, which closes #378 and archives this change as its last commit.

## 1. The fix

- [ ] 1.1 ViewModel tests first, with a fake whose subscriptions read throws: at once, and after a first answer with the Unsubscribe dialog open; verify that both fail without the fix
- [ ] 1.2 `YouTubeSearchIntent.SubscriptionsUnreadable`: the reducer sets `subscribedIds` to null and closes the dialog; a reducer test checks that and that the results and the saved subtitles stay
- [ ] 1.3 The ViewModel catches the read and dispatches the intent; verify `./gradlew :feature:youtube-search-logic:test :feature:youtube-search-ui:testDebugUnitTest` passes
- [ ] 1.4 A ViewModel test that a new ViewModel, as the next Search YouTube has, reads the subscriptions again after a failure

## 2. The screen

- [ ] 2.1 A preview of results with the subscriptions unknown, with a light and a large font screenshot test; look at both images, and verify that no other reference image changes
