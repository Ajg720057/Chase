package com.chase.recipereader

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.chase.recipereader.recipe.RecipeImporter
import com.chase.recipereader.ui.ReaderApp
import com.chase.recipereader.ui.ReaderTheme

class MainActivity : ComponentActivity() {
    /** A recipe address shared to the app, waiting to be opened. */
    private val sharedUrl = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            ReaderTheme {
                ReaderApp(sharedUrl = sharedUrl.value, onSharedHandled = { sharedUrl.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND) {
            RecipeImporter.findUrl(intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty())?.let { sharedUrl.value = it }
            intent.action = null
        }
    }
}
