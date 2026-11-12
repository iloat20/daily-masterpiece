package com.dailymasterpiece.app.ui.nav

object Routes {
    const val TODAY = "today"
    const val TIMELINE = "timeline"
    const val EXPLORE = "explore"
    const val SETTINGS = "settings"
    const val DETAIL = "detail/{id}"
    const val EXPLORE_DETAIL = "explore_detail/{sourceId}"
    fun detail(id: Int) = "detail/$id"
    fun exploreDetail(sourceId: String) = "explore_detail/$sourceId"
}
