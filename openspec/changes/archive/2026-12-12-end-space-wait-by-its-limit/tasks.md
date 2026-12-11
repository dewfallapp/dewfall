# Tasks

One pull request, which closes #331 and #340 and archives this change as its last commit.

## 1. The database

- [x] 1.1 Give `space_wait` an AUTOINCREMENT `id` and a nullable `limit_bytes`; `SPACE_WAIT_QUERY` returns the wait's ID and `limit_bytes`; commit the schema file the build writes; verify `./gradlew :core:database:assembleDebug` passes and the schema file's `createSql` for `space_wait` has AUTOINCREMENT
- [x] 1.2 DownloadQueueDao's `waitForSpace` takes the try's limit, ends an old wait under it, inserts a new row with it, or records it when the stored one is null; DownloadDao gets `endSpaceWaitUnder(limitBytes)`, `endSpaceWaitIfOver(limitBytes)` and `markSpaceWaitNotified(id)`
- [x] 1.3 DAO tests in SpaceWaitDaoTest: two waits get different IDs after the first is deleted; a late mark leaves a new wait unnotified; `endSpaceWaitUnder` keeps a wait at the new limit and ends one under it or with none; `waitForSpace` at a higher limit begins a new wait, at a lower or equal one keeps the wait and its limit, and records a limit over a null one; `endSpaceWaitIfOver` ends a wait under the given limit and keeps one at or above it or with a null; `endSpaceWaitIfOver(id, limitBytes)` keeps a wait that began since, even one that met a lower limit, and ends the wait it names; verify `ANDROID_SERIAL=emulator-5556 ./gradlew :core:database:connectedDebugAndroidTest` passes on Android 10

## 2. The data layer

- [x] 2.1 SpaceBudget becomes an interface with `left()` and `limitRead()`; LimitedDownloadSpace's budget remembers the limit it compared, and a budget made while the space can't be read still reports a readable limit; DownloadQueue's `waitForSpace` takes it; LimitedDownloadSpaceTest covers it
- [x] 2.2 `spaceWaitState()` counts a wait over by the limit as not holding, and the rows' `waitHolds` reads it; SpaceWaitRecord's `markNotified(waitId)` and `endIfOver(waitId)` with the limit for downloads; RoomDownloadsRepositoryTest covers rows and banner
- [x] 2.3 StorageLimitRepository's `set` and FileUserDataRepository's import call `endSpaceWaitUnder`; tests on both paths: the end throws once, the state says the wait doesn't hold, and `endIfOver` ends it with no second raise; a lower or equal limit leaves it; verify `./gradlew :core:data:testDebugUnitTest` passes

## 3. The engine

- [x] 3.1 VideoDownloader passes each budget stop's `limitRead()` through DownloadOutcomes; StorageLimitRunTest checks the limit each stop passes
- [x] 3.2 SpaceWaitNotice keeps `postedFor`, the ID it posted for; SpaceWaitNoticeTest: a new wait during a failed mark posts its own notification, a mark names the posted wait, a failed `endIfOver` is tried again after 30 seconds; verify `./gradlew :core:download:testDebugUnitTest` passes

## 4. The docs

- [x] 4.1 docs/architecture.md's "The wait for space" and the `space_wait` row of its database table, and SpaceWaitEntity's KDoc; dated notes in ADR 0005 and ADR 0013 quoting the coordinating session's answer
