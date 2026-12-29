# Tasks

One pull request, which closes #390 and archives this change as its last commit.

## 1. The channel page

- [x] 1.1 ViewModel tests first: a subscription read that throws at once, one that throws after an answer with the dialog open, one of a moved channel's two reads that throws, a failed load with a read that throws, a next page that reads again, an unsubscribe that throws, and one of a moved channel's two unsubscribes that throws, after which a second tap finishes the job; verify that each fails without the fix
- [x] 1.2 `ChannelIntent.SubscriptionsUnreadable`: the reducer empties `reads` and closes the dialog, with a reducer test that the channel, the load and the saved subtitles stay
- [x] 1.3 The ViewModel catches the read, and its unsubscribe uses `writeFailed`
- [x] 1.4 A preview of a loaded page with no card, with a light and a large font screenshot test

## 2. Search YouTube

- [x] 2.1 ViewModel tests first: a subscribe and an unsubscribe that throw keep the button and the results; verify that both fail without the fix
- [x] 2.2 Both writes use a `writeFailed` handler

## 3. The Takeout import

- [x] 3.1 Repository tests first: a `subscribeAll` that throws gives `Failed(NOT_SAVED)` and logs nothing of the file or its channels, and a cancelled import still ends as cancelled; verify that the first fails without the fix
- [x] 3.2 `TakeoutImportFailure.NOT_SAVED`, the repository's catch, the banner and the button's label, with a ViewModel test that the failure shows and the next picked file is imported
- [x] 3.3 A DAO test on an emulator: when one row of `subscribeAll` fails, none is kept
- [x] 3.4 A preview of the banner, with a light, a dark and a large font screenshot test
- [x] 3.5 docs/architecture.md: the import's errors and the page's read

## 4. By hand, on the emulator

- [x] 4.1 Subscribe and unsubscribe on both screens, and an import, still work
- [x] 4.2 With a trigger in the debug app's database that refuses inserts and deletes on `channels`, the same steps change nothing and don't crash
- [x] 4.3 With the `channels` table renamed, a channel page opens with no card
