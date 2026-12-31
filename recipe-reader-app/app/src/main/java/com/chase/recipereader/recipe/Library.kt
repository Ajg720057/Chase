package com.chase.recipereader.recipe

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class SavedRecipe(val recipe: Recipe, val savedAt: Long)

/** Saved recipes, one JSON file each, so they can be read again without the internet. */
class Library(context: Context) {
    private val dir = File(context.filesDir, "recipes").apply { mkdirs() }
    private val _saved = MutableStateFlow<List<SavedRecipe>>(emptyList())
    val saved: StateFlow<List<SavedRecipe>> = _saved

    private fun fileFor(url: String): File {
        val hash = MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(dir, "$hash.json")
    }

    suspend fun load() = withContext(Dispatchers.IO) {
        _saved.value = dir.listFiles().orEmpty().filter { it.extension == "json" }.mapNotNull { f ->
            runCatching {
                val o = JSONObject(f.readText())
                SavedRecipe(Recipe.fromJson(o.getJSONObject("recipe")), o.optLong("savedAt"))
            }.getOrNull()
        }.sortedByDescending { it.savedAt }
    }

    fun isSaved(recipe: Recipe) = _saved.value.any { it.recipe.sourceUrl == recipe.sourceUrl }

    suspend fun save(recipe: Recipe) = withContext(Dispatchers.IO) {
        val entry = SavedRecipe(recipe, System.currentTimeMillis())
        fileFor(recipe.sourceUrl).writeText(
            JSONObject().put("recipe", recipe.toJson()).put("savedAt", entry.savedAt).toString(),
        )
        _saved.value = listOf(entry) + _saved.value.filter { it.recipe.sourceUrl != recipe.sourceUrl }
    }

    suspend fun remove(recipe: Recipe) = withContext(Dispatchers.IO) {
        fileFor(recipe.sourceUrl).delete()
        _saved.value = _saved.value.filter { it.recipe.sourceUrl != recipe.sourceUrl }
    }
}
