package com.dailymasterpiece.app.ui.theme
import androidx.compose.ui.graphics.Color
/**
 * 展厅配色——全应用只有这一套「暗厅」。
 *
 * 设计目标是**沉浸式看画**：墙面压到近黑，画作是屏幕上唯一的亮源。真实美术馆的暗厅
 * 就是这样——房间退到看不见，只有洗墙灯把画打亮，展签只是墙上一块不反光的纸。
 *
 * 规则是「越靠近画越亮，越靠近界面越暗」：
 * - `wall` 近黑的中性暖灰，色度 0.008，肉眼看不出色相；
 * - `matBoard` / `frame` 比墙面更暗，装裱不与画争亮度，只留一道极淡的边线；
 * - `ink` 暖白，正文对比度 14–15:1；`muted` 仍高于 5.6:1，读得清但不抢眼；
 * - `accent` 降饱和的哑光黄铜，色度 0.18，只做文字强调，**不做任何填充**；
 * - `seal` 是印章底色（压得住白字），`sealInk` 是同色相的文字版。
 *
 * 约定（不要破坏）：
 * - `matte` 永远是中性暖灰的发丝线色，**不能等于 accent**。
 * - 文字层级只有 `ink` / `muted` / `accent` 三个角色，不要再用透明度叠出第四档
 *   （`muted.copy(alpha = 0.7f)` 在深色底上只有 3.6:1，低于 AA）。
 * - `plate` 只比墙面亮 4%，靠投影而不是靠色差与墙分开。
 */
data class ThemeColors(
    val wall: Color,
    val surface: Color,
    val ink: Color,
    val muted: Color,
    val accent: Color,
    val seal: Color,
    val onAccent: Color,
    val frame: Color,
    val matte: Color,
    val matBoard: Color,
    /** 展签底：只比墙面亮一档，让展签读起来是「贴在墙上的纸」而不是浮起的卡片。 */
    val plate: Color,
    /** 发丝分隔线（已含 alpha，直接用）。 */
    val hairline: Color,
    /** 画框投影色。 */
    val shadow: Color,
    /** 印章色相的文字版，用于版权 / 警示小字（≥4.5:1）。 */
    val sealInk: Color
)

/**
 * 暗厅：近黑的墙 + 洗墙灯下的画。
 *
 * 这是全应用唯一的主题。主题切换已整体移除——沉浸感依赖一个稳定的暗环境，
 * 让用户随时把画换成纸本或青绿，会打断「站在画前」这件事。
 */
val Gallery = ThemeColors(
    wall = Color(0xFF0D0C0B),
    surface = Color(0xFF161513),
    ink = Color(0xFFE8E3D9),
    muted = Color(0xFF948E84),
    accent = Color(0xFFA8957A),
    seal = Color(0xFF8A4A3D),
    onAccent = Color(0xFF141210),
    frame = Color(0xFF050404),
    matte = Color(0xFF7C766D),
    matBoard = Color(0xFF090807),
    plate = Color(0xFF131210),
    hairline = Color(0x14E8E3D9),
    shadow = Color(0xFF000000),
    sealInk = Color(0xFFC08A7C)
)
