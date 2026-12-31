package io.github.dewfallapp.feature.licenses.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.model.LicenseLink
import io.github.dewfallapp.core.model.LicenseLinkKind
import io.github.dewfallapp.core.model.ProjectLicense
import io.github.dewfallapp.core.ui.rowGroupShape

/**
 * One project: its name and its license's name, its copyright lines, its links, then its notices
 * and the full license, unchanged. Each paragraph is an item of its own, because the longest
 * license has 35,000 characters.
 */
@Composable
internal fun ProjectText(
    license: ProjectLicense,
    onOpenLink: (address: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding =
            PaddingValues(
                start = DewfallSpacing.margin,
                end = DewfallSpacing.margin,
                bottom = DewfallSpacing.md,
            ),
    ) {
        item { Heading(license) }
        links(license.links, onOpenLink)
        for (text in license.texts) {
            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = DewfallSpacing.md))
            }
            items(text) { paragraph ->
                Text(
                    text = paragraph,
                    style = MaterialTheme.typography.bodySmall,
                    modifier =
                        Modifier.padding(
                            horizontal = DewfallSpacing.sm,
                            vertical = DewfallSpacing.xs,
                        ),
                )
            }
        }
    }
}

/** The project's name, its license's name and its copyright lines. */
@Composable
private fun Heading(license: ProjectLicense) {
    Column(modifier = Modifier.padding(bottom = DewfallSpacing.md)) {
        Title(license.project.name)
        Text(
            text = stringResource(license.project.license.label),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = DewfallSpacing.sm),
        )
        for (line in license.copyright) {
            Text(
                text = line,
                style = MaterialTheme.typography.bodyMedium,
                modifier =
                    Modifier.padding(horizontal = DewfallSpacing.sm)
                        .padding(top = DewfallSpacing.sm),
            )
        }
    }
}

/** The [links] as one group of rows, each with its address, so it can be read before a tap. */
private fun LazyListScope.links(
    links: List<LicenseLink>,
    onOpenLink: (address: String) -> Unit,
) {
    items(links.size) { index ->
        val link = links[index]
        val exactVersion = stringResource(R.string.licenses_exact_version)
        val lines = buildList {
            add(link.address)
            if (link.versionInDewfallsSource) add(exactVersion)
        }
        LicenseRow(
            title =
                stringResource(
                    when (link.kind) {
                        LicenseLinkKind.SOURCE -> R.string.licenses_source
                        LicenseLinkKind.WEBSITE -> R.string.licenses_website
                    },
                ),
            lines = lines,
            clickLabel = stringResource(R.string.licenses_open_link),
            onClick = { onOpenLink(link.address) },
            modifier = Modifier.clip(rowGroupShape(index, links.size)),
        )
    }
}
