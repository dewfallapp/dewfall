package io.github.dewfallapp.feature.subtitlesearch.ui

import io.github.dewfallapp.core.data.connection.ConnectionState
import io.github.dewfallapp.core.data.connection.PhoneConnection
import io.github.dewfallapp.core.data.download.IncompleteReason
import io.github.dewfallapp.core.data.download.PlayableDownload
import io.github.dewfallapp.core.data.download.PlayableDownloads
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.SubtitleMoment
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchEffect
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchEffect.OpenText
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchEffect.OpenVideo
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchIntent.MomentTapped
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchIntent.OpenedElsewhere
import io.github.dewfallapp.feature.subtitlesearch.logic.TappedMoment
import java.io.File
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

private val VIDEO = VideoId("aqz-KE-bpKQ")

private fun tap(lineId: Long) =
    TappedMoment(
        VIDEO,
        SubtitleMoment(lineId, lineId.seconds, (lineId + 2).seconds, "the light", listOf(4..8)),
    )

/** The connection at a tap, or a throw while it is null. */
internal class FakeTapConnection(var state: ConnectionState? = ConnectionState.CONFIRMED) :
    PhoneConnection {
    override fun current(): ConnectionState =
        state ?: throw SecurityException("The system refused the call")

    override fun changes(): Flow<ConnectionState> = error("The search reads it at the tap")
}

/** What a tapped moment opens, by the connection and the files at the tap. */
@OptIn(ExperimentalCoroutinesApi::class)
class TappedMomentViewModelTest {
    private val connection = FakeTapConnection()
    private val asked = mutableListOf<VideoId>()
    private var files: suspend () -> PlayableDownload = { PlayableDownload.NotDownloaded }
    private val logLines = mutableListOf<String>()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val viewModel by lazy {
        SubtitleSearchViewModel(
            subtitles = FakeSubtitleSearch(),
            downloads = FakeDownloads(),
            keptVideos = FakeKept(),
            connection = connection,
            playableDownloads =
                PlayableDownloads { videoId ->
                    asked += videoId
                    files()
                },
            logger = Logger(LogWriter { _, _, text -> logLines += text }, LogLevel.DEBUG),
        )
    }

    private fun effects(): List<SubtitleSearchEffect> =
        viewModel.pendingEffects.value.map { it.effect }

    /** Taps the moment of [lineId], checks that it ended in [expected] alone, and handles it. */
    private fun tapOpens(lineId: Long, expected: SubtitleSearchEffect) {
        viewModel.dispatch(MomentTapped(tap(lineId)))
        assertNull(viewModel.state.value.tapped, "The tap stays pending")
        assertEquals(listOf(expected), effects())
        viewModel.effectHandled(viewModel.pendingEffects.value.single().id)
        assertEquals(emptyList(), logLines, "A tap logs nothing")
    }

    @Test
    fun `with confirmed internet access the video opens, and no file is checked`() {
        tapOpens(5, OpenVideo(VIDEO, 5.seconds))
        assertEquals(emptyList(), asked)
    }

    @Test
    fun `without it the files decide`() {
        val answers =
            mapOf(
                PlayableDownload.Combined(File("a")) to true,
                PlayableDownload.Separate(File("a"), File("b")) to true,
                PlayableDownload.NotDownloaded to false,
                PlayableDownload.Incomplete(IncompleteReason.MISSING) to false,
                PlayableDownload.Incomplete(IncompleteReason.SIZE) to false,
                PlayableDownload.Unreadable to false,
            )
        for (state in listOf(ConnectionState.NONE, ConnectionState.UNCONFIRMED)) {
            connection.state = state
            for ((answer, plays) in answers) {
                files = { answer }
                tapOpens(5, if (plays) OpenVideo(VIDEO, 5.seconds) else OpenText(tap(5)))
            }
        }
        assertEquals(List(answers.size * 2) { VIDEO }, asked)
    }

    @Test
    fun `a connection that can't be read asks the files, and the next tap works`() {
        connection.state = null
        tapOpens(5, OpenText(tap(5)))
        files = { PlayableDownload.Combined(File("a")) }
        tapOpens(6, OpenVideo(VIDEO, 6.seconds))
    }

    @Test
    fun `a file check that throws opens the text, and the next tap works`() {
        connection.state = ConnectionState.NONE
        files = { throw IOException("disk I/O error") }
        tapOpens(5, OpenText(tap(5)))
        files = { PlayableDownload.NotDownloaded }
        tapOpens(6, OpenText(tap(6)))
    }

    @Test
    fun `a file check cancelled from inside opens the text, and the next tap works`() {
        connection.state = ConnectionState.NONE
        files = { throw CancellationException("The check gave up") }
        tapOpens(5, OpenText(tap(5)))
        files = { PlayableDownload.NotDownloaded }
        tapOpens(6, OpenText(tap(6)))
    }

    @Test
    fun `a second tap during the check starts no check and opens nothing`() {
        connection.state = ConnectionState.NONE
        val gate = CompletableDeferred<PlayableDownload>()
        files = { gate.await() }

        viewModel.dispatch(MomentTapped(tap(5)))
        viewModel.dispatch(MomentTapped(tap(6)))
        assertEquals(emptyList(), effects())
        gate.complete(PlayableDownload.NotDownloaded)

        assertEquals(listOf(VIDEO), asked)
        assertEquals(listOf<SubtitleSearchEffect>(OpenText(tap(5))), effects())
    }

    @Test
    fun `opening something else drops the tap, and a new tap gets its own check`() {
        connection.state = ConnectionState.NONE
        val gate = CompletableDeferred<PlayableDownload>()
        files = { gate.await() }
        viewModel.dispatch(MomentTapped(tap(5)))

        viewModel.dispatch(OpenedElsewhere)
        gate.complete(PlayableDownload.NotDownloaded)
        assertNull(viewModel.state.value.tapped)
        assertEquals(emptyList(), effects())

        tapOpens(6, OpenText(tap(6)))
        assertEquals(2, asked.size)
    }
}
