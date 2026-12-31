package io.github.dewfallapp.feature.licenses.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.dewfallapp.core.designsystem.component.MessageSnackbar
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.designsystem.theme.DewfallTheme
import io.github.dewfallapp.core.model.LicenseId
import io.github.dewfallapp.core.model.LicenseLink
import io.github.dewfallapp.core.model.LicenseLinkKind
import io.github.dewfallapp.core.model.LicensedProject
import io.github.dewfallapp.core.model.ProjectLicense
import io.github.dewfallapp.feature.licenses.logic.LicensesState

// Previews of the licenses screens. The @PreviewTest wrappers in src/screenshotTest carry their
// @Preview annotations and render them as screenshot tests. They use Dewfall's own palette, so the
// images don't depend on a wallpaper, except the dynamic color previews, whose wrappers name a
// fixed one. See docs/testing.md#screenshot-tests.

@Composable
private fun ScreenPreview(state: LicensesState, dynamicColor: Boolean = false) {
    DewfallTheme(dynamicColor = dynamicColor) {
        LicensesScreen(
            state = state,
            snackbarHostState = remember { SnackbarHostState() },
            actions = LicensesActions(onOpen = {}, onOpenLink = {}, onTryAgain = {}, onBack = {}),
        )
    }
}

/** One project for each license, so every license's name shows, the longest one too. */
private val PROJECTS =
    LicensesState.Projects(
        listOf(
                "Dewfall" to LicenseId.GPL_3_0,
                "AndroidX" to LicenseId.APACHE_2_0,
                "desugar_jdk_libs" to LicenseId.GPL_2_0_CLASSPATH,
                "jsoup" to LicenseId.MIT,
                "Manrope" to LicenseId.OFL_1_1,
                "NewPipeExtractor" to LicenseId.GPL_3_0_OR_LATER,
                "Protocol Buffers" to LicenseId.BSD_3_CLAUSE,
                "Rhino" to LicenseId.MPL_2_0,
            )
            .map { (name, license) -> LicensedProject(name, name, license) },
    )

/** A project with everything that one can have. Its texts are made up. */
private val PROJECT =
    LicensesState.Project(
        ProjectLicense(
            project = LicensedProject("example", "Example", LicenseId.GPL_3_0_OR_LATER),
            copyright = listOf("Copyright 2015-2026 The Example Project Authors"),
            links =
                listOf(
                    LicenseLink(
                        LicenseLinkKind.SOURCE,
                        "https://example.org/a-long-address/that-goes-on/to-a-second-line/v1.8.1",
                        versionInDewfallsSource = true,
                    ),
                    LicenseLink(LicenseLinkKind.WEBSITE, "https://example.org"),
                ),
            texts =
                listOf(
                    listOf("This product includes software by others.", "  * A line of a list"),
                    listOf(
                        "                    EXAMPLE LICENSE\n                       Version 3",
                        "1. Everyone may copy this text,\nand its line breaks stay as they are.",
                    ),
                ),
        ),
    )

@Composable
internal fun LicensesListPreview() {
    ScreenPreview(PROJECTS)
}

@Composable
internal fun LicensesListDynamicPreview() {
    ScreenPreview(PROJECTS, dynamicColor = true)
}

@Composable
internal fun LicensesProjectPreview() {
    ScreenPreview(PROJECT)
}

@Composable
internal fun LicensesProjectDynamicPreview() {
    ScreenPreview(PROJECT, dynamicColor = true)
}

@Composable
internal fun LicensesFailedPreview() {
    ScreenPreview(LicensesState.Failed)
}

@Composable
internal fun LicensesFailedDynamicPreview() {
    ScreenPreview(LicensesState.Failed, dynamicColor = true)
}

/** The message after a tap on a link that no app opens, on its own. */
@Composable
internal fun LicensesNoAppPreview() {
    DewfallTheme(dynamicColor = false) {
        Surface {
            MessageSnackbar(
                message = stringResource(R.string.licenses_no_app),
                modifier = Modifier.padding(DewfallSpacing.sm),
            )
        }
    }
}
