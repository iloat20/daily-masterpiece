package com.dailymasterpiece.app.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.dailymasterpiece.app.DailyApp
import com.dailymasterpiece.app.ui.detail.DetailScreen
import com.dailymasterpiece.app.ui.explore.CollectionScreen
import com.dailymasterpiece.app.ui.explore.ExploreDetailScreen
import com.dailymasterpiece.app.ui.explore.ExploreScreen
import com.dailymasterpiece.app.ui.settings.LegalScreen
import com.dailymasterpiece.app.ui.settings.SettingsScreen
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import com.dailymasterpiece.app.ui.timeline.TimelineScreen
import com.dailymasterpiece.app.ui.today.TodayScreen
import com.dailymasterpiece.app.ui.today.TodayViewModel
import com.dailymasterpiece.app.ui.vmFactory

/** The four bottom-bar tabs; each keeps its own backstack. */
private enum class Tab(val label: String, val icon: ImageVector, val start: AppDestination) {
    TODAY("今日", Icons.Outlined.Image, TodayKey),
    TIMELINE("时间线", Icons.Outlined.Schedule, TimelineKey),
    EXPLORE("探索", Icons.Outlined.Museum, ExploreKey()),
    SETTINGS("设置", Icons.Outlined.Settings, SettingsKey)
}

@Composable
fun AppNav(jumpToToday: Int = 0) {
    val container = (LocalContext.current.applicationContext as DailyApp).container
    val todayVm: TodayViewModel = viewModel(factory = vmFactory { TodayViewModel(container.dailyRepository) })
    val c = LocalThemeColors.current

    // One backstack per tab: switching tabs keeps each hall's state alive
    // instead of destroying and rebuilding it (the old popUpTo+restoreState
    // dance, expressed as plain state).
    val todayStack = rememberNavBackStack(TodayKey)
    val timelineStack = rememberNavBackStack(TimelineKey)
    val exploreStack = rememberNavBackStack(ExploreKey())
    val settingsStack = rememberNavBackStack(SettingsKey)
    val stacks = remember { arrayOf(todayStack, timelineStack, exploreStack, settingsStack) }
    var currentTab by rememberSaveable { mutableIntStateOf(Tab.TODAY.ordinal) }

    fun pop(stack: NavBackStack<NavKey>) {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    // A detail-page label can pull the reader from Today's painting into the
    // explorer of another museum: push the key there and switch tabs.
    val openExplore: (String, String, String) -> Unit = { source, query, category ->
        // Every clickable label used to push a new entry (and a new
        // ViewModelStore) forever. Collapse to the hall root, then push the
        // linked query only once — returning from a detail page stays sane.
        popToRoot(exploreStack)
        val key = ExploreKey(source, query, category)
        if (exploreStack.lastOrNull() != key) exploreStack.add(key)
        currentTab = Tab.EXPLORE.ordinal
    }

    // The daily notification only means "go to today": reset that hall and
    // select it.
    LaunchedEffect(jumpToToday) {
        if (jumpToToday > 0) {
            popToRoot(todayStack)
            currentTab = Tab.TODAY.ordinal
        }
    }

    Scaffold(
        containerColor = c.wall,
        bottomBar = {
            BottomNav(
                current = currentTab,
                onSelect = { currentTab = it }
            )
        }
    ) { padding ->
        NavDisplay(
            backStack = stacks[currentTab],
            modifier = Modifier.padding(padding),
            // Scene-setup must come first; the view-model decorator scopes
            // `viewModel()` inside an entry to that entry, exactly like the
            // per-entry stores Navigation 2 used to provide.
            // Navigation 3 1.2 creates the scene-setup decorator internally;
            // only the view-model one is public, and it is what scopes
            // `viewModel()` inside an entry (the Nav2 per-entry store).
            entryDecorators = listOf(rememberViewModelStoreNavEntryDecorator()),
            onBack = { pop(stacks[currentTab]) },
            entryProvider = entryProvider {
                entry<TodayKey> {
                    TodayScreen(
                        vm = todayVm,
                        onOpenDetail = { todayStack.add(ArtworkDetailKey(it)) }
                    )
                }
                entry<ArtworkDetailKey> { key ->
                    DetailScreen(
                        id = key.id,
                        onOpenExplore = openExplore
                    )
                }
                entry<TimelineKey> {
                    TimelineScreen(
                        todayVm = todayVm,
                        onJump = {
                            popToRoot(todayStack)
                            currentTab = Tab.TODAY.ordinal
                        },
                        // A saved painting opens on Today's stack so that back
                        // returns to today's painting, not to the timeline.
                        onOpenDetail = { id ->
                            popToRoot(todayStack)
                            todayStack.add(ArtworkDetailKey(id))
                            currentTab = Tab.TODAY.ordinal
                        }
                    )
                }
                entry<ExploreKey> { key ->
                    ExploreScreen(
                        key = key,
                        onOpenDetail = { exploreStack.add(ExploreDetailKey(it)) },
                        onOpenCollection = { exploreStack.add(CollectionKey(it)) }
                    )
                }
                entry<CollectionKey> { key ->
                    CollectionScreen(
                        id = key.id,
                        onOpenDetail = { exploreStack.add(ExploreDetailKey(it)) }
                    )
                }
                entry<ExploreDetailKey> { key ->
                    ExploreDetailScreen(sourceId = key.sourceId, onBack = { pop(exploreStack) })
                }
                entry<SettingsKey> { SettingsScreen(onOpenLegal = { settingsStack.add(LegalKey) }) }
                entry<LegalKey> { LegalScreen(onBack = { pop(settingsStack) }) }
            }
        )
    }
}

private fun popToRoot(stack: NavBackStack<NavKey>) {
    while (stack.size > 1) stack.removeAt(stack.lastIndex)
}

/**
 * Flat tab bar: hairline on top, four equal tabs. The active tab is the ink
 * colour at medium weight, inactive ones recede into muted — no indicator bar,
 * the way gallery wayfinding marks the current room without shouting.
 */
@Composable
private fun BottomNav(
    current: Int,
    onSelect: (Int) -> Unit
) {
    val c = LocalThemeColors.current
    Column(Modifier.fillMaxWidth().background(c.surface)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.ink.copy(alpha = 0.08f)))
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(56.dp)) {
            Tab.entries.forEachIndexed { i, tab ->
                val selected = current == i
                val tint = if (selected) c.ink else c.muted
                Box(Modifier.weight(1f).fillMaxHeight().clickable { onSelect(i) }) {
                    Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(tab.icon, contentDescription = tab.label, tint = tint, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.height(4.dp))
                        Text(
                            tab.label, color = tint, fontSize = 9.5.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                            letterSpacing = 0.3.sp
                        )
                    }
                }
            }
        }
    }
}
