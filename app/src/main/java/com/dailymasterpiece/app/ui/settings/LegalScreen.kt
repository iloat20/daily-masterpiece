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
import com.dailymasterpiece.app.ui.common.ReadingColumn
import com.dailymasterpiece.app.ui.common.galleryBrush
import com.dailymasterpiece.app.ui.theme.GalleryType
import com.dailymasterpiece.app.ui.theme.GoogleSans
import com.dailymasterpiece.app.ui.theme.LocalThemeColors
private data class MuseumCredit( val name: String, val english: String, val rights: String, val open: Boolean = true )
private val MUSEUMS = listOf( MuseumCredit("克利夫兰艺术博物馆", "Cleveland Museum of Art", "Open Access · 公有领域 CC0"), MuseumCredit("维多利亚与阿尔伯特博物馆", "Victoria and Albert Museum", "公有领域图像可免费使用 · API 限非商业"),
    MuseumCredit("荷兰国立博物馆", "Rijksmuseum", "公有领域作品 Public Domain / CC0"), MuseumCredit("华盛顿国家美术馆", "National Gallery of Art", "Open Access · CC0"),
    MuseumCredit("盖蒂博物馆", "The J. Paul Getty Museum", "Open Content · CC BY 4.0（署名）"), MuseumCredit("丹麦国立美术馆", "Statens Museum for Kunst", "SMK Open · 公有领域 CC0（每日 25 件 + 探索展厅）"),
    MuseumCredit("明尼阿波利斯艺术学院", "Minneapolis Institute of Art", "公有领域作品 CC0"), MuseumCredit("大都会艺术博物馆", "The Metropolitan Museum of Art", "Open Access CC0 · 每日 6 件 + 探索页展厅，图片走 API 端点"),
    MuseumCredit("史密森尼美国艺术博物馆", "Smithsonian American Art Museum", "Open Access · CC0（需配置 API Key）"),
    MuseumCredit("瑞典国立博物馆", "Nationalmuseum", "公有领域图像 · 仅收 PD 油画"), MuseumCredit("耶鲁大学美术馆 / 英国艺术中心", "Yale University Art Gallery / Yale Center for British Art", "公有领域图像 · 逐件 Rights"),
    MuseumCredit("故宫博物院", "The Palace Museum", "版权归故宫博物院 · 个人研习引用", open = false),
    MuseumCredit("特列季亚科夫画廊", "The State Tretyakov Gallery", "版权归馆方 · 个人研习引用", open = false),
    MuseumCredit("施泰德美术馆", "Städel Museum", "公有领域图像 · 元数据 CC0"),
    MuseumCredit("伦敦国家美术馆", "The National Gallery", "CC BY-NC-ND 4.0 · 非商业、禁止裁切", open = false),
    MuseumCredit("普希金造型艺术博物馆", "Pushkin State Museum of Fine Arts", "馆方版权 · 非商业、≤800px、须回链", open = false),
    MuseumCredit("卢浮宫博物馆", "Musée du Louvre", "馆方版权 · 仅私人研习 · 公网分发须 Rmn-GP 授权", open = false),
    MuseumCredit("惠特尼美国艺术博物馆", "Whitney Museum of American Art", "馆方与艺术家版权 · 个人研习引用", open = false),
    MuseumCredit("巴伐利亚州立绘画收藏馆", "Bayerische Staatsgemäldesammlungen · Pinakothek", "CC BY-SA 3.0 · 需署名馆方"),
    MuseumCredit("那不勒斯卡波迪蒙特博物馆", "Museo Nazionale di Capodimonte · Naples", "Web Gallery of Art 图像 · 个人研习、不得再分发", open = false),
    MuseumCredit("艾尔米塔什博物馆（冬宫）", "State Hermitage Museum · St. Petersburg", "Web Gallery of Art 图像 · 仅个人研习（仅检索）", open = false),
    MuseumCredit("普拉多博物馆", "Museo Nacional del Prado · Madrid", "Web Gallery of Art 图像 · 仅个人研习（仅检索）", open = false),
    MuseumCredit("乌菲齐美术馆", "Gallerie degli Uffizi · Florence", "Web Gallery of Art 图像 · 仅个人研习（仅检索）", open = false),
    MuseumCredit("柏林国家博物馆", "Staatliche Museen zu Berlin", "Web Gallery of Art 图像 · 仅个人研习（仅检索）", open = false),
    MuseumCredit("奥赛博物馆", "Musée d'Orsay · Paris", "Web Gallery of Art 图像 · 仅个人研习（仅检索）", open = false),
    MuseumCredit("维也纳艺术史博物馆", "Kunsthistorisches Museum · Vienna", "Web Gallery of Art 图像 · 仅个人研习（仅检索）", open = false),
    MuseumCredit("提森-博内米萨博物馆", "Museo Nacional Thyssen-Bornemisza · Madrid", "Web Gallery of Art 图像 · 仅个人研习（仅检索）", open = false),
    MuseumCredit("威尼斯学院美术馆", "Gallerie dell'Accademia · Venice", "Web Gallery of Art 图像 · 仅个人研习（仅检索）", open = false),
    MuseumCredit("皮蒂宫（帕拉蒂娜画廊）", "Galleria Palatina, Palazzo Pitti · Florence", "Web Gallery of Art 图像 · 仅个人研习（仅检索）", open = false),
    MuseumCredit("德累斯顿历代大师画廊", "Gemäldegalerie Alte Meister · Dresden", "Web Gallery of Art 图像 · 仅个人研习（仅检索）", open = false),
    MuseumCredit("布雷拉画廊", "Pinacoteca di Brera · Milan", "Web Gallery of Art 图像 · 仅个人研习（仅检索）", open = false),
    MuseumCredit("波士顿美术博物馆", "Museum of Fine Arts · Boston", "Web Gallery of Art 图像 · 仅个人研习（仅检索）", open = false),
    MuseumCredit("博尔盖塞美术馆", "Galleria Borghese · Rome", "Web Gallery of Art 图像 · 仅个人研习（仅检索）", open = false),
    MuseumCredit("芝加哥艺术博物馆", "Art Institute of Chicago", "Web Gallery of Art 图像 · 仅个人研习（仅检索）", open = false),
    MuseumCredit("莫瑞泰斯皇家美术馆", "Mauritshuis · The Hague", "Web Gallery of Art 图像 · 仅个人研习（仅检索）", open = false),
    MuseumCredit("梵高博物馆", "Van Gogh Museum · Amsterdam", "Web Gallery of Art 图像 · 仅个人研习（仅检索）", open = false) )
