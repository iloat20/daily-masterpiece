package com.dailymasterpiece.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailymasterpiece.app.BuildConfig
import com.dailymasterpiece.app.ui.common.SectionHeader
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.theme.GoogleSans
import com.dailymasterpiece.app.ui.theme.LocalThemeColors

/**
 * The paperwork behind the wall: what the code is licensed under, which
 * museum every picture came from, and what the app does with your data.
 *
 * It is a screen rather than a link because nothing here needs a browser —
 * the reader can check a credit while standing in front of the painting, and
 * the wording is the same as NOTICE.md / PRIVACY.md in the repository.
 */
private data class MuseumCredit(
    val name: String,
    val english: String,
    val rights: String,
    /** Closed-licence halls are flagged so the credit is not mistaken for CC0. */
    val open: Boolean = true
)

private val MUSEUMS = listOf(
    MuseumCredit("克利夫兰艺术博物馆", "Cleveland Museum of Art", "Open Access · 公有领域 CC0"),
    MuseumCredit("维多利亚与阿尔伯特博物馆", "Victoria and Albert Museum", "公有领域图像可免费使用 · API 限非商业"),
    MuseumCredit("荷兰国立博物馆", "Rijksmuseum", "公有领域作品 Public Domain / CC0"),
    MuseumCredit("华盛顿国家美术馆", "National Gallery of Art", "Open Access · CC0"),
    MuseumCredit("盖蒂博物馆", "The J. Paul Getty Museum", "Open Content · CC BY 4.0（署名）"),
    MuseumCredit("丹麦国立美术馆", "Statens Museum for Kunst", "SMK Open · 公有领域 CC0（探索页已撤下；每日 25 件待轮换）"),
    MuseumCredit("明尼阿波利斯艺术学院", "Minneapolis Institute of Art", "公有领域作品 CC0"),
    MuseumCredit("大都会艺术博物馆", "The Metropolitan Museum of Art", "Open Access CC0 · 每日 6 件 + 探索页展厅，图片走 API 端点"),
    MuseumCredit("瑞典国立博物馆", "Nationalmuseum", "公有领域图像 · 仅收 PD 油画"),
    MuseumCredit("故宫博物院", "The Palace Museum", "版权归故宫博物院 · 个人研习引用", open = false),
    MuseumCredit("特列季亚科夫画廊", "The State Tretyakov Gallery", "版权归馆方 · 个人研习引用", open = false)
)

