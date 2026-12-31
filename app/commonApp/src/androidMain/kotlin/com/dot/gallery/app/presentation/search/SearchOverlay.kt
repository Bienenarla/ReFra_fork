/*
 * SPDX-FileCopyrightText: 2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.app.presentation.search

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavBackStackEntry
import com.dot.gallery.app.presentation.settings.SettingsSearch
import com.dot.gallery.core.LocalMediaLayer
import com.dot.gallery.core.LocalMediaSelector
import com.dot.gallery.core.MediaLayer
import com.dot.gallery.core.MediaSelector
import com.dot.gallery.core.MediaSelectorImpl
import com.dot.gallery.core.presentation.util.Screen
import com.dot.gallery.domain.model.MediaState
import com.dot.gallery.domain.model.UriMedia
import com.dot.gallery.feature.help.ui.HelpSearchScope
import com.dot.gallery.feature.search.SearchScope
import kotlinx.coroutines.flow.Flow
import java.net.URLDecoder
import java.util.UUID

/*
 * Search is one overlay above every screen, not a destination of its own.
 *
 * - Give a screen its own search: call [ProvideSearch] in it.
 * - Open search from anywhere: navigate to `Screen.SearchScreen()`, or use [LocalSearchOverlay].
 * - Make something new searchable: add a `SearchSource` to the list in `SearchViewModel`.
 * - Add a search that does not show photos: add a [SearchKind] and its content in [SearchOverlay].
 */

/** What an opened search looks through. */
enum class SearchKind { Photos, Settings, Help }

/** One opened search. It belongs to the screen, [entryId], that it was opened on. */
class SearchSession(
    val entryId: String,
    val kind: SearchKind,
    val scope: SearchScope?,
    val query: String,
) {
    val id: String = UUID.randomUUID().toString()

    /** Photos picked in the results. The screen behind keeps its own selection and does not react. */
    val selector: MediaSelector = MediaSelectorImpl()
}

/**
 * Opens and closes the search overlay. A search stays with the screen it was opened on: opening an
 * album from it hides it, and going back shows it again as it was. [currentEntryId] is the back
 * stack entry on screen.
 */
@Stable
class SearchOverlayController(private val currentEntryId: () -> String?) {
    var session by mutableStateOf<SearchSession?>(null)
        private set

    /** The searches of the screens that have their own, by back stack entry. */
    private val ownSearches = mutableStateMapOf<String, () -> Unit>()

    /** Whether the screen of the back stack entry [entryId] has a search of its own. */
    fun hasOwnSearch(entryId: String?): Boolean = entryId in ownSearches

    fun setOwnSearch(entryId: String, open: (() -> Unit)?) {
        if (open != null) ownSearches[entryId] = open else ownSearches.remove(entryId)
    }

    /** Opens what the search button is for: the current screen's own search, else settings or all photos. */
    fun open(inSettings: Boolean) {
        val ownSearch = currentEntryId()?.let { ownSearches[it] }
        when {
            ownSearch != null -> ownSearch()
            inSettings -> openSettings()
            else -> openPhotos()
        }
    }

    /** The search to show while the back stack entry [entryId] is on screen. */
    fun sessionOn(entryId: String?): SearchSession? = session?.takeIf { it.entryId == entryId }

    /** Searches all photos, or only those in [scope]; a [query] is searched right away. */
    fun openPhotos(scope: SearchScope? = null, query: String = "") = open(SearchKind.Photos, scope, query)

    fun openSettings() = open(SearchKind.Settings)

    fun openHelp() = open(SearchKind.Help)

    /** Opens search for a [Screen.SearchScreen] route; false for any other route. */
    fun openRoute(route: String): Boolean {
        if (route.substringBefore('?') != Screen.SearchScreen.route) return false
        val query = route.substringAfter("query=", missingDelimiterValue = "")
        openPhotos(query = URLDecoder.decode(query, "UTF-8"))
        return true
    }

