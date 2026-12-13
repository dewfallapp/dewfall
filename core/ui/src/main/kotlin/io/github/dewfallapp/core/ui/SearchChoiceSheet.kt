package io.github.dewfallapp.core.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.dewfallapp.core.designsystem.R as DesignR
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.designsystem.theme.DewfallTheme
import kotlinx.coroutines.launch

/**
 * The "Choosing a search" sheet, which the search button of the inbox, the Channels screen and the
 * Downloads screen opens, as the design's SearchA-sheet frame shows. Choosing a row hides the
 * sheet, then, only once the hide finishes, calls [onSearchYouTube] or [onSearchSubtitles] and then
 * [onDismiss]. A hide that doesn't finish, because of a drag, the sheet leaving the screen or a
 * configuration change, calls neither. The back gesture, a tap outside and a drag down call only
 * [onDismiss]. See openspec/changes/search-subtitles-screen/specs/transcript-search/spec.md.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchChoiceSheet(
    onDismiss: () -> Unit,
    onSearchYouTube: () -> Unit,
    onSearchSubtitles: () -> Unit,
) {
    // It opens all the way, with no half-open step, because the sheet is short.
    val sheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    val scope = rememberCoroutineScope()
    // The sheet slides away before the search opens, so the search doesn't open under it. A hide
    // that doesn't finish opens nothing: it is cancelled when the sheet leaves the screen, such as
    // when an incoming destination replaces it, or when a drag takes the sheet over.
    val choose: (() -> Unit) -> Unit = { open ->
        scope
            .launch { sheetState.hide() }
            .invokeOnCompletion { cause ->
                if (cause == null) {
                    open()
                    onDismiss()
                }
            }
    }
    val shape = sheetShape()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = shape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        // SheetBody draws the drag handle and takes the insets itself, inside its border.
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0) },
    ) {
        SheetBody(
            shape = shape,
            onSearchYouTube = { choose(onSearchYouTube) },
            onSearchSubtitles = { choose(onSearchSubtitles) },
        )
    }
}

/**
 * The sheet's drag handle and choices, inside the 1 dp outline-variant border that the design
 * system's level 3 gives sheets. The border sits here and not on ModalBottomSheet's modifier,
 * because Material 3 places that modifier before the sheet slides up, so a border there draws at
 * the top of the screen. The insets go inside the border, so it reaches the bottom of the screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SheetBody(shape: Shape, onSearchYouTube: () -> Unit, onSearchSubtitles: () -> Unit) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .windowInsetsPadding(BottomSheetDefaults.modalWindowInsets),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outline)
        SearchChoices(onSearchYouTube = onSearchYouTube, onSearchSubtitles = onSearchSubtitles)
    }
}

/**
 * A choice row's top and bottom padding, from the design's ListItem, which no spacing token has.
 */
private val RowVerticalPadding = 12.dp

/** The design system's level 3 for bottom sheets: shape-large at the top, square at the bottom. */
@Composable
private fun sheetShape(): Shape =
    MaterialTheme.shapes.large.copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp))

/** The sheet's title and its two choices. */
@Composable
private fun SearchChoices(onSearchYouTube: () -> Unit, onSearchSubtitles: () -> Unit) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .padding(
                    start = DewfallSpacing.sm,
                    end = DewfallSpacing.sm,
                    bottom = DewfallSpacing.xl,
                ),
        verticalArrangement = Arrangement.spacedBy(DewfallSpacing.xs),
    ) {
        Text(
            text = stringResource(R.string.core_ui_search_choice_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier =
                Modifier.padding(
                        start = DewfallSpacing.md,
                        end = DewfallSpacing.md,
                        bottom = DewfallSpacing.sm,
                    )
                    .semantics {
                        heading()
                    },
        )
        SearchChoice(
            glyph = DesignR.drawable.ic_search,
            title = R.string.core_ui_search_youtube,
            line = R.string.core_ui_search_youtube_line,
            onClick = onSearchYouTube,
        )
        SearchChoice(
            glyph = DesignR.drawable.ic_subtitles,
            title = R.string.core_ui_search_subtitles,
            line = R.string.core_ui_search_subtitles_line,
            onClick = onSearchSubtitles,
        )
    }
}

/**
 * One choice: its glyph in a tonal circle, its title and line, and a chevron. The whole row is one
 * clickable item, so a screen reader hears the title and the line together. The glyphs sit next to
 * their words, so they have no content description of their own.
 */
@Composable
private fun SearchChoice(
    @DrawableRes glyph: Int,
    @StringRes title: Int,
    @StringRes line: Int,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .clickable(onClick = onClick)
                .padding(
                    start = DewfallSpacing.md,
                    top = RowVerticalPadding,
                    end = DewfallSpacing.sm,
                    bottom = RowVerticalPadding,
                ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DewfallSpacing.md),
    ) {
        Box(
            modifier =
                Modifier.size(40.dp)
                    .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(glyph),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(line),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            painter = painterResource(DesignR.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The sheet's body on a surface drawn like the sheet, for previews: ModalBottomSheet draws in a
 * window of its own, which previews and screenshot tests can't render.
 */
@Composable
private fun SheetPreview(dynamicColor: Boolean) {
    DewfallTheme(dynamicColor = dynamicColor) {
        val shape = sheetShape()
        Surface(
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.fillMaxWidth(),
        ) {
            SheetBody(shape = shape, onSearchYouTube = {}, onSearchSubtitles = {})
        }
    }
}

/** The sheet with Dewfall's own colors. The @PreviewTest wrappers in src/screenshotTest use it. */
@Composable
internal fun SearchChoiceSheetPreview() {
    SheetPreview(dynamicColor = false)
}

/** The sheet with the wallpaper's colors. */
@Composable
internal fun SearchChoiceSheetDynamicPreview() {
    SheetPreview(dynamicColor = true)
}
