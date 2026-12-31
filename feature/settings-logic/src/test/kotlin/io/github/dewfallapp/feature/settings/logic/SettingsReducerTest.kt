package io.github.dewfallapp.feature.settings.logic

import io.github.dewfallapp.core.model.CleanupSettings
import io.github.dewfallapp.core.model.DebugInfo
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.SubtitleRetention
import io.github.dewfallapp.core.model.WatchedCleanup
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val UNREAD = SettingsState()
private val READ = SettingsState(limit = StorageLimit.GB_10)
private val CHOOSING = SettingsState(limit = StorageLimit.GB_10, choosing = true)
private val CLEANUP_READ = READ.copy(cleanup = CleanupSettings.DEFAULT)
private val CLEANUP_ONLY = SettingsState(cleanup = CleanupSettings(WatchedCleanup.NEVER, true))
private val CHOOSING_WITH_CLEANUP = CHOOSING.copy(cleanup = CleanupSettings.DEFAULT)
private val COUNTS = ImportCounts(channels = 42, videos = 310, kept = 5)
private val BUSY = CLEANUP_READ.copy(dataBusy = true)
private val ASKING = BUSY.copy(confirm = COUNTS)
private val RETENTION_READ = CLEANUP_READ.copy(retention = SubtitleRetention.FOREVER)
private val CHOOSING_RETENTION = RETENTION_READ.copy(choosingRetention = true)
private val INFO =
    DebugInfo(
        appVersion = null,
        androidVersion = "16",
        apiLevel = 36,
        phoneModel = "Google Pixel 9",
        crash = null,
        errors = emptyList(),
    )
private val SHOWING_INFO = RETENTION_READ.copy(debugInfo = INFO)

/** Every kind of state the screen can be in. */
private val ALL_STATES =
    listOf(
        UNREAD,
        READ,
        CHOOSING,
        CLEANUP_READ,
        CLEANUP_ONLY,
        CHOOSING_WITH_CLEANUP,
        BUSY,
        ASKING,
        RETENTION_READ,
        CHOOSING_RETENTION,
        SHOWING_INFO,
    )

private fun reduce(state: SettingsState, intent: SettingsIntent) =
    SettingsReducer.reduce(state, intent)

class SettingsReducerTest {
    @Test
    fun `the screen starts with no limit and no dialog`() {
        assertEquals(SettingsState(limit = null, choosing = false, cleanup = null), SettingsState())
    }

    @Test
    fun `a read limit shows in every state, and leaves the dialog as it is`() {
        for (state in ALL_STATES) {
            val next = reduce(state, SettingsIntent.LimitRead(StorageLimit.GB_20)).state

            assertEquals(state.copy(limit = StorageLimit.GB_20), next)
        }
    }

    @Test
    fun `the row opens the dialog once the limit is read`() {
        assertEquals(CHOOSING, reduce(READ, SettingsIntent.OpenLimit).state)
        assertEquals(CHOOSING, reduce(CHOOSING, SettingsIntent.OpenLimit).state)
    }

    @Test
    fun `the row opens nothing before the limit is read`() {
        assertEquals(UNREAD, reduce(UNREAD, SettingsIntent.OpenLimit).state)
    }

    @Test
    fun `closing the dialog keeps the limit`() {
        for (state in ALL_STATES) {
            assertEquals(
                state.copy(choosing = false),
                reduce(state, SettingsIntent.CloseLimit).state,
            )
        }
    }

    @Test
    fun `a choice closes the dialog and leaves the limit to the phone's answer`() {
        for (state in ALL_STATES) {
            val next = reduce(state, SettingsIntent.ChooseLimit(StorageLimit.GB_5)).state

            assertEquals(state.copy(choosing = false), next)
        }
    }

    @Test
    fun `read cleanup settings show in every state, and leave the rest as it is`() {
        val read = CleanupSettings(WatchedCleanup.AFTER_A_WEEK, clearUnwatched = true)
        for (state in ALL_STATES) {
            val next = reduce(state, SettingsIntent.CleanupRead(read)).state

            assertEquals(state.copy(cleanup = read), next)
        }
    }

