package com.chase.recipereader.recipe

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Reads the schema.org Recipe data most recipe sites embed in their pages
 * (a <script type="application/ld+json"> block, the same data search engines use).
 */
object RecipeParser {
    private val scriptRegex = Regex(
        "<script[^>]*type\\s*=\\s*[\"']?application/ld\\+json[\"']?[^>]*>(.*?)</script>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    /** Null when the page has no recipe data. */
    fun parse(html: String, pageUrl: String): Recipe? = parseBlocks(scriptRegex.findAll(html).map { it.groupValues[1] }.toList(), pageUrl)

    /** [blocks] are the texts of the page's JSON-LD script tags. */
    fun parseBlocks(blocks: List<String>, pageUrl: String): Recipe? {
        for (block in blocks) {
            val raw = block.trim()
                .removePrefix("<!--").removeSuffix("-->")
                .removePrefix("//<![CDATA[").removeSuffix("//]]>").trim()
            val json = runCatching { JSONTokener(raw).nextValue() }.getOrNull() ?: continue
            val recipe = findRecipe(json) ?: continue
            return read(recipe, json, pageUrl)
        }
        return null
    }

    private fun isType(o: JSONObject, type: String): Boolean = when (val t = o.opt("@type")) {
        is String -> t.equals(type, ignoreCase = true)
        is JSONArray -> (0 until t.length()).any { t.optString(it).equals(type, ignoreCase = true) }
        else -> false
    }

    /** The Recipe object, which may sit inside an array or an "@graph". */
    private fun findRecipe(node: Any?, depth: Int = 0): JSONObject? {
        if (depth > 6) return null
        return when (node) {
            is JSONObject -> {
                if (isType(node, "Recipe")) return node
                for (key in listOf("@graph", "mainEntity", "mainEntityOfPage", "itemListElement")) {
                    findRecipe(node.opt(key), depth + 1)?.let { return it }
                }
                null
            }
            is JSONArray -> (0 until node.length()).firstNotNullOfOrNull { findRecipe(node.opt(it), depth + 1) }
            else -> null
        }
    }

    /** The site's name from a WebSite or Organization node next to the recipe, if any. */
    private fun siteName(root: Any?): String? {
        val nodes = when (root) {
            is JSONObject -> root.optJSONArray("@graph")?.let { g -> (0 until g.length()).mapNotNull { g.optJSONObject(it) } } ?: listOf(root)
            is JSONArray -> (0 until root.length()).mapNotNull { root.optJSONObject(it) }
            else -> emptyList()
        }
        return nodes.firstOrNull { isType(it, "WebSite") || isType(it, "Organization") }
            ?.optString("name")?.let(::clean)?.ifBlank { null }
    }

    private fun read(r: JSONObject, root: Any?, pageUrl: String): Recipe {
        val publisher = r.optJSONObject("publisher")?.optString("name")?.let(::clean)?.ifBlank { null }
        val yieldNode = r.opt("recipeYield")
        return Recipe(
            name = clean(r.optString("name")).ifBlank { "Recipe" },
            sourceUrl = pageUrl,
            siteName = publisher ?: siteName(root) ?: host(pageUrl),
            author = person(r.opt("author")),
            description = clean(r.optString("description")).ifBlank { null },
            imageUrl = image(r.opt("image")),
            servings = servings(yieldNode),
            yieldText = strings(yieldNode).map(::clean).maxByOrNull { it.length }?.takeIf { it.any(Char::isLetter) },
            prepTime = duration(r.optString("prepTime")),
            cookTime = duration(r.optString("cookTime")),
            totalTime = duration(r.optString("totalTime")),
            ingredients = strings(r.opt("recipeIngredient") ?: r.opt("ingredients")).map(::clean).filter { it.isNotBlank() },
            sections = sections(r.opt("recipeInstructions")),
            calories = r.optJSONObject("nutrition")?.optString("calories")?.let(::clean)?.ifBlank { null },
        )
    }

    private fun host(url: String) = Regex("https?://(?:www\\.)?([^/]+)").find(url)?.groupValues?.get(1)

    private fun person(node: Any?): String? = when (node) {
        is String -> clean(node).ifBlank { null }
        is JSONObject -> clean(node.optString("name")).ifBlank { null }
        is JSONArray -> (0 until node.length()).mapNotNull { person(node.opt(it)) }.joinToString(", ").ifBlank { null }
        else -> null
    }

    private fun strings(node: Any?): List<String> = when (node) {
        is String -> listOf(node)
        is Number -> listOf(node.toString())
        is JSONArray -> (0 until node.length()).flatMap { strings(node.opt(it)) }
        is JSONObject -> listOfNotNull(node.optString("text").ifBlank { node.optString("name") }.ifBlank { null })
        else -> emptyList()
    }

    /** Steps grouped by section ("For the sauce"); steps outside any section go in an untitled group. */
    private fun sections(node: Any?): List<StepSection> {
        val out = mutableListOf<StepSection>()
        var loose = mutableListOf<String>()
        fun flushLoose() {
            if (loose.isNotEmpty()) out += StepSection(null, loose)
            loose = mutableListOf()
        }
        fun stepTexts(x: Any?): List<String> = when (x) {
            is String -> clean(x).split(Regex("\\n+")).map { it.trim() }.filter { it.isNotEmpty() }
            is JSONArray -> (0 until x.length()).flatMap { stepTexts(x.opt(it)) }
            is JSONObject ->
                if (x.has("itemListElement")) stepTexts(x.opt("itemListElement"))
                else listOfNotNull(clean(x.optString("text").ifBlank { x.optString("name") }).ifBlank { null })
            else -> emptyList()
        }
        fun walk(x: Any?) {
            when (x) {
                is JSONArray -> (0 until x.length()).forEach { walk(x.opt(it)) }
                is JSONObject -> {
                    if (isType(x, "HowToSection") || x.has("itemListElement")) {
                        flushLoose()
                        out += StepSection(clean(x.optString("name")).ifBlank { null }, stepTexts(x.opt("itemListElement")))
                    } else {
                        loose += stepTexts(x)
                    }
                }
                else -> loose += stepTexts(x)
            }
        }
        walk(node)
        flushLoose()
        return out.filter { it.steps.isNotEmpty() }
    }

    private fun servings(node: Any?): Int? {
        val text = strings(node).firstOrNull { Regex("\\d").containsMatchIn(it) } ?: return null
        return Regex("\\d+").find(text)?.value?.toIntOrNull()?.takeIf { it in 1..200 }
    }

    private fun image(node: Any?): String? = when (node) {
        is String -> node.ifBlank { null }
        is JSONArray -> (0 until node.length()).firstNotNullOfOrNull { image(node.opt(it)) }
        is JSONObject -> node.optString("url").ifBlank { node.optString("contentUrl") }.ifBlank { null }
        else -> null
    }

    /** "PT1H15M" -> "1 hr 15 min"; "P1DT2H" -> "1 day 2 hr". */
    fun duration(iso: String): String? {
        val m = Regex("^P(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:\\d+(?:\\.\\d+)?S)?)?$", RegexOption.IGNORE_CASE)
            .find(iso.trim()) ?: return null
        val d = m.groupValues[1].toIntOrNull() ?: 0
        var h = m.groupValues[2].toIntOrNull() ?: 0
        var min = m.groupValues[3].toIntOrNull() ?: 0
        // Some sites write "PT90M".
        h += min / 60
        min %= 60
        if (d == 0 && h == 0 && min == 0) return null
        return listOfNotNull(
            if (d > 0) "$d day${if (d > 1) "s" else ""}" else null,
            if (h > 0) "$h hr" else null,
            if (min > 0) "$min min" else null,
        ).joinToString(" ")
    }

    private val entities = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
        "frac12" to "½", "frac14" to "¼", "frac34" to "¾", "frac13" to "⅓", "frac23" to "⅔", "deg" to "°",
        "rsquo" to "'", "lsquo" to "'", "rdquo" to "\"", "ldquo" to "\"", "ndash" to "–", "mdash" to "—",
        "hellip" to "…", "eacute" to "é", "egrave" to "è", "ntilde" to "ñ", "times" to "×",
    )

    /** Strips tags and decodes HTML entities like &amp; and &#39;. */
    fun clean(s: String): String {
        var t = s.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
        // Twice, for sites that double-encode ("&amp;#39;").
        repeat(2) {
            t = Regex("&(#x[0-9a-fA-F]+|#\\d+|[a-zA-Z]+\\d*);").replace(t) { m ->
                val e = m.groupValues[1]
                when {
                    e.startsWith("#x") || e.startsWith("#X") -> e.drop(2).toIntOrNull(16)?.let { String(Character.toChars(it)) }
                    e.startsWith("#") -> e.drop(1).toIntOrNull()?.let { String(Character.toChars(it)) }
                    else -> entities[e.lowercase()]
                } ?: m.value
            }
        }
        return t.lines().joinToString("\n") { it.replace(Regex("[ \\t\\u00A0]+"), " ").trim() }.trim()
    }
}
