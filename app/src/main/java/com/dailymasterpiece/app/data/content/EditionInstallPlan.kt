package com.dailymasterpiece.app.data.content

/**
 * 一次内容检查该装哪几版：一年一版，版本号只和自己的过去比较。
 * 纯函数，好测，也不让「装内容」这件事依赖 Android。
 */
object EditionInstallPlan {
    fun plan(manifest: ContentManifest, installed: Map<Int, Long>): List<ContentEdition> =
        manifest.editions
            .filter { edition -> edition.version > (installed[edition.year] ?: 0L) }
            .sortedBy { it.year }
}
