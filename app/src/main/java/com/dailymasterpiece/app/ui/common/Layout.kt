package com.dailymasterpiece.app.ui.common
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
/**
 * 展厅宽度分级。
 *
 * 桌面端（平板横屏、折叠屏展开、DeX / ChromeOS 窗口）不该只是把手机布局拉宽：
 * 墙面留白要跟着变宽，展品与展签从「上下」变成「左右」，导航从底栏变成侧栏。
 *
 * - [Compact]  手机竖屏：单列，底部导航。
 * - [Medium]   小平板 / 折叠半开：单列但放宽留白，仍是底部导航。
 * - [Expanded] 平板横屏 / 桌面窗口：双栏，侧边导航。
 */
enum class GalleryWidth { Compact, Medium, Expanded;
    val isWide: Boolean get() = this != Compact
    val isExpanded: Boolean get() = this == Expanded
}
val LocalGalleryWidth = staticCompositionLocalOf { GalleryWidth.Compact }
/** 页面左右留白：手机 20dp，桌面随宽度放宽到 40dp。 */
val GalleryWidth.pagePadding: Dp
    get() = when (this) {
        GalleryWidth.Compact -> 20.dp
        GalleryWidth.Medium -> 28.dp
        GalleryWidth.Expanded -> 40.dp
    }
/** 单列内容（设置、法务、时间线）的最大宽度：太宽的正文不好读。 */
val GalleryWidth.readingMaxWidth: Dp
    get() = when (this) {
        GalleryWidth.Compact -> Dp.Unspecified
        GalleryWidth.Medium -> 640.dp
        GalleryWidth.Expanded -> 720.dp
    }
/** 展墙（网格）最大宽度：桌面端也要留出墙面，不要顶到屏幕边缘。 */
val GalleryWidth.wallMaxWidth: Dp
    get() = when (this) {
        GalleryWidth.Compact -> Dp.Unspecified
        GalleryWidth.Medium -> 960.dp
        GalleryWidth.Expanded -> 1240.dp
    }
/** 网格列数：与既有 2 / 3 / 4 断点一致，桌面端放宽到 5 列。 */
val GalleryWidth.gridColumns: Int
    get() = when (this) {
        GalleryWidth.Compact -> 2
        GalleryWidth.Medium -> 3
        GalleryWidth.Expanded -> 5
    }
/**
 * 在根部量一次可用宽度并下发。整棵树的断点只在这里算一次，
 * 页面里不要再各自 `BoxWithConstraints` 判宽度，避免嵌套测量。
 */
@Composable
fun GalleryWidthProvider(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = when {
            maxWidth < 600.dp -> GalleryWidth.Compact
            maxWidth < 1000.dp -> GalleryWidth.Medium
            else -> GalleryWidth.Expanded
        }
        CompositionLocalProvider(LocalGalleryWidth provides width) { content() }
    }
}
/**
 * 单列阅读容器：内容居中、限宽、左右按断点留白。
 * 用于设置、法务这类以文字为主的页面。
 *
 * 调用方只传**墙面背景**这类不参与测量的修饰符；滚动与留白都在内部处理。
 * （`fillMaxSize()` 必须排在 `verticalScroll` 之前——反过来会把高度钉死，页面就滚不动了。）
 */
@Composable
fun ReadingColumn(
    modifier: Modifier = Modifier,
    verticalPadding: Dp = 24.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val width = LocalGalleryWidth.current
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = width.readingMaxWidth)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = width.pagePadding)
                .padding(vertical = verticalPadding),
            content = content
        )
    }
}
