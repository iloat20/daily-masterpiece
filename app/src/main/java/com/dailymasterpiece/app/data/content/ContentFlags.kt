package com.dailymasterpiece.app.data.content

/**
 * 远端灰度开关的判定口径。清单里的 `flags` 是发布方唯一能远程改的行为面：
 * 小组件自愈、追踪这类“出事时最可疑”的路径，留一个不必发版就能关掉的键。
 *
 * 判定是纯函数，未知键、拼错的值一律按默认值处理——发布方的笔误不该改变
 * 用户手机上的行为，也不该让整份清单被拒。
 */
object ContentFlags {
    /** 取图失败后的自动重试；关掉后只保留整点刷新。 */
    const val WIDGET_AUTO_HEAL = "widget.auto_heal"

    /** 失败时把环形事件落到 trace.jsonl，便于回放。 */
    const val WIDGET_TRACE = "widget.trace"

    fun on(flags: Map<String, String>, name: String, default: Boolean = true): Boolean {
        val raw = flags[name]?.trim()?.lowercase() ?: return default
        return when (raw) {
            "1", "true", "on", "yes" -> true
            "0", "false", "off", "no" -> false
            else -> default
        }
    }
}
