package com.dailymasterpiece.app.widget

/**
 * 渲染路径上「这一帧该不该去取图」的判定，从 IO 与 SharedPreferences 里摘出来，
 * 变成纯函数：模型检查可以穷举所有 (上次状态, 距上次多久, 有无源图, 是否在线)，
 * 而不是靠人工阅读 if 分支。
 *
 * 两条曾经导致「取图中…」卡死的边界写在这里：
 * - FETCHING 不是失败，不能被 [RETRY_GAP_MS] 挡住；
 * - 只有「有源图」才是 READY，失败状态原样返回，让调用方自己决定是否自愈。
 */
internal const val RETRY_GAP_MS = 60_000L

internal object WidgetFetchPolicy {
    enum class Decision { READY, OFFLINE, THROTTLED, ATTEMPT }

    fun decide(
        hasSource: Boolean,
        last: WidgetFetchState?,
        sinceMs: Long,
        online: Boolean,
    ): Decision {
        if (hasSource) return Decision.READY
        val throttled = last != null && last != WidgetFetchState.READY && last != WidgetFetchState.FETCHING &&
            sinceMs in 1 until RETRY_GAP_MS
        if (throttled) return Decision.THROTTLED
        if (!online) return Decision.OFFLINE
        return Decision.ATTEMPT
    }
}
