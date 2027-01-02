package com.dailymasterpiece.app.domain
import com.dailymasterpiece.app.data.repo.ExploreRepository
object Discovery {
    private val ANONYMOUS = Regex("^(佚名|匿名|无名|unknown|anonymous|anon\\.?|unidentified).*", RegexOption.IGNORE_CASE)
    fun isAnonymous(artist: String): Boolean = ANONYMOUS.matches(artist.trim())
    fun artistQuery(artist: String, artistEn: String): String? {
        if (isAnonymous(artist) || isAnonymous(artistEn)) return null
        return artistEn.trim().ifBlank { artist.trim() }.ifBlank { null } }
    fun wingOf(museum: String): String? = when {
        museum.contains("克利夫兰") -> ExploreRepository.SOURCE_CLEVELAND
        museum.contains("维多利亚") -> ExploreRepository.SOURCE_VA
        museum.contains("荷兰国立") -> ExploreRepository.SOURCE_RIJKS
        museum.contains("盖蒂") -> ExploreRepository.SOURCE_GETTY
        museum.contains("大都会") -> ExploreRepository.SOURCE_MET
        museum.contains("故宫") -> ExploreRepository.SOURCE_DPM
        museum.contains("伦敦国家美术馆") -> ExploreRepository.SOURCE_NGL
        museum.contains("国家美术馆") -> ExploreRepository.SOURCE_NGA
        museum.contains("瑞典国立") -> ExploreRepository.SOURCE_NATIONALMUSEUM
        museum.contains("明尼阿波利斯") -> ExploreRepository.SOURCE_MIA
        museum.contains("特列季亚科夫") -> ExploreRepository.SOURCE_TRETYAKOV
        museum.contains("丹麦国立") -> ExploreRepository.SOURCE_SMK
        museum.contains("史密森尼") -> ExploreRepository.SOURCE_SI
        museum.contains("耶鲁") -> ExploreRepository.SOURCE_YALE
        museum.contains("施泰德") -> ExploreRepository.SOURCE_STAEDEL
        museum.contains("卢浮宫") -> ExploreRepository.SOURCE_LOUVRE
        museum.contains("普希金") -> ExploreRepository.SOURCE_PUSHKIN
        museum.contains("惠特尼") -> ExploreRepository.SOURCE_WHITNEY
        museum.contains("巴伐利亚") -> ExploreRepository.SOURCE_PINAKOTHEK
        museum.contains("卡波迪蒙特") -> ExploreRepository.SOURCE_CAPODIMONTE
        else -> null } }