@Composable
fun LegalScreen(onBack: () -> Unit) {
    val c = LocalThemeColors.current
    Column(
        Modifier.fillMaxSize().background(galleryBrush(c.wall, c.surface))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = onBack,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) { Text("‹ 返回", color = c.accent, fontSize = 12.sp) }
            Spacer(Modifier.width(12.dp))
            Text("许可与隐私", color = c.muted, fontSize = 12.sp, letterSpacing = 2.sp)
        }
        Spacer(Modifier.height(14.dp))
        Text("许可 · 归因 · 隐私", color = c.ink, fontSize = 24.sp, fontFamily = GoogleSans, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Text("LICENSES · CREDITS · PRIVACY", color = c.muted, fontSize = 8.sp, letterSpacing = 2.5.sp)

        SectionHeader("代码许可", "MIT · 只覆盖代码与原创文字")
        Panel {
            Body(
                "本应用的源代码、策展文案、诗词选句与界面设计以 MIT 许可发布：" +
                    "可自由使用、修改、分发，保留版权声明即可，不提供任何担保。"
            )
            Body(
                "MIT 不覆盖图像与馆方元数据，也不覆盖据馆方文本改写的作品小史——它们归各馆所有，见下一节。完整文本在仓库 LICENSE。",
                accent = true
            )
            Body(
                "本项目不用于商业用途，仅供个人学习与研究：不上架应用商店、不收费、不接广告。" +
                    "MIT 本身不限制他人商业使用，这句只是本项目的定位说明。"
            )
        }

        SectionHeader("馆藏来源", "逐馆归因 · 图像版权归各馆")
        Panel {
            MUSEUMS.forEachIndexed { index, museum ->
                Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                    Text(museum.name, color = c.ink, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                    Text(museum.english, color = c.muted, fontSize = 8.5.sp, letterSpacing = 0.6.sp)
                    Spacer(Modifier.height(2.dp))
                    Text(museum.rights, color = if (museum.open) c.muted else c.seal, fontSize = 9.5.sp)
                }
                if (index != MUSEUMS.lastIndex) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.matte.copy(alpha = 0.18f)))
                }
            }
        }

        SectionHeader("数据集", "随包 JSON + 43 张封面 + 10 张博物馆门图")
        Panel {
            Body("七个 JSON 只存公开元数据（标题、作者、年代、馆名）与指向馆方服务器的 URL，图像在运行时直接向各馆 CDN 请求。")
            Body("365 条作品小史中，322 条据馆方公开文本改写：华盛顿国家美术馆 157 条（流传与展览记录，CC0）、克利夫兰 89 条（说明与流传记录，CC0）、盖蒂 26 条（策展说明，CC BY 4.0，需署名 The J. Paul Getty Museum）、丹麦国立美术馆 25 条（SMK Open，CC0）、荷兰国立博物馆 10 条（馆方说明，CC0）、V&A 9 条（object history，限非商业）、特列季亚科夫画廊 6 条（馆方文本，仅个人研习）。它们不是馆方官方译文；其余 43 条为项目原创的观看提示。")
            Body("另有 43 张 256px 封面随包（约 0.8 MB），让特展条在首次启动或离线时也有画面；它们只作占位，正式展墙图仍走网络。其中故宫两件版权归馆方，仅作个人非商业使用。")
            Body("探索页搜索框下另有 10 张 360px 博物馆入口图（约 0.27 MB），十家馆各一张代表作，冷启动与离线首帧可见；其中瑞典国立博物馆的本地索引仅 187 件，低于 500 件的内容门槛，不设入口，但仍保留在全馆检索中。故宫与特列季亚科夫两张版权归馆方，仅作个人研习。")
            Body("探索页九馆首屏为 191 条策展名作（Cleveland / V&A / Getty / NGA / 故宫 / Mia 各 24，特列季亚科夫 23 加馆藏 1882 复作，Rijks 18、Met 6）；Rijks 与 Met 不足 24 的部分由馆方高亮实时补足。V&A 的 9 件 API 补项沿用公有领域图像、API 非商业；Getty 条目为 CC BY 4.0；故宫与特列季亚科夫为馆方版权，仅个人研习。")
            Body("每日 365 条与特展 12 展（各展 23–88 件、共 592 件）由脚本纯离线生成；华盛顿国家美术馆的 2,916 条索引来自其开放数据（CC0），瑞典国立 187 条来自馆方对象页，只保留 PD 油画。")
            Body("古典诗词早已进入公有领域，选句与配对为本项目原创。", accent = true)
        }

        SectionHeader("隐私", "不收集任何个人信息")
        Panel {
            Body("没有账号、没有广告、没有统计或崩溃上报 SDK，也没有属于本项目的服务器。异常只写进本机日志。")
            PermissionLine("INTERNET", "向各馆取元数据与图片；不携带 Cookie、设备标识或广告 ID")
            PermissionLine("ACCESS_NETWORK_STATE", "只读「是否计费网络」一个布尔值，用于在移动数据下暂停特展预告缓存")
            PermissionLine("POST_NOTIFICATIONS", "每日一条本地通知，由本机调度，不经过推送服务器")
            PermissionLine("WAKE_LOCK", "WorkManager 调度每日推送与小组件换日任务时短暂持有，任务结束即释放")
            PermissionLine("RECEIVE_BOOT_COMPLETED", "本项目 + WorkManager：重启后恢复本机的每日推送与换日闹钟，不随开机自启界面")
            PermissionLine("FOREGROUND_SERVICE", "WorkManager 长任务的前台服务声明，本项目不常驻前台")
            PermissionLine("相册", "只在你点「保存」时写入 Pictures/每日一画/，不读取其他照片")
            Spacer(Modifier.height(4.dp))
            Body("详情见仓库 PRIVACY.md。", accent = true)
        }

        SectionHeader("开源组件", "Apache-2.0 · OFL 1.1")
        Panel {
            Body("Kotlin · kotlinx.coroutines · kotlinx.serialization · Jetpack Compose（UI / Material 3）· Navigation 3 · Room · DataStore · WorkManager · Glance · Coil 3 · OkHttp 5 · Retrofit 3。")
            Body("各项目的完整许可文本见其官方仓库。")
            Body("界面字体 Google Sans Flex 以 SIL Open Font License 1.1 随包，版权归 Google；中文字形由系统字体补足。")
        }

        Spacer(Modifier.height(14.dp))
        Text(
            "每日一画 v${BuildConfig.VERSION_NAME} · 仅供个人学习 · 不商用 · 与上述任何机构无隶属或合作关系",
            color = c.muted, fontSize = 9.5.sp, lineHeight = 14.sp
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Body(text: String, accent: Boolean = false) {
    val c = LocalThemeColors.current
    Text(
        text,
        color = if (accent) c.accent else c.muted,
        fontSize = 11.sp,
        lineHeight = 17.sp,
        modifier = Modifier.padding(vertical = 5.dp)
    )
}

@Composable
private fun PermissionLine(permission: String, detail: String) {
    val c = LocalThemeColors.current
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(permission, color = c.ink, fontSize = 11.sp, fontFamily = GoogleSans)
        Text(detail, color = c.muted, fontSize = 10.sp, lineHeight = 15.sp)
    }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    val c = LocalThemeColors.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(c.surface)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) { content() }
}

