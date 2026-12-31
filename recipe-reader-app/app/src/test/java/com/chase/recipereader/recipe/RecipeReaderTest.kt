package com.chase.recipereader.recipe

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeReaderTest {
    private val page = """
        <script type="application/ld+json">
        {"@context":"https://schema.org","@graph":[
          {"@type":"WebSite","name":"Cozy Kitchen Blog"},
          {"@type":"Recipe","name":"Weeknight Chicken &amp; Rice",
           "author":{"@type":"Person","name":"Sam Cook"},
           "description":"An easy one-pan dinner.",
           "image":["https://img.example.com/1.jpg"],
           "recipeYield":["4","4 servings"],
           "prepTime":"PT15M","cookTime":"PT45M","totalTime":"PT1H",
           "recipeIngredient":["1 1/2 lbs boneless skinless chicken thighs","1 cup long grain white rice",
              "2 cups low-sodium chicken broth","1 tbsp olive oil","3 cloves garlic, minced","Salt and pepper, to taste"],
           "recipeInstructions":[
             {"@type":"HowToSection","name":"Prep","itemListElement":[
               {"@type":"HowToStep","text":"Preheat the oven to 375&deg;F. Simply pat the chicken dry and season with salt and pepper."}]},
             {"@type":"HowToSection","name":"Cook","itemListElement":[
               {"@type":"HowToStep","text":"Step 2: Heat the olive oil in a large oven-safe skillet over medium-high heat. Sear the chicken for 4-5 minutes per side (see notes for tips). Transfer to a plate."},
               {"@type":"HowToStep","text":"Add the garlic and rice and stir for 1 minute. Pour in the broth, approx. 2 cups. Nestle the chicken on top, cover, and bake for 30 minutes. Enjoy!"}]}],
           "nutrition":{"calories":"520 kcal"}}
        ]}
        </script>
    """.trimIndent()

    @Test fun readsTheRecipe() {
        val r = RecipeParser.parse(page, "https://www.cozykitchen.example/chicken-rice/")!!
        assertEquals("Weeknight Chicken & Rice", r.name)
        assertEquals("Cozy Kitchen Blog", r.siteName)
        assertEquals("Sam Cook", r.author)
        assertEquals(4, r.servings)
        assertEquals("4 servings", r.yieldText)
        assertEquals("15 min", r.prepTime)
        assertEquals("45 min", r.cookTime)
        assertEquals("1 hr", r.totalTime)
        assertEquals(6, r.ingredients.size)
        assertEquals(listOf("Prep", "Cook"), r.sections.map { it.title })
        assertEquals(2, r.sections[1].steps.size)
        assertEquals("520 kcal", r.calories)
        // Survives saving and loading.
        assertEquals(r, Recipe.fromJson(JSONObject(r.toJson().toString())))
    }

    @Test fun readsPlainStepLists() {
        val r = RecipeParser.parse(
            """<script type="application/ld+json">{"@type":"Recipe","name":"Toast","recipeInstructions":"Toast the bread.\nButter it."}</script>""",
            "https://example.com/toast",
        )!!
        assertEquals(listOf(StepSection(null, listOf("Toast the bread.", "Butter it."))), r.sections)
        assertEquals("example.com", r.siteName)
        assertNull(r.servings)
    }

    @Test fun durations() {
        assertEquals("1 hr 30 min", RecipeParser.duration("PT90M"))
        assertEquals("1 day 2 hr", RecipeParser.duration("P1DT2H"))
        assertEquals("20 min", RecipeParser.duration("PT0H20M"))
        assertNull(RecipeParser.duration("PT0M"))
        assertNull(RecipeParser.duration("20 minutes"))
    }

    @Test fun clarifiesSteps() {
        val r = RecipeParser.parse(page, "https://www.cozykitchen.example/chicken-rice/")!!
        val clear = Clarifier.clarify(r.sections, r.parsedIngredients)
        val steps = clear.flatMap { it.steps }.map { it.text }
        assertEquals(
            listOf(
                "Preheat the oven to 375°F.",
                "Pat the chicken dry and season with salt and pepper.",
                "Heat the olive oil in a large oven-safe skillet over medium-high heat.",
                "Sear the chicken for 4-5 minutes per side. Transfer to a plate.",
                "Add the garlic and rice and stir for 1 minute.",
                "Pour in the broth, approx. 2 cups.",
                "Nestle the chicken on top, cover, and bake for 30 minutes.",
            ),
            steps,
        )
        val all = clear.flatMap { it.steps }
        // Ingredients each step uses (indexes into the ingredient list).
        assertEquals(listOf(0, 5), all[1].uses) // chicken; salt and pepper
        assertEquals(listOf(3), all[2].uses) // olive oil
        assertEquals(listOf(1, 4), all[4].uses) // rice, garlic
        assertTrue(2 in all[5].uses) // broth
        assertFalse(0 in all[0].uses)
        // Bold bits.
        fun bold(i: Int) = all[i].highlights.map { all[i].text.substring(it) }
        assertEquals(listOf("375°F"), bold(0))
        assertEquals(listOf("medium-high heat"), bold(2))
        assertEquals(listOf("4-5 minutes"), bold(3))
        assertEquals(listOf("30 minutes"), bold(6))
    }

    @Test fun tidiesWording() {
        assertEquals("Add the oil.", Clarifier.tidy("3. Simply add the oil."))
        assertEquals("Whisk the eggs.", Clarifier.tidy("You'll want to whisk the eggs (see video above)."))
        assertEquals(listOf("Bake until golden."), Clarifier.split("Bake until golden. Enjoy! Let me know if you try it."))
    }
}