    @Test
    fun `a cleanup choice or toggle leaves the card to the phone's answer`() {
        for (state in ALL_STATES) {
            for (choice in WatchedCleanup.entries) {
                assertEquals(state, reduce(state, SettingsIntent.ChooseWatched(choice)).state)
            }
            for (on in listOf(true, false)) {
                assertEquals(state, reduce(state, SettingsIntent.SetClearUnwatched(on)).state)
            }
        }
    }

    @Test
    fun `a read subtitle choice shows in every state, and leaves the rest as it is`() {
        for (state in ALL_STATES) {
            val next = reduce(state, SettingsIntent.RetentionRead(SubtitleRetention.SIX_MONTHS))

            assertEquals(state.copy(retention = SubtitleRetention.SIX_MONTHS), next.state)
        }
    }

    @Test
    fun `the subtitle row opens its dialog once the choice is read`() {
        for (state in listOf(RETENTION_READ, CHOOSING_RETENTION)) {
            assertEquals(CHOOSING_RETENTION, reduce(state, SettingsIntent.OpenRetention).state)
        }
    }

    @Test
    fun `the subtitle row opens nothing before the choice is read`() {
        for (state in ALL_STATES.filter { it.retention == null }) {
            assertEquals(state, reduce(state, SettingsIntent.OpenRetention).state)
        }
    }

    @Test
    fun `closing the subtitle dialog keeps the choice`() {
        for (state in listOf(RETENTION_READ, CHOOSING_RETENTION)) {
            assertEquals(RETENTION_READ, reduce(state, SettingsIntent.CloseRetention).state)
        }
    }

    @Test
    fun `a subtitle choice closes the dialog and leaves the row to the phone's answer`() {
        val choice = SettingsIntent.ChooseRetention(SubtitleRetention.THREE_MONTHS)
        for (state in listOf(RETENTION_READ, CHOOSING_RETENTION)) {
            assertEquals(RETENTION_READ, reduce(state, choice).state)
        }
    }

    @Test
    fun `the subtitle dialog and the storage limit's dialog close apart`() {
        val both = CHOOSING_RETENTION.copy(choosing = true)

        assertEquals(CHOOSING_RETENTION, reduce(both, SettingsIntent.CloseLimit).state)
        assertEquals(
            both.copy(choosingRetention = false),
            reduce(both, SettingsIntent.CloseRetention).state,
        )
    }

    @Test
    fun `no intent has an effect`() {
        val intents =
            listOf(
                SettingsIntent.LimitRead(StorageLimit.GB_50),
                SettingsIntent.OpenLimit,
                SettingsIntent.CloseLimit,
                SettingsIntent.ChooseLimit(StorageLimit.GB_50),
                SettingsIntent.CleanupRead(CleanupSettings.DEFAULT),
                SettingsIntent.ChooseWatched(WatchedCleanup.RIGHT_AWAY),
                SettingsIntent.SetClearUnwatched(true),
                SettingsIntent.RetentionRead(SubtitleRetention.ONE_YEAR),
                SettingsIntent.OpenRetention,
                SettingsIntent.CloseRetention,
                SettingsIntent.ChooseRetention(SubtitleRetention.THREE_MONTHS),
            )
        for (state in ALL_STATES) {
            for (intent in intents) {
                assertTrue(reduce(state, intent).effects.isEmpty())
            }
        }
    }

    @Test
    fun `a picked file makes the rows busy, with no message`() {
        for (state in ALL_STATES) {
            for (intent in
                listOf(
                    SettingsIntent.ExportTo("content://a"),
                    SettingsIntent.ImportFrom("content://a"),
                )) {
                val next = reduce(state, intent)

                assertEquals(state.copy(dataBusy = true), next.state)
                assertEquals(emptyList(), next.effects)
            }
        }
    }

    @Test
    fun `a read file opens the dialog with its counts, and the rows stay busy`() {
        val next = reduce(BUSY, SettingsIntent.ImportAsked(COUNTS))

        assertEquals(ASKING, next.state)
        assertEquals(emptyList(), next.effects)
    }

    @Test
    fun `Import closes the dialog, and the rows stay busy until the import ends`() {
        val next = reduce(ASKING, SettingsIntent.ConfirmImport)

        assertEquals(BUSY, next.state)
        assertEquals(emptyList(), next.effects)
    }

