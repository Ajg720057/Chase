package com.chase.recipereader.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.chase.recipereader.recipe.Clarifier
import com.chase.recipereader.recipe.ClearStep
import com.chase.recipereader.recipe.IngredientLine
import com.chase.recipereader.recipe.Ingredients
import com.chase.recipereader.recipe.Recipe
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecipeScreen(vm: ReaderViewModel, onBack: () -> Unit) {
    val recipe = vm.current
    LaunchedEffect(recipe) { if (recipe == null) onBack() }
    if (recipe == null) return

    val context = LocalContext.current
    val view = LocalView.current
    val saved by vm.library.saved.collectAsState()
    val isSaved = saved.any { it.recipe.sourceUrl == recipe.sourceUrl }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var clearer by rememberSaveable { mutableStateOf(true) }
    var keepOn by rememberSaveable { mutableStateOf(false) }
    var servings by rememberSaveable(recipe.sourceUrl) { mutableStateOf(recipe.servings) }
    val scale = if (recipe.servings != null && servings != null) servings!!.toDouble() / recipe.servings else 1.0
    val doneIngredients = remember(recipe.sourceUrl) { mutableStateListOf<Int>() }
    val doneSteps = remember(recipe.sourceUrl) { mutableStateListOf<String>() }

    val lines = remember(recipe) { recipe.parsedIngredients }
    val clear = remember(recipe) { Clarifier.clarify(recipe.sections, lines) }

    // Cooking mode: the screen stays on while this recipe is open.
    DisposableEffect(keepOn) {
        view.keepScreenOn = keepOn
        onDispose { view.keepScreenOn = false }
    }

    fun amount(line: IngredientLine) = Ingredients.scaleAmount(line.amount, scale)
    fun lineText(i: Int): String {
        val l = lines[i]
        return if (l.amount.isBlank()) recipe.ingredients[i] else "${amount(l)} ${l.name}"
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(recipe.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = {
                        keepOn = !keepOn
                        scope.launch { snackbar.showSnackbar(if (keepOn) "Screen will stay on while cooking" else "Screen can turn off again") }
                    }) {
                        Icon(if (keepOn) Icons.Filled.LightMode else Icons.Outlined.LightMode, "Keep screen on")
                    }
                    IconButton(onClick = { vm.toggleSaved(recipe) }) {
                        Icon(if (isSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, if (isSaved) "Remove from saved" else "Save recipe")
                    }
                    IconButton(onClick = { share(context, recipe, clearer, scale, ::lineText, clear) }) {
                        Icon(Icons.Filled.Share, "Share")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 40.dp)) {
            recipe.imageUrl?.let { url ->
                item {
                    AsyncImage(
                        model = url,
                        contentDescription = recipe.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f),
                    )
                }
            }
            item {
                Column(Modifier.padding(16.dp)) {
                    Text(recipe.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    listOfNotNull(recipe.author?.let { "by $it" }, recipe.siteName).joinToString(" · ").takeIf { it.isNotEmpty() }?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    recipe.description?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 8.dp))
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        recipe.prepTime?.let { AssistChip(onClick = {}, label = { Text("Prep $it") }) }
                        recipe.cookTime?.let { AssistChip(onClick = {}, label = { Text("Cook $it") }) }
                        recipe.totalTime?.let { AssistChip(onClick = {}, label = { Text("Total $it") }) }
                        recipe.calories?.let { AssistChip(onClick = {}, label = { Text(it) }) }
                    }
                    val s = servings
                    if (s != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                            Text("Servings", style = MaterialTheme.typography.bodyLarge)
                            IconButton(enabled = s > 1, onClick = { servings = s - 1 }) { Icon(Icons.Filled.RemoveCircleOutline, "Fewer") }
                            Text("$s", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            IconButton(onClick = { servings = s + 1 }) { Icon(Icons.Filled.AddCircleOutline, "More") }
                            if (scale != 1.0) {
                                TextButton(onClick = { servings = recipe.servings }) { Text("Reset") }
                            }
                        }
                    } else {
                        recipe.yieldText?.let { Text("Makes $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp)) }
                    }
                }
            }

            // Ingredients
            item { Heading("Ingredients", "${doneIngredients.size} of ${lines.size} ready") }
            itemsIndexed(recipe.ingredients) { i, _ ->
                val done = i in doneIngredients
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { if (done) doneIngredients.remove(i) else doneIngredients.add(i) }
                        .padding(horizontal = 8.dp)
                        .alpha(if (done) 0.45f else 1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = done, onCheckedChange = { if (it) doneIngredients.add(i) else doneIngredients.remove(i) })
                    val l = lines[i]
                    Text(
                        buildAnnotatedString {
                            if (l.amount.isNotBlank()) {
                                pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                                append(amount(l))
                                pop()
                                append(" ")
                                append(l.name)
                            } else {
                                append(recipe.ingredients[i])
                            }
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        textDecoration = if (done) TextDecoration.LineThrough else null,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
            }

            // Steps
            item {
                Column(Modifier.padding(top = 12.dp)) {
                    Heading("Steps", null)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
                        FilterChip(selected = clearer, onClick = { clearer = true }, label = { Text("Clearer steps") })
                        FilterChip(selected = !clearer, onClick = { clearer = false }, label = { Text("Original") })
                    }
                    if (clearer) {
                        Text(
                            "One action per step, with times and temperatures in bold and the ingredients each step uses.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                }
            }
            if (recipe.sections.isEmpty()) {
                item {
                    Text("This page didn't include the steps.", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp))
                }
            }
            var number = 0
            if (clearer) {
                clear.forEachIndexed { si, section ->
                    section.title?.let { t -> item(key = "cs$si") { SectionTitle(t) } }
                    section.steps.forEachIndexed { i, step ->
                        val n = ++number
                        val key = "c$si.$i"
                        item(key = key) {
                            StepRow(
                                number = n,
                                text = highlighted(step),
                                uses = step.uses.map { lineText(it) },
                                done = key in doneSteps,
                                onToggle = { if (key in doneSteps) doneSteps.remove(key) else doneSteps.add(key) },
                            )
                        }
                    }
                }
            } else {
                recipe.sections.forEachIndexed { si, section ->
                    section.title?.let { t -> item(key = "os$si") { SectionTitle(t) } }
                    section.steps.forEachIndexed { i, step ->
                        val n = ++number
                        val key = "o$si.$i"
                        item(key = key) {
                            StepRow(
                                number = n,
                                text = AnnotatedString(step),
                                uses = emptyList(),
                                done = key in doneSteps,
                                onToggle = { if (key in doneSteps) doneSteps.remove(key) else doneSteps.add(key) },
                            )
                        }
                    }
                }
            }

            item {
                TextButton(
                    onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(recipe.sourceUrl))) } },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Original recipe on ${recipe.siteName ?: "the website"}")
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String, detail: String?) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
        Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f))
        detail?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 2.dp),
    )
}

