# Tasks

One pull request, which closes #337 and archives this change as its last commit.

## 1. The notice

- [x] 1.1 SpaceWaitNotifications gains `shows()`, which reads the active notifications, and `post` keeps the shown notification's `when` when it replaces one
- [x] 1.2 SpaceWaitNotice remembers `shown` and updates a notification that still shows when the wait's count, limit or sentence changes, counting a read within a second of its own post as showing and a read that throws as not showing
- [x] 1.3 SpaceWaitNoticeTest: the count drops after "Download now", a video joins, the limit lowers, the storage turns unreadable, a swiped notification gets no update, a read within the second of a post updates, a read that throws updates nothing, a process start with the notification showing updates once; verify `./gradlew :core:download:testDebugUnitTest` passes

## 2. The checks and docs

- [ ] 2.1 Hand check on emulator-5556: seed a wait, then "Download now" on one waiting row, lower the limit, and swipe the notification away then change the count; screenshots in the pull request
- [x] 2.2 docs/architecture.md's "The wait for space"
