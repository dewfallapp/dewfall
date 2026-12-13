package io.github.dewfallapp.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import io.github.dewfallapp.core.designsystem.component.MetaBadge

/**
 * The design system's "CC" badge, for the meta line of a video whose subtitles are saved on the
 * phone, such as VideoRowItem's badges. It has no glyph. "CC" is an abbreviation, so screen readers
 * read "Searchable subtitles" in its place, with the row's text. It means the subtitles are saved:
 * Search subtitles covers them once the video is marked watched. See
 * openspec/changes/search-subtitles-screen/specs/transcript-search/spec.md.
 */
@Composable
fun SubtitlesBadge(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.core_ui_subtitles_badge_description)
    MetaBadge(
        text = stringResource(R.string.core_ui_subtitles_badge),
        icon = null,
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
    )
}
