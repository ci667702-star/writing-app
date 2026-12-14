package com.writingstudio.feature.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.writingstudio.feature.library.LibraryScreen
import com.writingstudio.feature.settings.SettingsScreen
import com.writingstudio.feature.stats.StatsScreen

enum class MainTab(val label: String, val icon: ImageVector) {
    LIBRARY("서재", Icons.Outlined.EditNote),
    STATS("통계", Icons.Outlined.BarChart),
    SETTINGS("설정", Icons.Outlined.Settings),
}

@Composable
fun MainScreen(
    onOpenBook: (String) -> Unit,
    onCreateBook: () -> Unit,
    onEditBook: (String) -> Unit,
    onOpenChapter: (String) -> Unit,
    onSearch: () -> Unit,
    onBackup: () -> Unit,
    onHelp: () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(MainTab.LIBRARY) }
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = { MinimalBottomBar(selected = tab, onSelect = { tab = it }) },
    ) { padding ->
        val modifier = Modifier.padding(padding).consumeWindowInsets(padding)
        when (tab) {
            MainTab.LIBRARY -> LibraryScreen(
                modifier = modifier,
                onOpenBook = onOpenBook,
                onCreateBook = onCreateBook,
                onEditBook = onEditBook,
                onOpenChapter = onOpenChapter,
                onSearch = onSearch,
                onHelp = onHelp,
            )
            MainTab.STATS -> StatsScreen(modifier = modifier, onOpenBook = onOpenBook)
            MainTab.SETTINGS -> SettingsScreen(modifier = modifier, onBackup = onBackup, onHelp = onHelp)
        }
    }
}

/** 작고 조용한 하단 탭 (아이콘 + 작은 라벨) */
@Composable
private fun MinimalBottomBar(selected: MainTab, onSelect: (MainTab) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().height(58.dp)) {
                MainTab.entries.forEach { tab ->
                    val active = tab == selected
                    val color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(role = Role.Tab) { onSelect(tab) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(tab.icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.height(3.dp))
                        Text(
                            tab.label,
                            color = color,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}
