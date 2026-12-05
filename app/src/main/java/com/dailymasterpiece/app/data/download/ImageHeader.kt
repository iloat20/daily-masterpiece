package com.dailymasterpiece.app.data.download

/**
 * 只认真正的图片头。馆方 CDN 的 200 也可能是门户页、Cloudflare 挑战页或 JSON 错误，
 * 不能因为 MIME 缺失就把它当 JPEG 存进相册。
 */
internal object ImageHeader {
    const val SNIFF_BYTES = 16

    fun mime(head: ByteArray, length: Int): String? {
        val n = length.coerceAtMost(head.size)
        if (n >= 3 && head.u(0) == 0xFF && head.u(1) == 0xD8 && head.u(2) == 0xFF) return "image/jpeg"
        if (n >= 8 && head.u(0) == 0x89 && head.u(1) == 0x50 && head.u(2) == 0x4E && head.u(3) == 0x47 &&
            head.u(4) == 0x0D && head.u(5) == 0x0A && head.u(6) == 0x1A && head.u(7) == 0x0A
        ) return "image/png"
        if (n >= 6 && head.u(0) == 'G'.code && head.u(1) == 'I'.code && head.u(2) == 'F'.code &&
            head.u(3) == '8'.code && (head.u(4) == '7'.code || head.u(4) == '9'.code) && head.u(5) == 'a'.code
        ) return "image/gif"
        if (n >= 12 && head.u(0) == 'R'.code && head.u(1) == 'I'.code && head.u(2) == 'F'.code && head.u(3) == 'F'.code &&
            head.u(8) == 'W'.code && head.u(9) == 'E'.code && head.u(10) == 'B'.code && head.u(11) == 'P'.code
        ) return "image/webp"
        return null
    }

    fun extension(mime: String): String = when (mime) {
        "image/png" -> ".png"
        "image/webp" -> ".webp"
        "image/gif" -> ".gif"
        else -> ".jpg"
    }

    private fun ByteArray.u(index: Int): Int = this[index].toInt() and 0xFF
}
