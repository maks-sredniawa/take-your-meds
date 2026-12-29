package app.takeyourmeds.ui

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner

/**
 * The `CreationExtras` a ViewModel factory needs inside a navigation entry.
 *
 * Nav3 hands every back-stack entry its own `ViewModelStoreOwner` (see `appEntryDecorators` in
 * `Navigation.kt`) — that is what makes a ViewModel die with the screen that owns it. Its default
 * extras carry what `createSavedStateHandle()` needs, but unlike an Activity's not `APPLICATION_KEY`,
 * which every factory here reads to reach `AppContainer`. Without it the cast in the initializer
 * throws the moment the screen opens, so this adds it to the entry's own.
 *
 * So a screen inside a navigation entry passes this: `viewModel(factory = …, extras = …)`.
 * Composables outside `NavDisplay` resolve to the Activity and need nothing.
 */
@Composable
fun appViewModelExtras(): CreationExtras {
    val application = LocalContext.current.applicationContext as Application
    val owner = LocalViewModelStoreOwner.current as HasDefaultViewModelProviderFactory
    // Kotlin note: `remember(key)` is useMemo — rebuild only if a key changes, which in practice is
    // never, so the extras are allocated once per screen.
    return remember(application, owner) {
        MutableCreationExtras(owner.defaultViewModelCreationExtras).apply { set(APPLICATION_KEY, application) }
    }
}
