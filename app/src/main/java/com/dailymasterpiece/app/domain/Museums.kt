package com.dailymasterpiece.app.domain
object Museums {
    const val CLEVELAND = "克利夫兰艺术博物馆"
    const val MET = "大都会艺术博物馆"
    const val VA = "维多利亚与阿尔伯特博物馆"
    const val RIJKS = "荷兰国立博物馆"
    const val GETTY = "盖蒂博物馆"
    const val SMK = "丹麦国立美术馆"
    const val DPM = "故宫博物院"
    const val NGA = "华盛顿国家美术馆"
    const val SI = "史密森尼艺术博物馆"
    const val MIA = "明尼阿波利斯艺术学院"
    const val TRETYAKOV = "特列季亚科夫画廊"
    const val NATIONALMUSEUM = "瑞典国立博物馆"
    const val YALE = "耶鲁大学美术馆 / 英国艺术中心"
    const val STAEDEL = "施泰德美术馆"
    const val PUSHKIN = "普希金造型艺术博物馆"
    const val LOUVRE = "卢浮宫博物馆"
    const val NGL = "伦敦国家美术馆"
    const val WHITNEY = "惠特尼美国艺术博物馆"
    const val PINAKOTHEK = "巴伐利亚州立绘画收藏馆"
    const val CAPODIMONTE = "那不勒斯卡波迪蒙特博物馆"
    const val HERMITAGE = "艾尔米塔什博物馆（冬宫）"
    const val PRADO = "普拉多博物馆"
    const val UFFIZI = "乌菲齐美术馆"
    const val SMB = "柏林国家博物馆"
    const val ORSAY = "奥赛博物馆"
    const val KHM = "维也纳艺术史博物馆"
    const val THYSSEN = "提森-博内米萨博物馆"
    const val ACCADEMIA = "威尼斯学院美术馆"
    const val PITTI = "皮蒂宫（帕拉蒂娜画廊）"
    const val DRESDEN = "德累斯顿历代大师画廊"
    const val BRERA = "布雷拉画廊"
    const val MFA = "波士顿美术博物馆"
    const val BORGHESE = "博尔盖塞美术馆"
    const val ARTIC = "芝加哥艺术博物馆"
    const val MAURITSHUIS = "莫瑞泰斯皇家美术馆"
    const val VANGOGH = "梵高博物馆"
    const val OPEN_ACCESS = "开放馆藏"
    const val DAILY = "每日一画"
    private val byIdPrefix = mapOf( "cleveland" to CLEVELAND, "met" to MET, "va" to VA, "rijks" to RIJKS, "getty" to GETTY, "smk" to SMK, "dpm" to DPM, "nga" to NGA, "ngaidx" to NGA, "si" to SI, "mia" to MIA,
        "tretyakov" to TRETYAKOV, "yale" to YALE, "nationalmuseum" to NATIONALMUSEUM, "daily" to DAILY,
        "staedel" to STAEDEL, "pushkin" to PUSHKIN, "louvre" to LOUVRE, "ngl" to NGL,
        "whitney" to WHITNEY, "pinakothek" to PINAKOTHEK, "capodimonte" to CAPODIMONTE,
        "hermitage" to HERMITAGE, "prado" to PRADO, "uffizi" to UFFIZI, "smb" to SMB, "orsay" to ORSAY,
        "khm" to KHM, "thyssen" to THYSSEN, "accademia" to ACCADEMIA, "pitti" to PITTI, "dresden" to DRESDEN,
        "brera" to BRERA, "mfa" to MFA, "borghese" to BORGHESE, "artic" to ARTIC, "mauritshuis" to MAURITSHUIS,
        "vangogh" to VANGOGH )
    fun forId(id: String): String {
        if (!id.contains('-')) return CLEVELAND
        val prefix = id.substringBefore('-')
        val key = if (prefix == "famous") id.removePrefix("famous-").substringBefore('-') else prefix
        return byIdPrefix[key] ?: OPEN_ACCESS }
    fun rightsForId(id: String): String = when (forId(id)) {
        GETTY -> "CC BY 4.0 · 需署名"
        VA -> "公有领域图像 · API 限非商业"
        YALE -> "公有领域 · 逐件 Rights"
        DPM, TRETYAKOV, PUSHKIN, LOUVRE, WHITNEY -> "馆方版权 · 仅个人研习"
        NGL -> "CC BY-NC-ND 4.0 · 需署名 The National Gallery, London"
        PINAKOTHEK -> "CC BY-SA 3.0 · 需署名 Bayerische Staatsgemäldesammlungen"
        CAPODIMONTE, HERMITAGE, PRADO, UFFIZI, SMB, ORSAY, KHM, THYSSEN, ACCADEMIA, PITTI, DRESDEN,
        BRERA, MFA, BORGHESE, ARTIC, MAURITSHUIS, VANGOGH -> "Web Gallery of Art 图像 · 仅个人研习"
        NATIONALMUSEUM -> "公有领域图像 · Nationalmuseum"
        STAEDEL -> "CC0 元数据 · 公有领域图像"
        CLEVELAND, MET, RIJKS, NGA, SMK, SI, MIA -> "开放数据 · CC0"
        else -> "开放数据 · 权利见馆方" }
    fun isOpenAccess(id: String): Boolean = when (forId(id)) {
        DPM, TRETYAKOV, PUSHKIN, LOUVRE, WHITNEY, CAPODIMONTE, HERMITAGE, PRADO, UFFIZI, SMB, ORSAY, KHM,
        THYSSEN, ACCADEMIA, PITTI, DRESDEN, BRERA, MFA, BORGHESE, ARTIC, MAURITSHUIS, VANGOGH, OPEN_ACCESS -> false
        else -> true }
    private val WGA_PREFIXES = setOf( "capodimonte", "hermitage", "prado", "uffizi", "smb", "orsay", "khm",
        "thyssen", "accademia", "pitti", "dresden", "brera", "mfa", "borghese", "artic", "mauritshuis", "vangogh" )
    /** 条款要求回链条目永久链接的来源（卢浮宫/Rmn-GP、WGA 图片源）；其余无此要求返回 null。 */
    fun sourceUrlFor(id: String): String? = when {
        id.startsWith("louvre-") -> "https://collections.louvre.fr/ark:/53355/" + id.removePrefix("louvre-")
        id.startsWith("whitney-") -> "https://whitney.org/collection/works/" + id.removePrefix("whitney-")
        id.startsWith("pinakothek-") -> "https://www.sammlung.pinakothek.de/en/artwork/" + id.removePrefix("pinakothek-")
        id.substringBefore('-') in WGA_PREFIXES -> "https://www.wga.hu/html/" + id.substringAfter('-').replace('.', '/') + ".html"
        else -> null }
    fun shortName(museum: String): String = when {
        museum.contains("大都会") -> "THE MET"
        museum.contains("克利夫兰") -> "CLEVELAND"
        museum.contains("维多利亚") -> "V&A"
        museum.contains("荷兰") -> "RIJKSMUSEUM"
        museum.contains("盖蒂") -> "GETTY"
        museum.contains("明尼阿波利斯") -> "MIA"
        museum.contains("特列季亚科夫") -> "TRETYAKOV"
        museum.contains("耶鲁") -> "YALE"
        museum.contains("故宫") -> "PALACE MUSEUM"
        museum.contains("伦敦国家美术馆") -> "NATIONAL GALLERY"
        museum.contains("国家美术馆") -> "NATIONAL GALLERY"
        museum.contains("丹麦") -> "SMK"
        museum.contains("史密森尼") -> "SMITHSONIAN"
        museum.contains("瑞典国立") -> "NATIONALMUSEUM"
        museum.contains("施泰德") -> "STÄDEL"
        museum.contains("普希金") -> "PUSHKIN"
        museum.contains("卢浮宫") -> "LOUVRE"
        museum.contains("惠特尼") -> "WHITNEY"
        museum.contains("巴伐利亚") -> "PINAKOTHEK"
        museum.contains("卡波迪蒙特") -> "CAPODIMONTE"
        museum.contains("艾尔米塔什") || museum.contains("冬宫") -> "HERMITAGE"
        museum.contains("普拉多") -> "PRADO"
        museum.contains("乌菲齐") -> "UFFIZI"
        museum.contains("柏林国家博物馆") -> "SMB"
        museum.contains("奥赛") -> "ORSAY"
        museum.contains("维也纳艺术史") -> "KHM"
        museum.contains("提森") -> "THYSSEN"
        museum.contains("威尼斯学院") -> "ACCADEMIA"
        museum.contains("皮蒂宫") -> "PITTI"
        museum.contains("德累斯顿") -> "DRESDEN"
        museum.contains("布雷拉") -> "BRERA"
        museum.contains("波士顿") -> "MFA BOSTON"
        museum.contains("博尔盖塞") -> "BORGHESE"
        museum.contains("芝加哥") -> "ART INSTITUTE"
        museum.contains("莫瑞泰斯") -> "MAURITSHUIS"
        museum.contains("梵高博物馆") -> "VAN GOGH"
        museum.contains("每日") -> "DAILY"
        else -> "OPEN ACCESS" } }
