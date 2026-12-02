package com.dailymasterpiece.app.ui.common

import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.domain.Discovery

/** A gallery wing: one museum source, with the label the switcher shows. */
data class Wing(
    val key: String,
    val name: String,
    /** 荷兰国立 has no keyword endpoint. */
    val searchable: Boolean = true
)

/** Single registry of wings: the explorer chips and the detail-page links share it. */
object Wings {
    val all = buildList {
        add(Wing(ExploreRepository.SOURCE_CLEVELAND, "克利夫兰"))
        add(Wing(ExploreRepository.SOURCE_VA, "V&A"))
        add(Wing(ExploreRepository.SOURCE_RIJKS, "荷兰国立", searchable = false))
        add(Wing(ExploreRepository.SOURCE_GETTY, "盖蒂"))
        add(Wing(ExploreRepository.SOURCE_MET, "大都会"))
        add(Wing(ExploreRepository.SOURCE_TRETYAKOV, "特列季亚科夫", searchable = false))
        add(Wing(ExploreRepository.SOURCE_DPM, "故宫"))
        add(Wing(ExploreRepository.SOURCE_NGA, "国家美术馆"))
        add(Wing(ExploreRepository.SOURCE_NATIONALMUSEUM, "瑞典国立"))
        add(Wing(ExploreRepository.SOURCE_MIA, "明尼阿波利斯"))
    }

    fun of(museum: String): Wing? =
        Discovery.wingOf(museum)?.let { key -> all.firstOrNull { it.key == key } }
}
