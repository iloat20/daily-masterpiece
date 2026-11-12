package com.dailymasterpiece.app.ui.nav
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*
import com.dailymasterpiece.app.DailyApp
import com.dailymasterpiece.app.ui.vmFactory
import com.dailymasterpiece.app.ui.today.TodayScreen
import com.dailymasterpiece.app.ui.today.TodayViewModel
import com.dailymasterpiece.app.ui.detail.DetailScreen
import com.dailymasterpiece.app.ui.timeline.TimelineScreen
import com.dailymasterpiece.app.ui.explore.ExploreScreen
import com.dailymasterpiece.app.ui.explore.ExploreDetailScreen
import com.dailymasterpiece.app.ui.settings.SettingsScreen
@Composable
fun AppNav() {
    val container = (LocalContext.current.applicationContext as DailyApp).container
    val todayVm: TodayViewModel = viewModel(factory = vmFactory { TodayViewModel(container.dailyRepository) })
    val nav = rememberNavController()
    val items = listOf(Routes.TODAY to "今日", Routes.TIMELINE to "时间线", Routes.EXPLORE to "探索", Routes.SETTINGS to "设置")
    val icons = listOf(Icons.Outlined.Image, Icons.Outlined.Schedule, Icons.Outlined.Explore, Icons.Outlined.Settings)
    Scaffold(bottomBar = {
        NavigationBar {
            val backStack by nav.currentBackStackEntryAsState()
            val current = backStack?.destination?.route
            items.forEachIndexed { i, (route, label) ->
                NavigationBarItem(selected = current == route, onClick = { nav.navigate(route) { launchSingleTop = true; popUpTo(Routes.TODAY) } },
                    icon = { Icon(icons[i], label) }, label = { Text(label) })
            }
        }
    }) { padding ->
        NavHost(nav, startDestination = Routes.TODAY, modifier = Modifier.padding(padding)) {
            composable(Routes.TODAY) { TodayScreen(vm = todayVm, onOpenDetail = { nav.navigate(Routes.detail(it)) }) }
            composable(Routes.DETAIL) { DetailScreen(id = it.arguments?.getString("id")?.toIntOrNull() ?: 0, onBack = { nav.popBackStack() }) }
            composable(Routes.TIMELINE) { TimelineScreen(todayVm = todayVm, onJump = { nav.navigate(Routes.TODAY) }) }
            composable(Routes.EXPLORE) { ExploreScreen(onOpenDetail = { nav.navigate(Routes.exploreDetail(it)) }) }
            composable(Routes.EXPLORE_DETAIL) { ExploreDetailScreen(sourceId = it.arguments?.getString("sourceId") ?: "", onBack = { nav.popBackStack() }) }
            composable(Routes.SETTINGS) { SettingsScreen() }
        }
    }
}
