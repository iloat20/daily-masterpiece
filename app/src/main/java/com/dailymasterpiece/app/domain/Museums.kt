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
    const val OPEN_ACCESS = "开放馆藏"
    const val DAILY = "每日一画"
    private val byIdPrefix = mapOf( "cleveland" to CLEVELAND, "met" to MET, "va" to VA, "rijks" to RIJKS, "getty" to GETTY, "smk" to SMK, "dpm" to DPM, "nga" to NGA, "ngaidx" to NGA, "si" to SI, "mia" to MIA,
        "tretyakov" to TRETYAKOV, "yale" to YALE, "nationalmuseum" to NATIONALMUSEUM, "daily" to DAILY,
        "staedel" to STAEDEL, "pushkin" to PUSHKIN, "louvre" to LOUVRE, "ngl" to NGL,
        "whitney" to WHITNEY, "pinakothek" to PINAKOTHEK, "capodimonte" to CAPODIMONTE )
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
        CAPODIMONTE -> "Web Gallery of Art 图像 · 仅个人研习"
        NATIONALMUSEUM -> "公有领域图像 · Nationalmuseum"
        STAEDEL -> "CC0 元数据 · 公有领域图像"
        CLEVELAND, MET, RIJKS, NGA, SMK, SI, MIA -> "开放数据 · CC0"
        else -> "开放数据 · 权利见馆方" }
    fun isOpenAccess(id: String): Boolean = when (forId(id)) {
        DPM, TRETYAKOV, PUSHKIN, LOUVRE, WHITNEY, CAPODIMONTE, OPEN_ACCESS -> false
        else -> true }
    /** 条款要求回链条目永久链接的来源（卢浮宫/Rmn-GP）；其余无此要求返回 null。 */
    fun sourceUrlFor(id: String): String? = when {
        id.startsWith("louvre-") -> "https://collections.louvre.fr/ark:/53355/" + id.removePrefix("louvre-")
        id.startsWith("whitney-") -> "https://whitney.org/collection/works/" + id.removePrefix("whitney-")
        id.startsWith("pinakothek-") -> "https://www.sammlung.pinakothek.de/en/artwork/" + id.removePrefix("pinakothek-")
        id.startsWith("capodimonte-") -> "https://www.wga.hu/html/" + id.removePrefix("capodimonte-").replace('.', '/') + ".html"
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
        museum.contains("每日") -> "DAILY"
        else -> "OPEN ACCESS" } }