@Composable
private fun StepRow(number: Int, text: AnnotatedString, uses: List<String>, done: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .alpha(if (done) 0.45f else 1f),
        verticalAlignment = Alignment.Top,
    ) {
        Surface(
            shape = CircleShape,
            color = if (done) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(30.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (done) Icon(Icons.Filled.Check, "Done", tint = MaterialTheme.colorScheme.onSecondary, modifier = Modifier.size(18.dp))
                else Text("$number", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text,
                style = MaterialTheme.typography.bodyLarge,
                textDecoration = if (done) TextDecoration.LineThrough else null,
            )
            if (uses.isNotEmpty()) {
                Text(
                    "Uses: " + uses.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
    Spacer(Modifier.height(2.dp))
}

private fun highlighted(step: ClearStep): AnnotatedString = buildAnnotatedString {
    var at = 0
    for (r in step.highlights) {
        if (r.first < at) continue
        append(step.text.substring(at, r.first))
        pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
        append(step.text.substring(r))
        pop()
        at = r.last + 1
    }
    if (at < step.text.length) append(step.text.substring(at))
}

private fun share(
    context: android.content.Context,
    recipe: Recipe,
    clearer: Boolean,
    scale: Double,
    lineText: (Int) -> String,
    clear: List<com.chase.recipereader.recipe.ClearSection>,
) {
    val text = buildString {
        appendLine(recipe.name)
        appendLine(recipe.sourceUrl)
        appendLine()
        appendLine("INGREDIENTS")
        recipe.ingredients.indices.forEach { appendLine("• ${lineText(it)}") }
        appendLine()
        appendLine("STEPS")
        var n = 0
        if (clearer) {
            clear.forEach { s ->
                s.title?.let { appendLine(); appendLine(it.uppercase()) }
                s.steps.forEach { appendLine("${++n}. ${it.text}") }
            }
        } else {
            recipe.sections.forEach { s ->
                s.title?.let { appendLine(); appendLine(it.uppercase()) }
                s.steps.forEach { appendLine("${++n}. $it") }
            }
        }
        if (scale != 1.0) {
            appendLine()
            appendLine("(Amounts scaled ×${Ingredients.formatFactor(scale)})")
        }
    }
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, recipe.name).putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, "Share recipe"))
}
