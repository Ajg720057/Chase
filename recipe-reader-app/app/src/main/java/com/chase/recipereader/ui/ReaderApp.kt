package com.chase.recipereader.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

@Composable
fun ReaderApp(sharedUrl: String?, onSharedHandled: () -> Unit) {
    val vm: ReaderViewModel = viewModel()
    val nav = rememberNavController()

    // A page shared from the browser.
    LaunchedEffect(sharedUrl) {
        if (sharedUrl != null) {
            vm.open(sharedUrl)
            onSharedHandled()
        }
    }
    LaunchedEffect(vm) {
        vm.opened.collect {
            if (nav.currentDestination?.route != "recipe") nav.navigate("recipe") { launchSingleTop = true }
        }
    }

    NavHost(navController = nav, startDestination = "home") {
        composable("home") { HomeScreen(vm) }
        composable("recipe") { RecipeScreen(vm, onBack = { nav.popBackStack() }) }
    }

    vm.browserUrl?.let { url ->
        BrowserImportDialog(url = url, onFound = vm::foundInBrowser, onDismiss = vm::browserCancelled)
    }
}
