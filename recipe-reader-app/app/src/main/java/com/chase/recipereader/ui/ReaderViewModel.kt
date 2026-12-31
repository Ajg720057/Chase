package com.chase.recipereader.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chase.recipereader.recipe.Library
import com.chase.recipereader.recipe.Recipe
import com.chase.recipereader.recipe.RecipeImporter
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

class ReaderViewModel(app: Application) : AndroidViewModel(app) {
    val library = Library(app)

    /** The recipe on screen. */
    var current by mutableStateOf<Recipe?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
    /** Set when the page has to be opened in the in-app browser to read it. */
    var browserUrl by mutableStateOf<String?>(null)
        private set

    private val _opened = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Fires when a recipe is ready to show. */
    val opened: SharedFlow<Unit> = _opened

    init {
        viewModelScope.launch { library.load() }
    }

    /**
     * Reads the recipe at [url]. Tries a quick download first; if the site refuses that
     * (most big recipe sites do), opens the page in the in-app browser instead.
     */
    fun open(url: String) {
        if (loading) return
        val address = RecipeImporter.normalize(url)
        if (address == null) {
            error = "That doesn't look like a web address. Copy the link from your browser and paste it here."
            return
        }
        // Already saved: show it straight away, even offline.
        library.saved.value.firstOrNull { it.recipe.sourceUrl == address }?.let {
            show(it.recipe)
            return
        }
        loading = true
        error = null
        viewModelScope.launch {
            try {
                show(RecipeImporter.fetch(address))
            } catch (e: RecipeImporter.ImportException) {
                if (e.tryBrowser) browserUrl = address else error = e.message
            } catch (e: Exception) {
                browserUrl = address
            } finally {
                loading = false
            }
        }
    }

    fun show(recipe: Recipe) {
        current = recipe
        error = null
        _opened.tryEmit(Unit)
    }

    fun foundInBrowser(recipe: Recipe) {
        // Keep the address that was asked for, so saving and reopening match it.
        val asked = browserUrl
        browserUrl = null
        show(if (asked != null) recipe.copy(sourceUrl = asked) else recipe)
    }

    fun browserCancelled() {
        browserUrl = null
        error = "Couldn't find a recipe on that page. Some sites don't share their recipe details."
    }

    fun toggleSaved(recipe: Recipe) = viewModelScope.launch {
        if (library.isSaved(recipe)) library.remove(recipe) else library.save(recipe)
    }

    fun remove(recipe: Recipe) = viewModelScope.launch { library.remove(recipe) }
}
