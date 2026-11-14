package com.dailymasterpiece.app.domain
object DailySelector {
    fun paintingIndex(epochDay: Long, n: Int): Int {
        // An empty (or partially imported) dataset used to cause `epochDay % 0`
        // -> ArithmeticException. Fail with an actionable message instead.
        require(n > 0) { "painting dataset must not be empty (seed import incomplete)" }
        return (((epochDay % n) + n) % n).toInt()
    }
    fun poemIndex(epochDay: Long, n: Int): Int = paintingIndex(epochDay, n)
    fun issueLabel(epochDay: Long): Int = ((((epochDay % 365) + 365) % 365) + 1).toInt()
}