package io.github.dewfallapp.feature.downloads.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.designsystem.theme.DewfallTheme
import io.github.dewfallapp.core.model.SpaceRoom
import io.github.dewfallapp.core.model.SpaceWait
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.feature.downloads.logic.BytesInUse
import io.github.dewfallapp.feature.downloads.logic.DownloadsState
import io.github.dewfallapp.feature.downloads.logic.limitReached

// Previews of the storage card on its own, which the @PreviewTest wrappers in src/screenshotTest
// render as screenshot tests, as DownloadsPreviews.kt says.

/** 3.6 GB, as in the "Downloads" frame. */
private const val PREVIEW_BYTES = 3_600_000_000L

/** 11.2 GB, above a 10 GB limit. */
private const val ABOVE_LIMIT_BYTES = 11_200_000_000L

/** 9.6 GB, below a 10 GB limit, where the next video doesn't fit. */
private const val NEAR_LIMIT_BYTES = 9_600_000_000L

/**
 * The storage card below the limit, at it, above it, below it while the app's own downloads wait
 * for space, before the limit is read, with zero, with the space unreadable and before its first
 * read, one under the other.
 */
@Composable
private fun StorageCards(dynamicColor: Boolean) {
    DewfallTheme(dynamicColor = dynamicColor) {
        Surface {
            Column(
                modifier = Modifier.padding(DewfallSpacing.margin),
                verticalArrangement = Arrangement.spacedBy(DewfallSpacing.sm),
            ) {
                Card(BytesInUse.Read(PREVIEW_BYTES), StorageLimit.GB_10)
                Card(BytesInUse.Read(StorageLimit.GB_10.bytes), StorageLimit.GB_10)
                Card(BytesInUse.Read(ABOVE_LIMIT_BYTES), StorageLimit.GB_10)
                Card(
                    BytesInUse.Read(NEAR_LIMIT_BYTES),
                    StorageLimit.GB_10,
                    SpaceWait(videos = 3, SpaceRoom.BelowLimit(StorageLimit.GB_10)),
                )
                Card(BytesInUse.Read(PREVIEW_BYTES), limit = null)
                Card(BytesInUse.Read(0), StorageLimit.GB_10)
                Card(BytesInUse.Unreadable, StorageLimit.GB_10)
                Card(BytesInUse.Reading, limit = null)
            }
        }
    }
}

@Composable
private fun Card(bytesInUse: BytesInUse, limit: StorageLimit?, spaceWait: SpaceWait? = null) {
    StorageCard(
        bytesInUse = bytesInUse,
        limit = limit,
        limitReached =
            DownloadsState(bytesInUse = bytesInUse, limit = limit, spaceWait = spaceWait)
                .limitReached,
        onRaiseLimit = {},
    )
}

@Composable
internal fun StorageCardPreview() {
    StorageCards(dynamicColor = false)
}

@Composable
internal fun StorageCardDynamicPreview() {
    StorageCards(dynamicColor = true)
}
