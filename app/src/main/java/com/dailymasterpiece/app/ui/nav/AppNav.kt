package com.dailymasterpiece.app.ui.nav
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import com.dailymasterpiece.app.DailyApp
import com.dailymasterpiece.app.ui.common.GalleryWidthProvider
import com.dailymasterpiece.app.ui.common.LocalGalleryWidth
import com.dailymasterpiece.app.ui.common.WallVignette
import com.dailymasterpiece.app.ui.detail.DetailScreen
import com.dailymasterpiece.app.ui.explore.CollectionScreen
import com.dailymasterpiece.app.ui.explore.ExploreDetailScreen
import com.dailymasterpiece.app.ui.explore.ExploreScreen
import com.dailymasterpiece.app.ui.settings.LegalScreen
import com.dailymasterpiece.app.ui.settings.SettingsScreen
import com.dailymasterpiece.app.ui.theme.GalleryType
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import com.dailymasterpiece.app.ui.timeline.TimelineScreen
import com.dailymasterpiece.app.ui.today.TodayHome
import com.dailymasterpiece.app.ui.today.TodayViewModel
import com.dailymasterpiece.app.ui.vmFactory
private enum class Tab(val label: String, val icon: ImageVector, val start: AppDestination) {
    TODAY("今日", Icons.Outlined.Image, TodayKey),
    TIMELINE("时间线", Icons.Outlined.Schedule, TimelineKey),
    EXPLORE("探索", Icons.Outlined.Museum, ExploreKey()),
    SETTINGS("设置", Icons.Outlined.Settings, SettingsKey) }
