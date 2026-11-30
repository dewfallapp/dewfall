package io.github.dewfallapp.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.github.dewfallapp.core.designsystem.R as DesignR
import io.github.dewfallapp.core.designsystem.component.MetaBadge

/**
 * The design system's "Kept" badge, the keep glyph and the word, for the meta line of a video the
 * user keeps, such as VideoRowItem's badges. Screen readers read "Kept" with the row's text. See
 * openspec/specs/downloads/spec.md.
 */
@Composable
fun KeptBadge(modifier: Modifier = Modifier) {
    MetaBadge(
        text = stringResource(R.string.core_ui_kept),
        icon = painterResource(DesignR.drawable.ic_keep),
        modifier = modifier,
    )
}