    fun close() {
        session = null
    }

    private fun open(kind: SearchKind, scope: SearchScope? = null, query: String = "") {
        val entryId = currentEntryId() ?: return
        // A second tap while search is still sliding in must not start it over.
        if (query.isEmpty() && sessionOn(entryId)?.kind == kind) return
        session = SearchSession(entryId, kind, scope, query)
    }
}

val LocalSearchOverlay = staticCompositionLocalOf<SearchOverlayController?> { null }

/**
 * Gives the calling screen its own search over [media]: the round search button stays on it, and
 * results come only from these photos until the user removes the "Only in [label]" chip.
 */
@Composable
fun ProvideSearch(label: String, media: Flow<MediaState<UriMedia>>) =
    ProvideSearch(label, media) { it.openPhotos(SearchScope(label, media)) }

/** Gives the calling screen its own search, which [open] starts; it is updated when [keys] change. */
@Composable
fun ProvideSearch(vararg keys: Any?, open: (SearchOverlayController) -> Unit) {
    val overlay = LocalSearchOverlay.current ?: return
    // Screens drawn as a pane beside another one are not destinations and leave the button to that one.
    val entryId = (LocalViewModelStoreOwner.current as? NavBackStackEntry)?.id ?: return
    DisposableEffect(overlay, entryId, *keys) {
        overlay.setOwnSearch(entryId) { open(overlay) }
        onDispose { overlay.setOwnSearch(entryId, null) }
    }
}

/** Draws the [session]'s search over everything below it, and nothing while it is null. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SearchOverlay(
    session: SearchSession?,
    controller: SearchOverlayController,
    isScrolling: MutableState<Boolean>,
    sharedTransitionScope: SharedTransitionScope,
) {
    // Keeps scroll positions and typed text while another screen covers the search.
    val savedState = rememberSaveableStateHolder()
    val transition = updateTransition(session, label = "searchOverlay")
    // A search runs while it is open, also when another screen covers it, and until it has faded out.
    (controller.session ?: transition.currentState)?.let { running ->
        DisposableEffect(running) {
            onDispose { savedState.removeState(running.id) }
        }
        if (running.kind == SearchKind.Photos) RunPhotoSearch(running)
    }

    if (session != null || transition.currentState != null) KeepWindowStill()

    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(session) {
        // Up front, or the keyboard stays until the field has faded out.
        if (session == null && transition.currentState != null) {
            focusManager.clearFocus()
            keyboard?.hide()
        }
    }

    transition.AnimatedContent(
        // No size animation, which would uncover the sheet from a corner.
        transitionSpec = { fadeIn() togetherWith fadeOut() using null },
    ) { shown ->
        if (shown == null) return@AnimatedContent
        CompositionLocalProvider(
            LocalMediaLayer provides MediaLayer.Search,
            LocalMediaSelector provides shown.selector,
        ) {
            savedState.SaveableStateProvider(shown.id) {
                when (shown.kind) {
                    SearchKind.Photos -> PhotoSearch(
                        session = shown,
                        onClose = controller::close,
                        isScrolling = isScrolling,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedContentScope = this@AnimatedContent,
                    )

                    SearchKind.Settings, SearchKind.Help -> SettingsSearch(
                        scope = if (shown.kind == SearchKind.Help) HelpSearchScope.Help else HelpSearchScope.Settings,
                        onClose = controller::close,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedContentScope = this@AnimatedContent,
                    )
                }
            }
        }
    }
}

/**
 * Keeps the system from moving the whole window up for the keyboard: the search field already moves
 * with it, and doing both left a gap as high as the keyboard under the field. Screens without a
 * search keep the panning, since some of them have text fields that rely on it.
 */
@Composable
private fun KeepWindowStill() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        // Not "unspecified", which would keep the last mode instead of going back to panning.
        onDispose { window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN) }
    }
}
