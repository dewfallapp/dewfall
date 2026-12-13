package io.github.dewfallapp.feature.settings.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.Wallpapers
import com.android.tools.screenshot.PreviewTest

@PreviewTest
@Preview(name = "Light")
@Preview(
    name = "Dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL,
)
@Preview(name = "LargeFont", fontScale = 2f)
@Preview(
    name = "LargeFontDark",
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL,
    fontScale = 2f,
)
@Composable
private fun SubtitlesCardScreenshot() = SubtitlesCardPreview()

@PreviewTest
@Preview(name = "DynamicLight", wallpaper = Wallpapers.BLUE_DOMINATED_EXAMPLE)
@Preview(
    name = "DynamicDark",
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL,
    wallpaper = Wallpapers.BLUE_DOMINATED_EXAMPLE,
)
@Composable
private fun SubtitlesCardDynamicScreenshot() = SubtitlesCardDynamicPreview()

@PreviewTest
@Preview(name = "Light")
@Preview(name = "LargeFont", fontScale = 2f)
@Composable
private fun SubtitlesCardForeverScreenshot() = SubtitlesCardForeverPreview()

@PreviewTest
@Preview(name = "Light")
@Preview(name = "LargeFont", fontScale = 2f)
@Composable
private fun SubtitlesCardNotReadYetScreenshot() = SubtitlesCardNotReadYetPreview()

@PreviewTest
@Preview(name = "Light")
@Preview(
    name = "Dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL,
)
@Preview(name = "LargeFont", fontScale = 2f)
@Composable
private fun RetentionDialogScreenshot() = RetentionDialogPreview()

@PreviewTest
@Preview(name = "DynamicLight", wallpaper = Wallpapers.BLUE_DOMINATED_EXAMPLE)
@Preview(
    name = "DynamicDark",
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL,
    wallpaper = Wallpapers.BLUE_DOMINATED_EXAMPLE,
)
@Composable
private fun RetentionDialogDynamicScreenshot() = RetentionDialogDynamicPreview()
