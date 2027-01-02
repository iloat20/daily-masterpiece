package com.dailymasterpiece.app.ui.common
import com.dailymasterpiece.app.data.repo.ExploreRepository
import com.dailymasterpiece.app.domain.Discovery
data class Wing( val key: String, val name: String, val searchable: Boolean = true )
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
        add(Wing(ExploreRepository.SOURCE_SMK, "丹麦国立"))
        add(Wing(ExploreRepository.SOURCE_SI, "史密森尼"))
        add(Wing(ExploreRepository.SOURCE_YALE, "耶鲁"))
        add(Wing(ExploreRepository.SOURCE_STAEDEL, "施泰德"))
        add(Wing(ExploreRepository.SOURCE_LOUVRE, "卢浮宫"))
        add(Wing(ExploreRepository.SOURCE_NGL, "伦敦国家美术馆"))
        add(Wing(ExploreRepository.SOURCE_PUSHKIN, "普希金"))
        add(Wing(ExploreRepository.SOURCE_WHITNEY, "惠特尼"))
        add(Wing(ExploreRepository.SOURCE_PINAKOTHEK, "巴伐利亚绘画馆"))
        add(Wing(ExploreRepository.SOURCE_CAPODIMONTE, "卡波迪蒙特")) }
    fun of(museum: String): Wing? =
        Discovery.wingOf(museum)?.let { key -> all.firstOrNull { it.key == key } } }
