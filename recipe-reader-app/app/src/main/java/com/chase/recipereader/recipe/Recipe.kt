package com.chase.recipereader.recipe

import org.json.JSONArray
import org.json.JSONObject

/** A group of steps, e.g. "For the sauce". [title] is null for an unnamed group. */
data class StepSection(val title: String?, val steps: List<String>)

/** A recipe as read from a web page. Anything the page didn't say is null or empty. */
data class Recipe(
    val name: String,
    val sourceUrl: String,
    val siteName: String? = null,
    val author: String? = null,
    val description: String? = null,
    val imageUrl: String? = null,
    val servings: Int? = null,
    /** The page's own wording, e.g. "1 (9x13-inch) pan". */
    val yieldText: String? = null,
    val prepTime: String? = null,
    val cookTime: String? = null,
    val totalTime: String? = null,
    /** Ingredient lines exactly as written ("1 ½ cups flour, sifted"). */
    val ingredients: List<String> = emptyList(),
    val sections: List<StepSection> = emptyList(),
    val calories: String? = null,
) {
    val parsedIngredients: List<IngredientLine> get() = ingredients.map { Ingredients.parseLine(it) }

    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name); put("sourceUrl", sourceUrl)
        putOpt("siteName", siteName); putOpt("author", author); putOpt("description", description)
        putOpt("imageUrl", imageUrl); putOpt("servings", servings); putOpt("yieldText", yieldText)
        putOpt("prepTime", prepTime); putOpt("cookTime", cookTime); putOpt("totalTime", totalTime)
        put("ingredients", JSONArray(ingredients))
        put(
            "sections",
            JSONArray(sections.map { s -> JSONObject().putOpt("title", s.title).put("steps", JSONArray(s.steps)) }),
        )
        putOpt("calories", calories)
    }

    companion object {
        fun fromJson(o: JSONObject): Recipe {
            fun str(k: String) = if (o.has(k) && !o.isNull(k)) o.optString(k) else null
            fun list(a: JSONArray?) = a?.let { arr -> (0 until arr.length()).map { arr.optString(it) } }.orEmpty()
            return Recipe(
                name = o.optString("name"), sourceUrl = o.optString("sourceUrl"),
                siteName = str("siteName"), author = str("author"), description = str("description"),
                imageUrl = str("imageUrl"), servings = if (o.has("servings")) o.optInt("servings") else null,
                yieldText = str("yieldText"), prepTime = str("prepTime"), cookTime = str("cookTime"),
                totalTime = str("totalTime"), ingredients = list(o.optJSONArray("ingredients")),
                sections = o.optJSONArray("sections")?.let { arr ->
                    (0 until arr.length()).map { i ->
                        val s = arr.getJSONObject(i)
                        StepSection(if (s.isNull("title")) null else s.optString("title").ifBlank { null }, list(s.optJSONArray("steps")))
                    }
                }.orEmpty(),
                calories = str("calories"),
            )
        }
    }
}
