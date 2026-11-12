package com.dailymasterpiece.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dailymasterpiece.app.DailyApp
import com.dailymasterpiece.app.data.repo.AppTheme
import com.dailymasterpiece.app.data.repo.Quality
import com.dailymasterpiece.app.ui.theme.Archive
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
import com.dailymasterpiece.app.ui.theme.Mineral
import com.dailymasterpiece.app.ui.theme.Nocturne
import com.dailymasterpiece.app.ui.vmFactory

private data class ThemeOption(val theme: AppTheme, val name: String, val desc: String, val wall: Color, val accent: Color)
private val THEME_OPTIONS = listOf(
    ThemeOption(AppTheme.NOCTURNE, "墨色展厅", "夜访美术馆", Nocturne.wall, Nocturne.accent),
    ThemeOption(AppTheme.ARCHIVE, "纸本档案", "东方图录", Archive.wall, Archive.accent),
    ThemeOption(AppTheme.MINERAL, "青绿山水", "千里江山", Mineral.wall, Mineral.accent)
)
private val TIMES = listOf("07:00", "08:00", "09:00", "20:00")
private val QUALITIES = listOf(Quality.ORIGINAL to "原图（最高清）", Quality.LARGE to "高清（约2000px）", Quality.SMALL to "省流（约800px）")

@Composable
fun SettingsScreen() {
    val container = (LocalContext.current.applicationContext as DailyApp).container
    val vm: SettingsViewModel = viewModel(factory = vmFactory { SettingsViewModel(container.settings) })
    val theme by vm.theme.collectAsState()
    val push by vm.pushEnabled.collectAsState()
    val time by vm.pushTime.collectAsState()
    val quality by vm.quality.collectAsState()
    val c = LocalThemeColors.current

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("设置", color = c.accent, fontSize = 20.sp, fontFamily = FontFamily.Serif)

        SectionTitle("每日推送")
        Panel {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("每日名画 + 诗句", color = c.ink, fontSize = 13.sp)
                    Text("本地通知，无需联网", color = c.muted, fontSize = 10.sp)
                }
                Switch(checked = push, onCheckedChange = vm::setPushEnabled)
            }
            if (push) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("推送时间", color = c.ink, fontSize = 13.sp)
                    Selector(current = time, options = TIMES.map { it to it }, onSelect = vm::setPushTime)
                }
            }
        }

        SectionTitle("馆藏主题")
        Panel {
            THEME_OPTIONS.forEach { opt ->
                val on = opt.theme == theme
                Row(
                    Modifier.fillMaxWidth().clickable { vm.setTheme(opt.theme) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)).background(opt.wall).border(1.dp, opt.accent, RoundedCornerShape(6.dp)))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(opt.name, color = c.ink, fontSize = 13.sp, fontFamily = FontFamily.Serif)
                        Text(opt.desc, color = c.muted, fontSize = 10.sp)
                    }
                    if (on) Text("✓", color = c.accent, fontSize = 16.sp)
                }
            }
        }

        SectionTitle("下载")
        Panel {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("默认画质", color = c.ink, fontSize = 13.sp)
                Selector(current = QUALITIES.first { it.first == quality }.second, options = QUALITIES.map { it.first.name to it.second }, onSelect = { name -> vm.setQuality(Quality.valueOf(name)) })
            }
        }

        SectionTitle("关于")
        Panel {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text("每日名画 v1.0", color = c.ink, fontSize = 13.sp)
                Text("公共领域名画与诗词精选", color = c.muted, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = LocalThemeColors.current.muted, fontSize = 10.sp, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    val c = LocalThemeColors.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surface)
            .border(1.dp, c.muted.copy(alpha = 0.3f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp)
    ) { content() }
}

@Composable
private fun Selector(current: String, options: List<Pair<String, String>>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val c = LocalThemeColors.current
    Box {
        TextButton(onClick = { expanded = true }) { Text(current, color = c.accent, fontSize = 12.sp) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, label) ->
                DropdownMenuItem(text = { Text(label, fontSize = 12.sp) }, onClick = { expanded = false; onSelect(value) })
            }
        }
    }
}
