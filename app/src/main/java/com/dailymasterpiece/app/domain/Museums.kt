package com.dailymasterpiece.app.domain

/**
 * One registry for every museum label the app shows.
 *
 * Explore works carry no museum field of their own: the row in `explore_cache`
 * is keyed by `sourceId`, and the only durable hint is the id prefix
 * (`met-436535`, `va-O1`, …). Doing that mapping in the detail screen meant two
 * copies of the name table and two kinds of drift: curated works use the
 * `ngaidx-` prefix for the NGA index, which the screen did not know, so 466 of
 * the 598 exhibition works opened as "Cleveland"; and the daily badge's short
 * name table lacked NGA / SMK / 故宫, so those works showed "OPEN ACCESS".
 *
 * Names follow `seed_paintings.json` (what the daily label and widget print).
 * Rights follow NOTICE.md; a hall whose images are not openly licensed must not
 * inherit the "公共领域" line.
 */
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
    // The Yale wing draws from both the University Art Gallery and the Center
    // for British Art (see YaleMapper), so the label names both.
    const val YALE = "耶鲁大学美术馆 / 英国艺术中心"
    const val OPEN_ACCESS = "开放馆藏"

    private val byIdPrefix = mapOf(
        "cleveland" to CLEVELAND,
        "met" to MET,
        "va" to VA,
        "rijks" to RIJKS,
        "getty" to GETTY,
        "smk" to SMK,
        "dpm" to DPM,
        "nga" to NGA,
        // The bundled NGA index that the themed exhibitions borrow from.
        "ngaidx" to NGA,
        "si" to SI,
        "mia" to MIA,
        "tretyakov" to TRETYAKOV,
        "yale" to YALE,
        "nationalmuseum" to NATIONALMUSEUM
    )

    /**
     * Museum for an [ExploreItem.id]. Cleveland's runtime rows are bare
     * numeric ids ("1916.802"); every other wing prefixes its id with its
     * source key. Curated first-screen rows use `famous-{source}-{n}`, so the
     * `famous-` wrapper is stripped before the table lookup. An unknown prefix
     * is reported as open access instead of guessing Cleveland — a wrong
     * attribution is worse than none.
     */
    fun forId(id: String): String {
        if (!id.contains('-')) return CLEVELAND
        val prefix = id.substringBefore('-')
        val key = if (prefix == "famous") id.removePrefix("famous-").substringBefore('-') else prefix
        return byIdPrefix[key] ?: OPEN_ACCESS
    }

    /** Rights line shown under 馆藏信息, per NOTICE.md's per-museum table. */
    fun rightsForId(id: String): String = when (forId(id)) {
        GETTY -> "CC BY 4.0 · 需署名"
        VA -> "公有领域图像 · API 限非商业"
        YALE -> "公有领域 · 逐件 Rights"
        DPM, TRETYAKOV -> "馆方版权 · 仅个人研习"
        NATIONALMUSEUM -> "公有领域图像 · Nationalmuseum"
        CLEVELAND, MET, RIJKS, NGA, SMK, SI, MIA -> "开放数据 · CC0"
        else -> "开放数据 · 权利见馆方"
    }

    /**
     * True only for halls whose images the app can present as open data. Used
     * by the exhibition credit: a show that borrows 故宫 or Tretyakov works
     * must not call itself "N 家开放馆藏".
     */
    fun isOpenAccess(id: String): Boolean = when (forId(id)) {
        // Unknown provenance cannot be vouched for either.
        DPM, TRETYAKOV, OPEN_ACCESS -> false
        else -> true
    }

    /** Short badge over the artwork; the daily seed uses nine museums. */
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
        museum.contains("国家美术馆") -> "NATIONAL GALLERY"
        museum.contains("丹麦") -> "SMK"
        museum.contains("史密森尼") -> "SMITHSONIAN"
        museum.contains("瑞典国立") -> "NATIONALMUSEUM"
        else -> "OPEN ACCESS"
    }
}
