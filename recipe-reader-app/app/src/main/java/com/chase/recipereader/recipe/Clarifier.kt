package com.chase.recipereader.recipe

/** One short instruction, with the ingredients it mentions and the parts worth bolding. */
data class ClearStep(
    val text: String,
    /** Indexes into the recipe's ingredient list. */
    val uses: List<Int>,
    /** Times, temperatures and heat levels, as ranges into [text]. */
    val highlights: List<IntRange>,
)

data class ClearSection(val title: String?, val steps: List<ClearStep>)

/**
 * Rewrites recipe steps to be easier to follow while cooking, without changing what they say:
 * one action per step, no filler, key numbers highlighted, and the ingredients each step uses.
 */
object Clarifier {
    private val leadingNumber = Regex("^(?:step\\s*\\d+\\s*[:.)-]?|\\d+\\s*[.)]|[•▢☐*-])\\s*", RegexOption.IGNORE_CASE)

    // Asides that only make sense on the website.
    private val webAsides = Regex(
        "\\s*\\((?:[^()]*\\b(?:see|watch|affiliate|click|link|note|notes|photo|video|tip)\\b[^()]*)\\)",
        RegexOption.IGNORE_CASE,
    )

    // Words that add nothing to an instruction ("Simply add the oil" -> "Add the oil").
    private val filler = Regex(
        "\\b(?:simply|just|basically|go ahead and|you(?:'ll| will)? want to|you(?:'ll| will)? need to|feel free to)\\s+",
        RegexOption.IGNORE_CASE,
    )

    // Sentences that aren't instructions.
    private val fluff = Regex(
        "^(?:enjoy|bon app[eé]tit|happy (?:cooking|baking)|i hope|we hope|let me know|don'?t forget to (?:rate|comment|pin|share|tag)|" +
            "if you (?:make|try|made|tried) this|be sure to (?:rate|comment|tag)|pin (?:this|it)|tag me)\\b",
        RegexOption.IGNORE_CASE,
    )

    private val duration = Regex(
        "\\b(?:about |around |approximately )?\\d+(?:[.,]\\d+)?(?:\\s*(?:-|–|to)\\s*\\d+(?:[.,]\\d+)?)?\\s*" +
            "(?:hours?|hrs?|minutes?|mins?|seconds?|secs?)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val temperature = Regex(
        "\\b\\d{2,3}(?:\\s*(?:-|–|to)\\s*\\d{2,3})?\\s*(?:°\\s*[FC]?|degrees(?:\\s*[FC]\\b|\\s+(?:fahrenheit|celsius))?|ºF|ºC)",
        RegexOption.IGNORE_CASE,
    )
    private val heat = Regex("\\b(?:low|medium[- ]low|medium|medium[- ]high|high)(?:\\s+heat|\\s+flame)\\b", RegexOption.IGNORE_CASE)

    /** Words ignored when matching ingredients to steps. */
    private val notTheFood = setOf(
        "fresh", "large", "small", "medium", "big", "chopped", "diced", "minced", "sliced", "grated", "shredded",
        "ground", "whole", "boneless", "skinless", "dried", "dry", "can", "cup", "of", "and", "or", "to", "taste",
        "divided", "optional", "plus", "more", "for", "serving", "extra", "virgin", "finely", "roughly", "coarsely",
        "thinly", "packed", "room", "temperature", "cold", "warm", "hot", "softened", "melted", "unsalted", "salted",
        "white", "black", "red", "green", "yellow", "light", "dark", "sweet", "low", "sodium", "reduced", "fat",
        "free", "the", "a", "about", "into", "cut", "peeled", "seeded", "halved", "quartered", "rinsed", "drained",
        "cooked", "uncooked", "raw", "frozen", "thawed", "pure", "organic", "kosher", "sea", "fine", "freshly",
        "juice", "zest", "piece", "pieces", "inch", "lb", "oz", "tbsp", "tsp", "pinch", "dash", "each", "such", "as",
        "brand", "store", "bought", "homemade", "good", "quality", "very", "well", "lightly", "beaten", "at", "in",
        "on", "with", "without", "your", "favorite", "any", "other", "like", "if", "needed", "desired", "garnish",
    ).map { Ingredients.key(it) }.toSet()

