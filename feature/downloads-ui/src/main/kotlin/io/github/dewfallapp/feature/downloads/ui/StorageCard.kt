package io.github.dewfallapp.feature.downloads.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.dewfallapp.core.designsystem.R as DesignR
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.ui.fileSizeText
import io.github.dewfallapp.feature.downloads.logic.BytesInUse

/** The bar's height, as the design system's StorageMeter notes have it. */
private val BarHeight = 6.dp

/**
 * The "Offline storage" card at the top of the Downloads screen, after the design system's
 * StorageMeter notes and the "Downloads" frame: its heading at the start and the space that
 * downloads take against the [limit] at the end, such as "3.6 GB / 10 GB", and a bar of the part in
 * use under them, full above the limit. Before the limit is read it shows the space alone with no
 * bar, and when the space can't be read, or before its first read, the heading alone, so the list
 * under it doesn't move when the amount comes. When [limitReached], at or above the limit or below
 * it while the app's own downloads wait for space, it adds the `pause_circle` glyph and that new
 * videos won't download overnight, and "Raise limit", which runs [onRaiseLimit].
 *
 * The amount goes under the heading when the two don't fit on one line. A screen reader reads the
 * card as one item. Once the limit is read, the item's description says the heading, the amount as
 * "3.6 GB of 10 GB used" instead of the slash, and the message, and it replaces the words' own
 * semantics, because TalkBack reads a merged node's description and then the text of the nodes in
 * it, so it would say them twice and read the slash. The bar has no semantics of its own, because
 * the words say more, a departure from the StorageMeter notes' stateDescription that the
 * add-storage-limit change's design explains. "Raise limit" is a control of its own.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StorageCard(
    bytesInUse: BytesInUse,
    limit: StorageLimit?,
    limitReached: Boolean,
    onRaiseLimit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(DewfallSpacing.md),
    ) {
        val spoken = spokenCard(bytesInUse, limit, limitReached)
        Column(
            modifier = Modifier.cardWords(spoken),
            verticalArrangement = Arrangement.spacedBy(DewfallSpacing.sm),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.downloads_storage),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (bytesInUse is BytesInUse.Read) Amount(bytesInUse.bytes, limit)
            }
            if (bytesInUse is BytesInUse.Read && limit != null) Bar(bytesInUse.bytes, limit)
            if (limitReached) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(DewfallSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(DesignR.drawable.ic_pause_circle),
                        // The words next to it say that downloads wait.
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.downloads_limit_reached),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (limitReached) {
            TextButton(
                onClick = onRaiseLimit,
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(text = stringResource(R.string.downloads_raise_limit))
            }
        }
    }
}

/**
 * The semantics of the card's words: one item, merged, and once [spoken] is known, that description
 * alone, in place of the words' own semantics. The merging boundary keeps the item one focus stop,
 * as in ChannelResultRow.
 */
private fun Modifier.cardWords(spoken: String?): Modifier =
    if (spoken != null) {
        semantics(mergeDescendants = true) {}.clearAndSetSemantics { contentDescription = spoken }
    } else {
        semantics(mergeDescendants = true) {}
    }

/**
 * What a screen reader says for the card once the space and the [limit] are read: the heading, the
 * space "of" the limit "used", and the message when [limitReached]. Null before, when the card's
 * text says it all.
 */
@Composable
private fun spokenCard(
    bytesInUse: BytesInUse,
    limit: StorageLimit?,
    limitReached: Boolean,
): String? {
    if (bytesInUse !is BytesInUse.Read || limit == null) return null
    val heading = stringResource(R.string.downloads_storage)
    val amount =
        stringResource(
            R.string.downloads_storage_spoken,
            fileSizeText(bytesInUse.bytes),
            fileSizeText(limit.bytes),
        )
    return if (limitReached) {
        val message = stringResource(R.string.downloads_limit_reached)
        stringResource(R.string.downloads_storage_card_full, heading, amount, message)
    } else {
        stringResource(R.string.downloads_storage_card, heading, amount)
    }
}

/** The space that downloads take, against the [limit] once it is read. */
@Composable
private fun Amount(bytes: Long, limit: StorageLimit?) {
    val used = fileSizeText(bytes)
    Text(
        text =
            if (limit == null) {
                used
            } else {
                stringResource(R.string.downloads_storage_of, used, fileSizeText(limit.bytes))
            },
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

/** The bar of the part of [limit] in use, full at and above it, with no gap and no stop dot. */
@Composable
private fun Bar(bytes: Long, limit: StorageLimit) {
    val fraction = (bytes.toDouble() / limit.bytes).coerceIn(0.0, 1.0).toFloat()
    LinearProgressIndicator(
        progress = { fraction },
        modifier = Modifier.fillMaxWidth().height(BarHeight).clearAndSetSemantics {},
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        strokeCap = StrokeCap.Round,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}
