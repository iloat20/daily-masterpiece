package com.dailymasterpiece.app.data.repo

/**
 * 单调秒表：只回答「过了多久」，永远不回答「现在几点」。
 *
 * 壁钟会跳——换时区、NTP 回拨、用户手动改时间——秒表不会。
 * 凡是「隔多久才做一次」的判据都必须用这个，而不是拿两个壁钟值相减：
 * 时钟倒退时那种差值会变成负数，条件永远不成立，节流就永久停摆。
 */
fun interface Elapsed {
    fun millis(): Long

    companion object {
        /**
         * 用 [System.nanoTime] 而不是 `SystemClock.elapsedRealtime()`：
         * 后者在 JVM 单元测试里恒为 0，会把所有节流判据压成"永远到点"。
         */
        val Default: Elapsed = Elapsed { System.nanoTime() / 1_000_000L }
    }
}

/**
 * 上一次裁剪距今是否够久。
 *
 * 只接受单调值。[last] 用 [Long.MIN_VALUE] 表示"从未裁剪过"，此时必然到点，
 * 且不会参与减法（避免溢出）。
 */
internal fun pruneIsDue(mono: Long, last: Long, intervalMs: Long): Boolean =
    last == Long.MIN_VALUE || mono - last >= intervalMs