    @Test
    fun `Cancel closes the dialog and frees the rows, with no message`() {
        val next = reduce(ASKING, SettingsIntent.CancelImport)

        assertEquals(CLEANUP_READ, next.state)
        assertEquals(emptyList(), next.effects)
    }

    @Test
    fun `every end frees the rows, closes the dialog and shows its message once`() {
        for (state in ALL_STATES) {
            for (message in DataMessage.entries) {
                val next = reduce(state, SettingsIntent.DataEnded(message))

                assertEquals(state.copy(dataBusy = false, confirm = null), next.state)
                assertEquals(listOf(SettingsEffect.ShowData(message)), next.effects)
            }
        }
    }

    @Test
    fun `a run outside the screen makes the rows busy, with no message`() {
        for (state in ALL_STATES) {
            val next = reduce(state, SettingsIntent.DataRunning(true))

            assertEquals(state.copy(dataBusy = true), next.state)
            assertEquals(emptyList(), next.effects)
        }
    }

    @Test
    fun `a run outside the screen that no longer runs frees the rows, unless the dialog asks`() {
        for (state in ALL_STATES) {
            val next = reduce(state, SettingsIntent.DataRunning(false))

            assertEquals(state.copy(dataBusy = state.confirm != null), next.state)
            assertEquals(emptyList(), next.effects)
        }
        assertEquals(ASKING, reduce(ASKING, SettingsIntent.DataRunning(false)).state)
    }

    @Test
    fun `the settings' intents show no message`() {
        val intents =
            listOf(
                SettingsIntent.LimitRead(StorageLimit.GB_20),
                SettingsIntent.OpenLimit,
                SettingsIntent.CloseLimit,
                SettingsIntent.ChooseLimit(StorageLimit.GB_5),
                SettingsIntent.CleanupRead(CleanupSettings.DEFAULT),
                SettingsIntent.ChooseWatched(WatchedCleanup.NEVER),
                SettingsIntent.SetClearUnwatched(true),
                SettingsIntent.RetentionRead(SubtitleRetention.ONE_YEAR),
                SettingsIntent.OpenRetention,
                SettingsIntent.CloseRetention,
                SettingsIntent.ChooseRetention(SubtitleRetention.THREE_MONTHS),
            )
        for (state in ALL_STATES) {
            for (intent in intents) {
                assertEquals(emptyList(), reduce(state, intent).effects)
            }
        }
    }

    @Test
    fun `the debug info's dialog opens only once the info is read`() {
        for (state in ALL_STATES) {
            assertEquals(state, reduce(state, SettingsIntent.OpenDebugInfo).state)
            assertEquals(emptyList(), reduce(state, SettingsIntent.OpenDebugInfo).effects)
            val next = reduce(state, SettingsIntent.DebugInfoRead(INFO))
            assertEquals(state.copy(debugInfo = INFO), next.state)
            assertEquals(emptyList(), next.effects)
        }
    }

    @Test
    fun `a copy closes the debug info's dialog and shows its message, if any`() {
        for (message in CopyMessage.entries) {
            val next = reduce(SHOWING_INFO, SettingsIntent.DebugInfoCopied(message))

            assertEquals(RETENTION_READ, next.state)
            assertEquals(listOf(SettingsEffect.ShowCopy(message)), next.effects)
        }
        val next = reduce(SHOWING_INFO, SettingsIntent.DebugInfoCopied(message = null))
        assertEquals(RETENTION_READ, next.state)
        assertEquals(emptyList(), next.effects)
    }

    @Test
    fun `cancelling closes the debug info's dialog and copies nothing`() {
        val next = reduce(SHOWING_INFO, SettingsIntent.CloseDebugInfo)

        assertEquals(RETENTION_READ, next.state)
        assertEquals(emptyList(), next.effects)
    }

    @Test
    fun `the suggested name holds the date`() {
        assertEquals("dewfall-data-2026-12-08.json", exportFileName(LocalDate.of(2026, 12, 8)))
        assertEquals("dewfall-data-2027-01-31.json", exportFileName(LocalDate.of(2027, 1, 31)))
    }
}