@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppNav(jumpToToday: Int = 0) {
    val container = (LocalContext.current.applicationContext as DailyApp).container
    val todayVm: TodayViewModel = viewModel(factory = vmFactory { TodayViewModel(container.dailyRepository) })
    val c = LocalThemeColors.current
    val todayStack = rememberNavBackStack(TodayKey)
    val timelineStack = rememberNavBackStack(TimelineKey)
    val exploreStack = rememberNavBackStack(ExploreKey())
    val settingsStack = rememberNavBackStack(SettingsKey)
    val stacks = remember { arrayOf(todayStack, timelineStack, exploreStack, settingsStack) }
    var currentTab by rememberSaveable { mutableIntStateOf(Tab.TODAY.ordinal) }
    // Immersive viewing is owned by DetailScreen; AppNav only reacts to it so
    // the bottom bar / rail and wall vignette disappear with the rest of the
    // chrome. A counter keeps two details composed during a nav transition
    // from cancelling each other when one of them reports false.
    var immersiveCount by remember { mutableIntStateOf(0) }
    val immersiveViewing = immersiveCount > 0
    val reportImmersive: (Boolean) -> Unit = { active ->
        immersiveCount = (immersiveCount + if (active) 1 else -1).coerceAtLeast(0)
    }
    // Chrome is hidden once at the app root instead of by each detail screen:
    // two details can coexist during a navigation transition, and the last one
    // to leave must not restore the bars while the other is still immersive.
    val view = LocalView.current
    DisposableEffect(immersiveViewing, view) {
        val window = view.context.findActivity()?.window
        if (!immersiveViewing || window == null) {
            onDispose { }
        } else {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) } } }
    fun pop(stack: NavBackStack<NavKey>) {
        if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    val openExplore: (String, String, String) -> Unit = { source, query, category ->
        popToRoot(exploreStack)
        val key = ExploreKey(source, query, category)
        if (exploreStack.lastOrNull() != key) exploreStack.add(key)
        currentTab = Tab.EXPLORE.ordinal }
    LaunchedEffect(jumpToToday) {
        if (jumpToToday > 0) {
            // 通知说「今天」就必须是今天：先清掉时间线留下的回溯选择，再回到根。
            todayVm.resetToday()
            popToRoot(todayStack)
            currentTab = Tab.TODAY.ordinal } }
    // 断点只在根部量一次：桌面端用侧边 Rail，手机保持底部栏。
    GalleryWidthProvider {
        val galleryWidth = LocalGalleryWidth.current
        Scaffold( containerColor = c.wall, contentWindowInsets = ScaffoldDefaults.contentWindowInsets,
            bottomBar = {
                if (!galleryWidth.isExpanded && !immersiveViewing) {
                    BottomNav(
                        current = currentTab,
                        onSelect = { currentTab = it }
                    ) } }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                Row(Modifier.fillMaxSize()) {
                if (galleryWidth.isExpanded && !immersiveViewing) {
                    NavRail(
                        current = currentTab,
                        onSelect = { currentTab = it }
                    ) }
                SharedTransitionLayout(Modifier.weight(1f).fillMaxHeight()) {
                    val sharedScope = this
                    AnimatedContent( targetState = currentTab,
                        transitionSpec = { FadeThroughNavigationTransitions.transform() }, modifier = Modifier.fillMaxSize(), label = "tab-transition"
                    ) { tab ->
                        NavDisplay( backStack = stacks[tab], modifier = Modifier.fillMaxSize(), sharedTransitionScope = sharedScope,
                            transitionSpec = {
                                fadeIn(tween(240)) togetherWith fadeOut(tween(160))
                            },
                            popTransitionSpec = {
                                fadeIn(tween(160)) togetherWith fadeOut(tween(240))
                            }, entryDecorators = listOf(rememberViewModelStoreNavEntryDecorator()),
                            onBack = { pop(stacks[tab]) },
                            entryProvider = entryProvider {
                                entry<TodayKey> {
                                    TodayHome(
                                        vm = todayVm,
                                        cache = container.dailyImages,
                                        onOpenExplore = openExplore,
                                        onImmersiveChange = reportImmersive
                                    ) }
                                entry<ArtworkDetailKey> { key ->
                                    DetailScreen(
                                        id = key.id,
                                        onOpenExplore = openExplore,
                                        onImmersiveChange = reportImmersive
                                    ) }
                                entry<TimelineKey> {
                                    TimelineScreen(
                                        todayVm = todayVm,
                                        onJump = {
                                            popToRoot(todayStack)
                                            currentTab = Tab.TODAY.ordinal
                                        },
                                        onOpenDetail = { id ->
                                            popToRoot(todayStack)
                                            todayStack.add(ArtworkDetailKey(id))
                                            currentTab = Tab.TODAY.ordinal }
                                    ) }
                                entry<ExploreKey> { key ->
                                    ExploreScreen(
                                        key = key,
                                        sharedTransitionScope = sharedScope,
                                        animatedVisibilityScope = LocalNavAnimatedContentScope.current,
                                        onOpenDetail = { exploreStack.pushDistinct(ExploreDetailKey(it)) },
                                        onOpenCollection = { exploreStack.pushDistinct(CollectionKey(it)) }
                                    ) }
                                entry<CollectionKey> { key ->
                                    CollectionScreen(
                                        id = key.id,
                                        sharedTransitionScope = sharedScope,
                                        animatedVisibilityScope = LocalNavAnimatedContentScope.current,
                                        onOpenDetail = { exploreStack.pushDistinct(ExploreDetailKey(it)) }
                                    ) }
                                entry<ExploreDetailKey> { key ->
                                    ExploreDetailScreen(
                                        sourceId = key.sourceId,
                                        sharedTransitionScope = sharedScope,
                                        animatedVisibilityScope = LocalNavAnimatedContentScope.current,
                                        onBack = { pop(exploreStack) }
                                    ) }
                                entry<SettingsKey> { SettingsScreen(onOpenLegal = { settingsStack.pushDistinct(LegalKey) }) }
                                entry<LegalKey> { LegalScreen(onBack = { pop(settingsStack) }) } }
                        ) } } }
                // 暗角盖在整棵树上：四角压暗，视线收拢到画作。不拦截触摸。
                if (!immersiveViewing) WallVignette(Modifier.fillMaxSize())
            } } } }
private fun popToRoot(stack: NavBackStack<NavKey>) {
    while (stack.size > 1) stack.removeAt(stack.lastIndex) }

