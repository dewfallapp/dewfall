package io.github.dewfallapp.core.designsystem.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing

/** The space between a message's words and its edges, as Material's snackbar has it. */
private val MessagePadding = 14.dp

/** The shadow under a message, Material's snackbar elevation. */
private val MessageElevation = 6.dp

/**
 * A message as a screen's SnackbarHost shows it: Material's snackbar shape, colors and shadow,
 * around words that wrap to as many lines as they need. Material's own Snackbar keeps two lines at
 * a fixed height, which cuts the second line at the largest font.
 */
@Composable
fun MessageSnackbar(message: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.padding(DewfallSpacing.sm),
        shape = SnackbarDefaults.shape,
        color = SnackbarDefaults.color,
        contentColor = SnackbarDefaults.contentColor,
        shadowElevation = MessageElevation,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            modifier =
                Modifier.fillMaxWidth()
                    .padding(horizontal = DewfallSpacing.md, vertical = MessagePadding),
        )
    }
}
