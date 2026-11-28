package com.dailymasterpiece.app.data.repo

/**
 * The museums index their artists in English; the app's readers type Chinese.
 *
 * A bare Cleveland query for 莫奈 does return one row — a Chinese landscape
 * whose description happens to mention Monet — which is worse than no result:
 * the grid looks broken. This table lets the repository translate the common
 * transliterations to the spelling the catalogue actually uses before hitting
 * a Western hall. It is deliberately small and hand-checked; 故宫 still gets
 * the raw Chinese query because its catalogue is Chinese.
 *
 * Matching is "query contains key" after lowercasing and stripping spaces /
 * middle dots / punctuation, so 文森特·梵高 and 凡·高 both resolve. Keys that
 * would be ambiguous as a surname alone (大卫, 米勒, 卢梭, 荷马) are stored in
 * their full form only.
 */
object ArtistAliases {

    private data class Alias(val zh: String, val en: String)

    private val aliases: List<Alias> = buildList {
        // Renaissance / Baroque
        add(Alias("达芬奇", "Leonardo da Vinci"))
        add(Alias("米开朗基罗", "Michelangelo Buonarroti"))
        add(Alias("拉斐尔", "Raphael"))
        add(Alias("波提切利", "Sandro Botticelli"))
        add(Alias("提香", "Titian"))
        add(Alias("乔尔乔内", "Giorgione"))
        add(Alias("卡拉瓦乔", "Caravaggio"))
        add(Alias("曼特尼亚", "Andrea Mantegna"))
        add(Alias("贝利尼", "Giovanni Bellini"))
        add(Alias("安杰利科", "Fra Angelico"))
        add(Alias("马萨乔", "Masaccio"))
        add(Alias("弗兰切斯卡", "Piero della Francesca"))
        add(Alias("鲁本斯", "Peter Paul Rubens"))
        add(Alias("凡戴克", "Anthony van Dyck"))
        add(Alias("范戴克", "Anthony van Dyck"))
        add(Alias("伦勃朗", "Rembrandt van Rijn"))
        add(Alias("林布兰", "Rembrandt van Rijn"))
        add(Alias("维米尔", "Johannes Vermeer"))
        add(Alias("弗美尔", "Johannes Vermeer"))
        add(Alias("哈尔斯", "Frans Hals"))
        add(Alias("凡艾克", "Jan van Eyck"))
        add(Alias("博斯", "Hieronymus Bosch"))
        add(Alias("波希", "Hieronymus Bosch"))
        add(Alias("勃鲁盖尔", "Pieter Bruegel the Elder"))
        add(Alias("布鲁格尔", "Pieter Bruegel the Elder"))
        add(Alias("丢勒", "Albrecht Dürer"))
        add(Alias("杜勒", "Albrecht Dürer"))
        add(Alias("荷尔拜因", "Hans Holbein the Younger"))
        add(Alias("克拉纳赫", "Lucas Cranach the Elder"))
        add(Alias("格列柯", "El Greco"))
        add(Alias("格雷考", "El Greco"))
        add(Alias("委拉斯开兹", "Diego Velázquez"))
        add(Alias("维拉斯奎兹", "Diego Velázquez"))
        add(Alias("戈雅", "Francisco Goya"))
        add(Alias("哥雅", "Francisco Goya"))

        // French 17th–19th century
        add(Alias("普桑", "Nicolas Poussin"))
        add(Alias("华托", "Jean-Antoine Watteau"))
        add(Alias("布歇", "François Boucher"))
        add(Alias("夏尔丹", "Jean-Baptiste-Siméon Chardin"))
        add(Alias("雅克路易大卫", "Jacques-Louis David"))
        add(Alias("安格尔", "Jean-Auguste-Dominique Ingres"))
        add(Alias("德拉克洛瓦", "Eugène Delacroix"))
        add(Alias("库尔贝", "Gustave Courbet"))
        add(Alias("让弗朗索瓦米勒", "Jean-François Millet"))
        add(Alias("柯罗", "Camille Corot"))

        // Impressionism / Post-Impressionism
        add(Alias("马奈", "Édouard Manet"))
        add(Alias("莫奈", "Claude Monet"))
        add(Alias("莫内", "Claude Monet"))
        add(Alias("雷诺阿", "Pierre-Auguste Renoir"))
        add(Alias("雷诺瓦", "Pierre-Auguste Renoir"))
        add(Alias("德加", "Edgar Degas"))
        add(Alias("莫里索", "Berthe Morisot"))
        add(Alias("卡萨特", "Mary Cassatt"))
        add(Alias("塞尚", "Paul Cézanne"))
        add(Alias("梵高", "Vincent van Gogh"))
        add(Alias("凡高", "Vincent van Gogh"))
        add(Alias("梵谷", "Vincent van Gogh"))
        add(Alias("高更", "Paul Gauguin"))
        add(Alias("修拉", "Georges Seurat"))
        add(Alias("劳特累克", "Henri de Toulouse-Lautrec"))

        // British / American / modern
        add(Alias("惠斯勒", "James McNeill Whistler"))
        add(Alias("萨金特", "John Singer Sargent"))
        add(Alias("透纳", "Joseph Mallord William Turner"))
        add(Alias("特纳", "Joseph Mallord William Turner"))
        add(Alias("康斯特布尔", "John Constable"))
        add(Alias("庚斯博罗", "Thomas Gainsborough"))
        add(Alias("温斯洛荷马", "Winslow Homer"))
        add(Alias("蒙克", "Edvard Munch"))
        add(Alias("克里姆特", "Gustav Klimt"))
        add(Alias("马蒂斯", "Henri Matisse"))
        add(Alias("毕加索", "Pablo Picasso"))
        add(Alias("夏加尔", "Marc Chagall"))
        add(Alias("亨利卢梭", "Henri Rousseau"))
        add(Alias("弗里达", "Frida Kahlo"))

        // East Asian
        add(Alias("葛饰北斋", "Katsushika Hokusai"))
        add(Alias("北斋", "Katsushika Hokusai"))
        add(Alias("歌川广重", "Utagawa Hiroshige"))
        add(Alias("广重", "Utagawa Hiroshige"))
        add(Alias("齐白石", "Qi Baishi"))
        add(Alias("张大千", "Zhang Daqian"))
        add(Alias("韩干", "Han Gan"))
        add(Alias("韩幹", "Han Gan"))
        add(Alias("顾恺之", "Gu Kaizhi"))
        add(Alias("范宽", "Fan Kuan"))
        add(Alias("郭熙", "Guo Xi"))
        add(Alias("马远", "Ma Yuan"))
        add(Alias("赵孟頫", "Zhao Mengfu"))
        add(Alias("赵孟俯", "Zhao Mengfu"))
        add(Alias("沈周", "Shen Zhou"))
        add(Alias("唐寅", "Tang Yin"))
        add(Alias("仇英", "Qiu Ying"))
        add(Alias("董其昌", "Dong Qichang"))
        add(Alias("石涛", "Shitao"))
        add(Alias("八大山人", "Bada Shanren"))
        add(Alias("王蒙", "Wang Meng"))
        add(Alias("倪瓒", "Ni Zan"))
        add(Alias("黄公望", "Huang Gongwang"))
        add(Alias("吴道子", "Wu Daozi"))
        add(Alias("周昉", "Zhou Fang"))
        add(Alias("张萱", "Zhang Xuan"))
        add(Alias("李成", "Li Cheng"))
        add(Alias("米芾", "Mi Fu"))
    }.sortedByDescending { it.zh.length }

    private val HAN = Regex("\\p{IsHan}")
    private val NOISE = Regex("[\\s·•.．\\-–—_/()（）\\[\\]【】'’：:]")
    private val LATIN = Regex("[A-Za-z]")

    /** The English spelling for a Chinese artist query, or null. */
    fun english(query: String): String? {
        val q = normalize(query)
        if (q.isEmpty()) return null
        return aliases.firstOrNull { q.contains(it.zh) }?.en
    }

    fun hasHan(text: String): Boolean = HAN.containsMatchIn(text)

    fun hasLatin(text: String): Boolean = LATIN.containsMatchIn(text)

    /**
     * True when a Chinese-only query has no alias. Western catalogues cannot
     * match it at all, and their free-text fields will happily return an
     * unrelated work whose description mentions the word — so the repository
     * turns this into a clean miss instead of asking the API.
     */
    fun isUnsearchableHan(query: String): Boolean =
        hasHan(query) && !hasLatin(query) && english(query) == null

    private fun normalize(text: String): String = text.lowercase().replace(NOISE, "")
}