/**
 * 入栈前的幂等判断：栈顶与目标是「同一目的地」时跳过这次 push。
 *
 * 判据是 route + 全部参数：同一 route 但参数不同（例如从画作 A 详情跳到画作 B 详情）
 * 属于不同目的地，不能跳过。纯函数，不触碰 NavController / NavBackStack，可在纯 JVM 单测里验证。
 */
internal fun shouldSkipNavigation(
    currentRoute: String?,
    targetRoute: String,
    currentArgs: Map<String, String?> = emptyMap(),
    targetArgs: Map<String, String?> = emptyMap(),
): Boolean {
    if (currentRoute == null) return false
    if (currentRoute != targetRoute) return false
    return currentArgs == targetArgs
}

internal fun AppDestination.navRoute(): String = when (this) {
    is TodayKey -> "today"
    is TimelineKey -> "timeline"
    is SettingsKey -> "settings"
    is ExploreKey -> "explore"
    is ArtworkDetailKey -> "artwork_detail"
    is ExploreDetailKey -> "explore_detail"
    is CollectionKey -> "collection"
    is LegalKey -> "legal"
}

internal fun AppDestination.navArgs(): Map<String, String?> = when (this) {
    is ExploreKey -> mapOf("source" to source, "query" to query, "category" to category)
    is ArtworkDetailKey -> mapOf("id" to id.toString())
    is ExploreDetailKey -> mapOf("sourceId" to sourceId)
    is CollectionKey -> mapOf("id" to id)
    else -> emptyMap()
}

/** 与 [shouldSkipNavigation] 配套的入栈守卫：栈顶已是同一目的地时不再压入。 */
private fun NavBackStack<NavKey>.pushDistinct(key: AppDestination) {
    val current = lastOrNull() as? AppDestination
    val skip = shouldSkipNavigation(
        currentRoute = current?.navRoute(),
        targetRoute = key.navRoute(),
        currentArgs = current?.navArgs().orEmpty(),
        targetArgs = key.navArgs(),
    )
    if (!skip) add(key)
}
private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null }
/**
 * 底部导航（手机 / 小平板）。
 * 激活态仍是墨色，但底栏不再是一整块 surface：改成与墙面同色，只留一条发丝线，
 * 图标与文字都退到中性灰，让画作保持为页面上最亮的东西。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BottomNav( current: Int, onSelect: (Int) -> Unit
) {
    val c = LocalThemeColors.current
    Column(Modifier.fillMaxWidth().background(c.wall)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.hairline))
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(60.dp)) {
            Tab.entries.forEachIndexed { i, tab ->
                val selected = current == i
                val tint by animateColorAsState( targetValue = if (selected) c.ink else c.muted, animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(), label = "tab-tint" )
                Box(Modifier.weight(1f).fillMaxHeight().clickable { onSelect(i) }) {
                    Column( Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                    ) {
                        Icon(tab.icon, contentDescription = tab.label, tint = tint, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.height(5.dp))
                        Text( tab.label, color = tint, fontSize = 9.5.sp, fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal, letterSpacing = 1.sp
                        ) } } } } } }
/**
 * 侧边导航（平板横屏 / 桌面窗口）。
 * 与底部栏同一份 Tab 定义与同一套选中规则，只是把横排换成竖排；文字保留，
 * 桌面端同样能一眼看到四个入口。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NavRail( current: Int, onSelect: (Int) -> Unit
) {
    val c = LocalThemeColors.current
    Row(Modifier.fillMaxHeight()) {
        Column(
            Modifier.width(84.dp).fillMaxHeight().padding(vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Tab.entries.forEachIndexed { i, tab ->
                val selected = current == i
                val tint by animateColorAsState( targetValue = if (selected) c.ink else c.muted, animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(), label = "rail-tint" )
                Box(Modifier.width(72.dp).clickable { onSelect(i) }) {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(tab.icon, contentDescription = tab.label, tint = tint, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.height(6.dp))
                        Text(tab.label, color = tint, style = GalleryType.footnote)
                    } } } }
        Box(Modifier.width(1.dp).fillMaxHeight().background(c.hairline))
    } }
