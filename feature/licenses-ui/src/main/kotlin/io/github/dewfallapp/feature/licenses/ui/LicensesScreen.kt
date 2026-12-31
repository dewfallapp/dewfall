package io.github.dewfallapp.feature.licenses.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.dewfallapp.core.designsystem.R as DesignR
import io.github.dewfallapp.core.designsystem.component.Banner
import io.github.dewfallapp.core.designsystem.component.MessageSnackbar
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.designsystem.theme.ReadableWidth
import io.github.dewfallapp.core.model.LicenseId
import io.github.dewfallapp.core.model.LicensedProject
import io.github.dewfallapp.core.ui.rowGroupShape
import io.github.dewfallapp.feature.licenses.logic.LicensesState

/** The smallest height of a row, as on the Settings screen. */
private val RowHeight = 56.dp

/** The space above and below a row's words, as on the Settings screen. */
private val RowPadding = 12.dp

/** What the licenses screens report: see [Licenses]. */
internal class LicensesActions(
    val onOpen: (id: String) -> Unit,
    val onOpenLink: (address: String) -> Unit,
    val onTryAgain: () -> Unit,
    val onBack: () -> Unit,
)

/**
 * A licenses screen: the list of everything the app ships, or one project with its copyright lines,
 * links, notices and license. It is stateless: it shows [state], shows its messages in
 * [snackbarHostState], and reports taps through [actions].
 *
 * Its background fills the window behind the system bars. Its content sits in one centered column
 * at most ReadableWidth wide, inside the safe drawing area, so nothing is under the system bars,
 * the display cutout or the mini player, and it scrolls.
 */
@Composable
internal fun LicensesScreen(
    state: LicensesState,
    snackbarHostState: SnackbarHostState,
    actions: LicensesActions,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(modifier = Modifier.widthIn(max = ReadableWidth).fillMaxWidth()) {
                BackArrow(actions.onBack)
                when (state) {
                    LicensesState.Loading -> Unit
                    is LicensesState.Projects -> {
                        ProjectList(state.projects, actions.onOpen, Modifier.weight(1f))
                    }
                    is LicensesState.Project -> {
                        ProjectText(state.license, actions.onOpenLink, Modifier.weight(1f))
                    }
                    LicensesState.Failed -> Failure(actions.onTryAgain, Modifier.weight(1f))
                }
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = ReadableWidth),
                snackbar = { MessageSnackbar(it.visuals.message) },
            )
        }
    }
}

@Composable
private fun BackArrow(onBack: () -> Unit) {
    IconButton(
        onClick = onBack,
        modifier = Modifier.padding(horizontal = DewfallSpacing.xs),
    ) {
        Icon(
            painter = painterResource(DesignR.drawable.ic_arrow_back),
            contentDescription = stringResource(R.string.licenses_back),
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * A screen's title, a heading for screen readers. It scrolls with the content, so a long name at
 * the largest font never fills a small window for good.
 */
@Composable
internal fun Title(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineSmall,
        modifier =
            modifier
                .padding(horizontal = DewfallSpacing.sm, vertical = DewfallSpacing.sm)
                .semantics {
                    heading()
                },
    )
}

/** The title and one row for each of [projects], as one group. */
@Composable
private fun ProjectList(
    projects: List<LicensedProject>,
    onOpen: (id: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding =
            PaddingValues(
                start = DewfallSpacing.margin,
                end = DewfallSpacing.margin,
                bottom = DewfallSpacing.md,
            ),
    ) {
        item { Title(stringResource(R.string.licenses_title)) }
        itemsIndexed(projects, key = { _, project -> project.id }) { index, project ->
            LicenseRow(
                title = project.name,
                lines = listOf(stringResource(project.license.label)),
                clickLabel = stringResource(R.string.licenses_open),
                onClick = { onOpen(project.id) },
                chevron = true,
                modifier = Modifier.clip(rowGroupShape(index, projects.size)),
            )
        }
    }
}

/**
 * A row with [title] and [lines] under it, which a screen reader reads as one item that can be
 * activated. The [chevron] shows what [clickLabel] says, so screen readers skip it, as on the
 * Settings screen.
 */
@Composable
internal fun LicenseRow(
    title: String,
    lines: List<String>,
    clickLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    chevron: Boolean = false,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .clickable(role = Role.Button, onClickLabel = clickLabel, onClick = onClick)
                .heightIn(min = RowHeight)
                .padding(horizontal = DewfallSpacing.md, vertical = RowPadding),
        horizontalArrangement = Arrangement.spacedBy(DewfallSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            for (line in lines) {
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (chevron) {
            Icon(
                painter = painterResource(DesignR.drawable.ic_chevron_right),
                contentDescription = clickLabel,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

/** What shows when the app's own files couldn't be read. */
@Composable
private fun Failure(onTryAgain: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DewfallSpacing.margin),
        verticalArrangement = Arrangement.spacedBy(DewfallSpacing.md),
    ) {
        Title(stringResource(R.string.licenses_title))
        Banner(
            message = stringResource(R.string.licenses_failed),
            glyph = painterResource(DesignR.drawable.ic_error),
            glyphDescription = stringResource(R.string.licenses_failed_icon),
            glyphTint = MaterialTheme.colorScheme.error,
        )
        FilledTonalButton(onClick = onTryAgain) {
            Text(text = stringResource(R.string.licenses_try_again))
        }
    }
}

/** The license's own name. */
@get:StringRes
internal val LicenseId.label: Int
    get() =
        when (this) {
            LicenseId.APACHE_2_0 -> R.string.licenses_apache_2_0
            LicenseId.BSD_3_CLAUSE -> R.string.licenses_bsd_3_clause
            LicenseId.GPL_2_0_CLASSPATH -> R.string.licenses_gpl_2_0_classpath
            LicenseId.GPL_3_0 -> R.string.licenses_gpl_3_0
            LicenseId.GPL_3_0_OR_LATER -> R.string.licenses_gpl_3_0_or_later
            LicenseId.MIT -> R.string.licenses_mit
            LicenseId.MPL_2_0 -> R.string.licenses_mpl_2_0
            LicenseId.OFL_1_1 -> R.string.licenses_ofl_1_1
        }
