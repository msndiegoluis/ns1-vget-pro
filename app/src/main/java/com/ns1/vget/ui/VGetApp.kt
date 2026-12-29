package com.ns1.vget.ui

import android.app.Activity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ns1.vget.ui.screens.DownloadScreen
import com.ns1.vget.ui.screens.HistoryScreen
import com.ns1.vget.ui.theme.VGetTheme
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.compose.ui.res.stringResource
import com.ns1.vget.R

sealed class Screen(val route: String, val labelRes: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    object Download : Screen("download", R.string.tab_download, Icons.Default.Download)
    object History : Screen("history", R.string.tab_downloads, Icons.Default.VideoLibrary)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VGetApp() {
    val navController = rememberNavController()
    val viewModel: MainViewModel = viewModel()
    val context = LocalContext.current
    val items = listOf(Screen.Download, Screen.History)
    
    var showMenu by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }

    VGetTheme {
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name_pro),
                            fontWeight = FontWeight.Black,
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    actions = {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Menu")
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_languages)) },
                                onClick = {
                                    showMenu = false
                                    showLanguageDialog = true
                                },
                                leadingIcon = { Icon(Icons.Default.Language, contentDescription = null) }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_about_update)) },
                                onClick = {
                                    showMenu = false
                                    showAboutDialog = true
                                },
                                leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) }
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp,
                    windowInsets = WindowInsets.navigationBars
                ) {
                    val navBackStackEntry by navController.currentBackStackEntryAsState()
                    val currentDestination = navBackStackEntry?.destination
                    items.forEach { screen ->
                        NavigationBarItem(
                            icon = { Icon(screen.icon, contentDescription = null) },
                            label = { Text(stringResource(id = screen.labelRes)) },
                            selected = currentDestination?.hierarchy?.any { it.route == screen.route } == true,
                            onClick = {
                                navController.navigate(screen.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                                if (screen == Screen.History) {
                                    viewModel.loadHistory()
                                }
                            }
                        )
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController, 
                startDestination = Screen.Download.route,
                modifier = Modifier.padding(innerPadding)
            ) {
                composable(Screen.Download.route) { DownloadScreen(viewModel) }
                composable(Screen.History.route) { HistoryScreen(viewModel) }
            }
        }

        // Dialogs
        if (showAboutDialog) {
            AboutDialog(
                onDismiss = { showAboutDialog = false },
                onUpdate = { 
                    (context as? Activity)?.let { activity ->
                        viewModel.checkForUpdates(activity)
                    }
                }
            )
        }

        if (showLanguageDialog) {
            LanguageDialog(
                onDismiss = { showLanguageDialog = false },
                onLanguageSelected = { lang ->
                    setLocale(lang)
                }
            )
        }
    }
}

@Composable
fun AboutDialog(onDismiss: () -> Unit, onUpdate: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dialog_about_title)) },
        text = {
            Column {
                Text(stringResource(R.string.app_version))
                Spacer(modifier = Modifier.height(8.dp))
                Text(stringResource(R.string.about_description))
            }
        },
        confirmButton = {
            Button(onClick = {
                onUpdate()
                onDismiss()
            }) {
                Text(stringResource(R.string.button_check_update))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.button_close))
            }
        }
    )
}

@Composable
fun LanguageDialog(onDismiss: () -> Unit, onLanguageSelected: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dialog_select_language_title)) },
        text = {
            Column {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.language_portuguese)) },
                    modifier = Modifier.fillMaxWidth().clickable { onLanguageSelected("pt"); onDismiss() }
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.language_english)) },
                    modifier = Modifier.fillMaxWidth().clickable { onLanguageSelected("en"); onDismiss() }
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.button_cancel))
            }
        }
    )
}

private fun setLocale(lang: String) {
    val appLocale = LocaleListCompat.forLanguageTags(lang)
    AppCompatDelegate.setApplicationLocales(appLocale)
}
