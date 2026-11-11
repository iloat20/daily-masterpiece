package com.dailymasterpiece.app.domain
object DailySelector {
    fun paintingIndex(epochDay: Long, n: Int): Int = (((epochDay % n) + n) % n).toInt()
    fun poemIndex(epochDay: Long, n: Int): Int = paintingIndex(epochDay, n)
    fun issueLabel(epochDay: Long): Int = ((((epochDay % 365) + 365) % 365) + 1).toInt()
}