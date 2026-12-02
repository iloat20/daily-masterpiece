package com.dailymasterpiece.app.data.repo

/**
 * One work the Tretyakov hall always keeps on its wall.
 *
 * The API's English subset has 1,763 works but browse samples 24 from a random
 * page, so a specific canvas can stay invisible for a long time. The large
 * 1882 replica of "Moonlit Night on the Dnieper" (id 10935, 104 × 143 cm) is
 * pinned to the front of the hall; the 1880 original belongs to the State
 * Russian Museum, outside the ten sources.
 *
 * The image URL is the museum's own CDN, already cleared by the source audit.
 * The work is under the Tretyakov hall's existing rights label
 * ("馆方版权 · 仅个人研习").
 */
internal object TretyakovHighlights {
    const val WORK_ID = 10935

    val pinned = ExploreItem(
        id = "${ExploreRepository.SOURCE_TRETYAKOV}-$WORK_ID",
        title = "第聂伯河上的月夜（1882 年复作）",
        artist = "Arkhip Kuindzhi",
        imageUrl = "https://cdn.tretyakov.ru/mytretyakov/24/030706ead0a8392906c2cbc4b715e66b/thumb/077ea6fd6736af65751c93a9283bedb5_x1.jpg",
        printUrl = "https://cdn.tretyakov.ru/mytretyakov/24/030706ead0a8392906c2cbc4b715e66b/077ea6fd6736af65751c93a9283bedb5.jpg",
        category = "油画"
    )

    /** Pin first, then the normal sample; remove a duplicate from the page. */
    fun merge(items: List<ExploreItem>, limit: Int): List<ExploreItem> {
        if (limit <= 0) return emptyList()
        return (listOf(pinned) + items).distinctBy { it.id }.take(limit)
    }

    /**
     * The API cannot search, and its title is English while the reader may
     * type the Chinese title or the artist's transliteration. Matching here is
     * only for the pinned work, not a general alias table.
     */
    fun matches(query: String): Boolean {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return false
        return listOf("第聂伯", "dnieper", "dnipro", "kuindzhi", "库因吉").any { q.contains(it) }
    }
}