    /**
     * Products named after what they're made from. "Chicken broth" or "garlic powder" is only
     * meant when the step says broth or powder, not every time it says chicken or garlic.
     */
    private val madeFrom = setOf(
        "broth", "stock", "bouillon", "powder", "sauce", "paste", "oil", "juice", "extract", "seasoning", "flour",
        "milk", "cream", "butter", "salt", "vinegar", "syrup", "puree", "flake", "spray",
    ).map { Ingredients.key(it) }.toSet()

    /** The words that name the food in an ingredient line: "2 cups shredded cheddar cheese" -> [cheddar, cheese]. */
    fun foodWords(line: IngredientLine): Set<String> {
        val words = Ingredients.words(line.name).filter { it.length >= 3 && it !in notTheFood }
        val product = words.lastOrNull()?.takeIf { it in madeFrom && words.size > 1 }
        return if (product != null) setOf(product) else words.toSet()
    }

    fun clarify(sections: List<StepSection>, ingredients: List<IngredientLine>): List<ClearSection> {
        val food = ingredients.map(::foodWords)
        return sections.map { section ->
            val steps = section.steps.flatMap { split(tidy(it)) }.filter { it.isNotBlank() }
            ClearSection(section.title, steps.map { step -> ClearStep(step, uses(step, food), highlights(step)) })
        }.filter { it.steps.isNotEmpty() }
    }

    /** Removes step numbers, website asides and filler words. */
    fun tidy(step: String): String {
        var t = step.trim().replace(leadingNumber, "")
        t = t.replace(webAsides, "")
        t = t.replace(filler, "")
        t = t.replace(Regex("\\s{2,}"), " ").replace(Regex("\\s+([.,;!?])"), "$1").trim()
        // A sentence that started with a removed filler word ("Simply pat…") starts with a capital again.
        t = Regex("([.!?]\\s+)([a-z])").replace(t) { it.groupValues[1] + it.groupValues[2].uppercase() }
        return t.replaceFirstChar { it.uppercase() }
    }

    /**
     * Breaks a long step into one sentence per step. Very short follow-on sentences
     * ("Stir well.", "Transfer to a plate.") stay with the one before.
     */
    fun split(step: String): List<String> {
        val sentences = sentences(step).map { it.trim() }.filter { it.isNotEmpty() && !fluff.containsMatchIn(it) }
        if (sentences.size <= 1) return sentences.map(::capitalize)
        val out = mutableListOf<String>()
        for (s in sentences) {
            if (out.isNotEmpty() && s.length <= 20) out[out.size - 1] = out.last() + " " + s
            else out += s
        }
        return out.map(::capitalize)
    }

    private fun capitalize(s: String) = s.replaceFirstChar { it.uppercase() }

    // Abbreviations a sentence doesn't end on.
    private val abbreviations = setOf(
        "tsp", "tbsp", "oz", "lb", "lbs", "approx", "min", "mins", "hr", "hrs", "pkg", "no", "e.g", "i.e", "vs", "etc", "f", "c",
        "fl", "qt", "pt", "doz", "st",
    )

    private fun sentences(text: String): List<String> {
        val out = mutableListOf<String>()
        var start = 0
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if ((c == '.' || c == '!' || c == '?') && i + 1 < text.length && text[i + 1] == ' ') {
                val word = text.substring(start, i).trimEnd().substringAfterLast(' ').lowercase().trimStart('(')
                val nextChar = text.drop(i + 2).firstOrNull { !it.isWhitespace() }
                val ends = c != '.' || (word !in abbreviations && !word.matches(Regex("\\d+")) && nextChar?.isUpperCase() == true)
                if (ends) {
                    out += text.substring(start, i + 1)
                    start = i + 2
                }
            }
            i++
        }
        if (start < text.length) out += text.substring(start)
        return out
    }

    private fun uses(step: String, food: List<Set<String>>): List<Int> {
        // Every word of the step (Ingredients.words stops at the first comma, which suits names only).
        val words = step.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }.map { Ingredients.key(it) }.toSet()
        return food.indices.filter { i -> food[i].isNotEmpty() && food[i].any { it in words } }
    }

    fun highlights(step: String): List<IntRange> {
        val ranges = (duration.findAll(step) + temperature.findAll(step) + heat.findAll(step)).map { it.range }.sortedBy { it.first }
        // Merge overlaps, e.g. a temperature inside a longer match.
        val merged = mutableListOf<IntRange>()
        for (r in ranges) {
            val last = merged.lastOrNull()
            if (last != null && r.first <= last.last + 1) merged[merged.size - 1] = last.first..maxOf(last.last, r.last)
            else merged += r
        }
        return merged
    }
}
