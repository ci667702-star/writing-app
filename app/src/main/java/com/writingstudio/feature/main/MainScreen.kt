package com.writingstudio.feature.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.writingstudio.LocalAppContainer
import com.writingstudio.core.design.AppIcons
import com.writingstudio.feature.library.LibraryScreen
import com.writingstudio.feature.settings.SettingsScreen
import com.writingstudio.feature.stats.StatsScreen
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

enum class MainTab(val label: String, val icon: ImageVector) {
    LIBRARY("서재", AppIcons.EditNote),
    STATS("통계", AppIcons.BarChart),
    SETTINGS("설정", AppIcons.Settings),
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
    onHistory: () -> Unit,
    onTrash: () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(MainTab.LIBRARY) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val container = LocalAppContainer.current
    val trashCount by remember(container) {
        combine(container.bookRepository.observeTrash(), container.chapterRepository.observeTrash()) { b, c -> b.size + c.size }
    }.collectAsStateWithLifecycle(0)

    fun closeThen(action: () -> Unit) {
        scope.launch {
            drawerState.close()
            action()
        }
    }

    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }

    ModalNavigationDrawer(
        drawerState = drawerState,
        // 서재에서 오른쪽으로 밀면 서랍 메뉴가 열린다 (열려 있을 때는 어느 탭에서든 밀어서 닫기)
        gesturesEnabled = tab == MainTab.LIBRARY || drawerState.isOpen,
        drawerContent = {
            AppDrawer(
                selected = tab,
                trashCount = trashCount,
                onSelectTab = { selected -> closeThen { tab = selected } },
                onHistory = { closeThen(onHistory) },
                onTrash = { closeThen(onTrash) },
                onBackup = { closeThen(onBackup) },
                onHelp = { closeThen(onHelp) },
            )
        },
    ) {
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
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                )
                MainTab.STATS -> StatsScreen(modifier = modifier, onOpenBook = onOpenBook)
                MainTab.SETTINGS -> SettingsScreen(modifier = modifier, onBackup = onBackup, onHelp = onHelp)
            }
        }
    }
}

/** 서재에서 오른쪽으로 밀거나 ≡ 버튼으로 여는 서랍 메뉴 */
@Composable
private fun AppDrawer(
    selected: MainTab,
    trashCount: Int,
    onSelectTab: (MainTab) -> Unit,
    onHistory: () -> Unit,
    onTrash: () -> Unit,
    onBackup: () -> Unit,
    onHelp: () -> Unit,
) {
    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.widthIn(max = 320.dp),
    ) {
        Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(20.dp))
            Text(
                "Writing Studio",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Text(
                "나만의 오프라인 글 작업실",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Spacer(Modifier.height(16.dp))
            MainTab.entries.forEach { tab ->
                DrawerItem(tab.label, tab.icon, selected = tab == selected, onClick = { onSelectTab(tab) })
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
            DrawerItem("기록", AppIcons.History, onClick = onHistory, supporting = "챕터별 이전 버전")
            DrawerItem(
                "휴지통",
                AppIcons.Delete,
                onClick = onTrash,
                badge = if (trashCount > 0) trashCount.toString() else null,
            )
            DrawerItem("백업 및 복원", AppIcons.Backup, onClick = onBackup)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
            DrawerItem("도움말", AppIcons.HelpOutline, onClick = onHelp)
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DrawerItem(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    selected: Boolean = false,
    supporting: String? = null,
    badge: String? = null,
) {
    NavigationDrawerItem(
        label = {
            Column {
                Text(label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                if (supporting != null) {
                    Text(supporting, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        icon = { Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp)) },
        badge = badge?.let { { Text(it, style = MaterialTheme.typography.labelMedium) } },
        selected = selected,
        onClick = onClick,
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            unselectedContainerColor = Color.Transparent,
        ),
    )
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
                    val color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .selectable(selected = active, role = Role.Tab) { onSelect(tab) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        // 고른 탭은 색만이 아니라 모양으로도 구분한다 (서랍 메뉴와 같은 표시)
                        Icon(
                            tab.icon,
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier
                                .background(
                                    if (active) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
                                    RoundedCornerShape(14.dp),
                                )
                                .padding(horizontal = 16.dp, vertical = 3.dp)
                                .size(22.dp),
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            tab.label,
                            color = color,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}
