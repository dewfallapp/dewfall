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
@Preview(name = "LargeFont", fontScale = 2f, heightDp = 1200)
@Composable
private fun DebugInfoNothingScreenshot() = DebugInfoNothingPreview()

@PreviewTest
@Preview(name = "Light")
@Preview(
    name = "Dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL,
)
@Preview(name = "LargeFont", fontScale = 2f, heightDp = 1800)
@Composable
private fun DebugInfoRecordedScreenshot() = DebugInfoRecordedPreview()

@PreviewTest
@Preview(name = "DynamicLight", wallpaper = Wallpapers.BLUE_DOMINATED_EXAMPLE)
@Preview(
    name = "DynamicDark",
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL,
    wallpaper = Wallpapers.BLUE_DOMINATED_EXAMPLE,
)
@Composable
private fun DebugInfoRecordedDynamicScreenshot() = DebugInfoRecordedDynamicPreview()

@PreviewTest
@Preview(name = "Landscape", widthDp = 640, heightDp = 360)
@Preview(name = "LargeFont", fontScale = 2f, widthDp = 360, heightDp = 640)
@Composable
private fun DebugInfoLongCrashScreenshot() = DebugInfoLongCrashPreview()
