package com.dailymasterpiece.app.domain

/**
 * 按许可证决定一张图能不能被裁切。
 *
 * CC BY-NC-ND 的 ND 条款禁止改编与歪曲变形；非等比裁切会改变作品构图，
 * 属于典型的「变形」，因此这些来源在 App 内一律只能等比缩放（Fit），
 * 多出来的留白交给装裱底板，而不是把画面切掉。
 *
 * 结论放在这里而不是散落在各 Composable 里，是为了让「不许裁切」只有一处
 * 事实来源：新增一个 ND 来源时改这里，而不是去追四个渲染点。
 */
object ImageFitPolicy {

    /** 图片域名里出现任一段，即视为「不可裁切」。 */
    private val noCropHosts = listOf("nationalgallery.org.uk")

    /** 画作 id 前缀为 ngl- 时同样不可裁切。 */
    private val noCropIdPrefixes = listOf("ngl-")

    fun allowsCropForUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return true
        return noCropHosts.none { url.contains(it) }
    }

    fun allowsCropForMuseum(museum: String?): Boolean {
        if (museum.isNullOrBlank()) return true
        return !museum.contains(Museums.NGL)
    }

    fun allowsCropForId(id: String): Boolean {
        if (noCropIdPrefixes.any { id.startsWith(it) }) return false
        return allowsCropForMuseum(Museums.forId(id))
    }
}