@Composable
fun LegalScreen(onBack: () -> Unit) {
    val c = LocalThemeColors.current
    ReadingColumn(Modifier.background(galleryBrush(c.wall, c.surface))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton( onClick = onBack, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 6.dp)
            ) { Text("‹ 返回", color = c.accent, style = GalleryType.action) }
            Spacer(Modifier.width(14.dp))
            Text("许可与隐私", color = c.muted, style = GalleryType.label) }
        Spacer(Modifier.height(18.dp))
        Text("许可 · 归因 · 隐私", color = c.ink, style = GalleryType.display, letterSpacing = 2.sp)
        Spacer(Modifier.height(6.dp))
        Text("LICENSES · CREDITS · PRIVACY", color = c.muted, style = GalleryType.label)
        SectionHeader("代码许可", subtitle = "MIT · 只覆盖代码与原创文字")
        Panel {
            Body( "本应用的源代码、策展文案、诗词选句与界面设计以 MIT 许可发布：" + "可自由使用、修改、分发，保留版权声明即可，不提供任何担保。" )
            Body( "MIT 不覆盖图像与馆方元数据，也不覆盖据馆方文本改写的作品小史——它们归各馆所有，见下一节。完整文本在仓库 LICENSE。", accent = true )
            Body( "本项目不用于商业用途，仅供个人学习与研究：不上架应用商店、不收费、不接广告。" + "MIT 本身不限制他人商业使用，这句只是本项目的定位说明。"
            ) }
        SectionHeader("馆藏来源", subtitle = "逐馆归因 · 图像版权归各馆")
        Panel {
            MUSEUMS.forEachIndexed { index, museum ->
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Text(museum.name, color = c.ink, style = GalleryType.item)
                    Spacer(Modifier.height(3.dp))
                    Text(museum.english, color = c.muted, style = GalleryType.footnote, letterSpacing = 0.6.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(museum.rights, color = if (museum.open) c.muted else c.sealInk, style = GalleryType.footnote) }
                if (index != MUSEUMS.lastIndex) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.hairline)) } } }
        SectionHeader("数据集", subtitle = "随包 JSON + 44 张封面 + 20 张博物馆门图")
        Panel {
            Body("十六个 JSON 只存公开元数据（标题、作者、年代、馆名）与指向馆方或图片来源服务器的 URL，图像在运行时直接向各馆 CDN 请求。")
            Body("每日 365 条作品简介（展签与观看小记）以及 12 个流派特展的标题、导语与短句，全部为本项目原创，随 MIT 发布；作品元数据来自各馆开放数据，图像权利逐馆见下文。2.18 及更早版本曾随包 310 条据馆方文本改写的作品小史，这些段落已不再进入数据集。")
            Body("另有 44 张 256px 封面随包（约 347 KB），让特展条在首次启动或离线时也有画面；它们只作占位，正式展墙图仍走网络。其中故宫两件版权归馆方，仅作个人非商业使用。")
            Body("探索页搜索框下另有 20 张 360px 博物馆入口图（WebP 约 321 KB），注册的二十家馆各一张代表作，冷启动与离线首帧可见。博物馆准入不再看馆藏规模：只要馆里有画就设门，瑞典国立 187 件、普希金 55 件、卢浮宫 560 件、卡波迪蒙特 66 件同样有入口。另有 16 家知名博物馆（艾尔米塔什/冬宫、普拉多、乌菲齐、柏林国家博物馆、奥赛、维也纳艺术史博物馆、提森-博内米萨、威尼斯学院美术馆、皮蒂宫、德累斯顿历代大师画廊、布雷拉、波士顿美术博物馆、博尔盖塞、芝加哥艺术博物馆、莫瑞泰斯、梵高博物馆）只参与全馆检索、不设门图，索引同样来自 Web Gallery of Art（约 3,200 件）。史密森尼在未配置 API Key 时只隐藏入口；耶鲁在 LUX 被 WAF 拦截时改用 24 件随包精选索引。故宫、特列季亚科夫、普希金、卢浮宫与惠特尼版权归馆方或艺术家，仅作个人研习；那不勒斯卡波迪蒙特博物馆的图像来自 Web Gallery of Art（wga.hu），其条款只允许教育与个人用途、未经授权不得再分发：应用仅热链其图像 URL 并回链作品页，全链路标为仅个人研习；施泰德为公有领域图像、元数据 CC0；巴伐利亚州立绘画收藏馆的图像为 CC BY-SA 3.0，署名 Bayerische Staatsgemäldesammlungen；伦敦国家美术馆图像按 CC BY-NC-ND 4.0 供非商业展示，须署名 Photo © The National Gallery, London。卢浮宫 cgu 只允许私人语境与科研教学用途、公网分发须 Rmn-GP 书面授权：入口与检索结果展示馆方图像并回链条目永久链接，商业用途须另获 Rmn-GP 书面授权。")
            Body("探索页九家策展馆首屏共 191 条名作（施泰德、普希金走随包索引，另计）（Cleveland / V&A / Getty / NGA / 故宫 / Mia 各 24，特列季亚科夫 23 加馆藏 1882 复作，Rijks 18、Met 6）；瑞典国立、史密森尼与耶鲁由随包索引或馆方 API 提供首屏。Rijks 与 Met 不足 24 的部分由馆方高亮实时补足。V&A 的 9 件 API 补项沿用公有领域图像、API 非商业；Getty 条目为 CC BY 4.0；故宫与特列季亚科夫为馆方版权，仅个人研习。")
            Body("每日 365 条与特展 12 展（各展 36 件、共 432 件，全年不重复）由脚本纯离线生成；特展从随包的各馆索引与每日数据中按流派与年代选件，逐张探测图片可达后才挂上。华盛顿国家美术馆的 2,916 条索引来自其开放数据（CC0），伦敦国家美术馆 2,606 条与施泰德 697 条来自馆方开放索引，瑞典国立 187 条只保留 PD 油画；惠特尼 1,000 条与巴伐利亚 1,000 条来自馆方检索接口，卡波迪蒙特 66 条来自 Web Gallery of Art 公开目录（仅个人研习），逐张核验图像后随包；另有十六家仅检索馆的 3,209 条全部来自同一 WGA 公开目录（仅个人研习），逐件校验图页路径并抽样核验图片。")
            Body("古典诗词早已进入公有领域，选句与配对为本项目原创。", accent = true) }
        SectionHeader("隐私", subtitle = "不收集任何个人信息")
        Panel {
            Body("没有账号、没有广告、没有统计或崩溃上报 SDK，也没有属于本项目的服务器。异常只写进本机日志。")
            PermissionLine("INTERNET", "向各馆取元数据与图片；不携带 Cookie、设备标识或广告 ID")
            PermissionLine("ACCESS_NETWORK_STATE", "只读「是否计费网络」一个布尔值，用于在移动数据下暂停特展预告缓存")
            PermissionLine("POST_NOTIFICATIONS", "每日一条本地通知，由本机调度，不经过推送服务器")
            PermissionLine("WRITE_EXTERNAL_STORAGE", "仅 Android 8–9：保存到相册前请求；Android 10+ 走分区存储，不声明也不申请")
            PermissionLine("WAKE_LOCK", "WorkManager 调度每日推送与小组件换日任务时短暂持有，任务结束即释放")
            PermissionLine("RECEIVE_BOOT_COMPLETED", "本项目 + WorkManager：重启后恢复本机的每日推送与换日闹钟，不随开机自启界面")
            PermissionLine("FOREGROUND_SERVICE", "WorkManager 长任务的前台服务声明，本项目不常驻前台")
            PermissionLine("相册", "只在你点「保存」时写入 Pictures/每日一画/，不读取其他照片")
            Spacer(Modifier.height(4.dp))
            Body("详情见仓库 PRIVACY.md。", accent = true) }
        SectionHeader("开源组件", subtitle = "Apache-2.0 · OFL 1.1")
        Panel {
            Body("Kotlin · kotlinx.coroutines · kotlinx.serialization · Jetpack Compose（UI / Material 3）· Navigation 3 · Room · DataStore · WorkManager · Glance · Coil 3 · OkHttp 5 · Retrofit 3。")
            Body("各项目的完整许可文本见其官方仓库。")
            Body("界面字体 Google Sans Flex 以 SIL Open Font License 1.1 随包，版权归 Google；中文字形由系统字体补足。") }
        Spacer(Modifier.height(20.dp))
        Text(
            "每日一画 v${BuildConfig.VERSION_NAME} · 仅供个人学习 · 不商用 · 与上述任何机构无隶属或合作关系", color = c.muted, style = GalleryType.footnote, lineHeight = 15.sp )
        Spacer(Modifier.height(28.dp)) } }
@Composable
private fun Body(text: String, accent: Boolean = false) {
    val c = LocalThemeColors.current
    Text( text, color = if (accent) c.accent else c.ink.copy(alpha = 0.82f), style = GalleryType.body, modifier = Modifier.padding(vertical = 7.dp)
    ) }
@Composable
private fun PermissionLine(permission: String, detail: String) {
    val c = LocalThemeColors.current
    Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
        Text(permission, color = c.ink, style = GalleryType.label)
        Spacer(Modifier.height(4.dp))
        Text(detail, color = c.muted, style = GalleryType.footnote, lineHeight = 16.sp) } }
@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    val c = LocalThemeColors.current
    Column( Modifier.fillMaxWidth().clip(RoundedCornerShape(2.dp)).background(c.plate).padding(horizontal = 18.dp, vertical = 6.dp)
    ) { content() } }
