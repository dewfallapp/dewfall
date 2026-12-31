package io.github.dewfallapp.feature.licenses.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import dagger.hilt.android.lifecycle.withCreationCallback
import io.github.dewfallapp.core.ui.HandleEffects
import io.github.dewfallapp.feature.licenses.logic.LicensesEffect
import io.github.dewfallapp.feature.licenses.logic.LicensesIntent

/**
 * The open-source licenses, with their ViewModel: the list of everything the app ships when [id] is
 * null, or the project with [id]. [onOpen] runs with a project's ID when the user taps its row.
 * [onOpenLink] opens an address outside Dewfall when the user taps a link, and says whether an app
 * could. [onBack] runs for the back arrow. See the open-source-licenses spec in openspec/.
 */
@Composable
fun Licenses(
    id: String?,
    onOpen: (id: String) -> Unit,
    onOpenLink: (address: String) -> Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = licensesViewModel(id)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pendingEffects by viewModel.pendingEffects.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current
    HandleEffects(pendingEffects, viewModel::effectHandled) { effect ->
        when (effect) {
            LicensesEffect.ShowNoApp -> {
                snackbarHostState.showSnackbar(resources.getString(R.string.licenses_no_app))
            }
        }
    }
    LicensesScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        actions =
            LicensesActions(
                onOpen = onOpen,
                onOpenLink = { address ->
                    if (!onOpenLink(address)) viewModel.dispatch(LicensesIntent.LinkNotOpened)
                },
                onTryAgain = { viewModel.dispatch(LicensesIntent.TryAgain) },
                onBack = onBack,
            ),
        modifier = modifier,
    )
}

/**
 * The ViewModel for [id], from the current ViewModelStoreOwner, the screen's entry on the app's
 * back stack. Its default creation extras lead to the activity's factory, which Hilt provides.
 */
@Composable
private fun licensesViewModel(id: String?): LicensesViewModel {
    val owner = checkNotNull(LocalViewModelStoreOwner.current) { "No ViewModelStoreOwner" }
    val defaults =
        (owner as? HasDefaultViewModelProviderFactory)?.defaultViewModelCreationExtras
            ?: CreationExtras.Empty
    return viewModel(
        viewModelStoreOwner = owner,
        extras =
            defaults.withCreationCallback<LicensesViewModel.Factory> { factory ->
                factory.create(id)
            },
    )
}
