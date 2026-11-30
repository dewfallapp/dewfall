package io.github.dewfallapp.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing

/** A badge's height at the default font size. It grows with the font size, so no word is cut. */
private val BadgeMinHeight = 16.dp

/** The glyph's size, and its gap to the word, from the Badge component's anatomy. */
private val BadgeGlyphSize = 14.dp
private val BadgeGlyphGap = 2.dp

/**
 * The design system's Badge: a small mark of one or two words, [text], with an optional [icon]
 * before it, that sits in a video's meta line, such as "Kept". It isn't a button. The glyph sits
 * next to its word, so it has no content description, and screen readers read only the word. See
 * the Badge component's README in docs/design/. Material 3's Badge is for counts, which Dewfall
 * doesn't show, so this doesn't use it.
 */
@Composable
fun MetaBadge(text: String, icon: Painter?, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            modifier =
                Modifier.heightIn(min = BadgeMinHeight).padding(horizontal = DewfallSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(BadgeGlyphGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    painter = icon,
                    // The word next to it names the badge.
                    contentDescription = null,
                    modifier = Modifier.size(BadgeGlyphSize),
                )
            }
            Text(text = text, style = MaterialTheme.typography.labelSmall)
        }
    }
}
