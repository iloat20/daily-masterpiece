package com.dailymasterpiece.app.data.repo
internal object TretyakovHighlights {
    const val WORK_ID = 10935
    val pinned = ExploreItem(
        id = "${ExploreRepository.SOURCE_TRETYAKOV}-$WORK_ID", title = "第聂伯河上的月夜（1882 年复作）", artist = "Arkhip Kuindzhi",
        imageUrl = "https://cdn.tretyakov.ru/mytretyakov/24/030706ead0a8392906c2cbc4b715e66b/thumb/077ea6fd6736af65751c93a9283bedb5_x1.jpg",
        printUrl = "https://cdn.tretyakov.ru/mytretyakov/24/030706ead0a8392906c2cbc4b715e66b/077ea6fd6736af65751c93a9283bedb5.jpg", category = "油画" )
    fun merge(items: List<ExploreItem>, limit: Int): List<ExploreItem> {
        if (limit <= 0) return emptyList()
        return (listOf(pinned) + items).distinctBy { it.id }.take(limit) }
    fun matches(query: String): Boolean {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return false
        return listOf("第聂伯", "dnieper", "dnipro", "kuindzhi", "库因吉").any { q.contains(it) } } }
