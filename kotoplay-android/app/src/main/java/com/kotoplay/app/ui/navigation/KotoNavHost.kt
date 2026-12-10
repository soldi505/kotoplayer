package com.kotoplay.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kotoplay.app.ui.dictionaries.DictionariesScreen
import com.kotoplay.app.ui.home.HomeScreen
import com.kotoplay.app.ui.player.MediaLaunchRequest
import com.kotoplay.app.ui.player.PlayerScreen
import com.kotoplay.app.ui.player.PlayerViewModel
import com.kotoplay.app.ui.settings.SettingsScreen
import com.kotoplay.app.ui.stats.StudyScreen
import com.kotoplay.app.ui.theme.KotoColors
import com.kotoplay.app.ui.vocabulary.VocabularyScreen

enum class KotoTab(val label: String, val icon: ImageVector) {
    HOME("Início", Icons.Default.Home),
    DICTIONARIES("Dicionários", Icons.Default.MenuBook),
    VOCABULARY("Vocabulário", Icons.Default.Bookmark),
    STUDY("Imersão", Icons.Default.Timeline),
    SETTINGS("Ajustes", Icons.Default.Settings)
}

@Composable
fun KotoRootApp(
    initialLaunch: MediaLaunchRequest? = null,
    onConsumeInitialLaunch: (positionMs: Long, durationMs: Long) -> Unit = { _, _ -> }
) {
    var currentTab by remember { mutableStateOf(KotoTab.HOME) }
    var activeMedia by remember(initialLaunch) { mutableStateOf(initialLaunch) }
    val playerViewModel: PlayerViewModel = viewModel()

    if (activeMedia != null) {
        val currentReq = activeMedia!!
        PlayerScreen(
            request = currentReq,
            viewModel = playerViewModel,
            onBack = {
                playerViewModel.flushWatchTime()
                val snap = playerViewModel.uiState.value
                val wasExternal = currentReq.returnResult
                activeMedia = null
                if (wasExternal) {
                    onConsumeInitialLaunch(snap.positionMs, snap.durationMs)
                } else {
                    onConsumeInitialLaunch(0L, 0L)
                }
            }
        )
    } else {
        Scaffold(
            containerColor = KotoColors.InkBg,
            bottomBar = {
                NavigationBar(
                    containerColor = KotoColors.InkSurface,
                    contentColor = KotoColors.TextPrimary
                ) {
                    KotoTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { currentTab = tab },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = KotoColors.Vermilion,
                                selectedTextColor = KotoColors.Vermilion,
                                indicatorColor = KotoColors.VermilionDim,
                                unselectedIconColor = KotoColors.TextSecondary,
                                unselectedTextColor = KotoColors.TextSecondary
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (currentTab) {
                    KotoTab.HOME -> HomeScreen(onOpenPlayer = { activeMedia = it })
                    KotoTab.DICTIONARIES -> DictionariesScreen()
                    KotoTab.VOCABULARY -> VocabularyScreen()
                    KotoTab.STUDY -> StudyScreen()
                    KotoTab.SETTINGS -> SettingsScreen()
                }
            }
        }
    }
}
