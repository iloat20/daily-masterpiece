package com.dailymasterpiece.app.widget

import android.content.Context
import java.io.File

/**
 * 小组件取图的最近一小段路。取图失败的现场——等锁超时、预算耗尽、离线——
 * 只留在 SharedPreferences 的最后一条状态里，下一次成功会把证据覆盖掉，
 * 于是「取图中…」卡死时无从复盘。这里保留最近 [LIMIT] 条非就绪事件，
 * 失败时落到 `noBackupFilesDir/widget/trace.jsonl`，可回放成状态序列。
 *
 * 只记状态变化，不记 URL 与画面内容：诊断需要的是时序，不是隐私。
 */
internal object WidgetTrace {
    private const val LIMIT = 240
    private const val FILE_NAME = "trace.jsonl"
    private const val MAX_LINES_ON_DISK = 200

    private val events = ArrayDeque<String>(LIMIT)

    fun event(kind: String, detail: String = "", atMillis: Long = System.currentTimeMillis()) {
        val line = buildString {
            append("""{"at":""").append(atMillis)
            append(""","kind":""").append(quote(kind))
            append(""","detail":""").append(quote(detail))
            append('}')
        }
        synchronized(events) {
            if (events.size >= LIMIT) events.removeFirst()
            events.addLast(line)
        }
    }

    fun snapshot(): List<String> = synchronized(events) { events.toList() }

    fun clear() {
        synchronized(events) { events.clear() }
    }

    /** 把环形缓冲追加进文件；失败只是丢诊断，不影响取图本身。 */
    fun flush(context: Context) {
        val pending = snapshot()
        if (pending.isEmpty()) return
        runCatching {
            val dir = File(context.noBackupFilesDir, "widget").apply { mkdirs() }
            val target = File(dir, FILE_NAME)
            val kept = if (target.isFile) target.readLines().takeLast(MAX_LINES_ON_DISK) else emptyList()
            val merged = (kept + pending).takeLast(MAX_LINES_ON_DISK)
            val temp = File(dir, "$FILE_NAME.tmp")
            temp.writeText(merged.joinToString("\n", postfix = "\n"))
            if (!temp.renameTo(target)) {
                target.delete()
                temp.renameTo(target)
            }
            clear()
        }
    }

    private fun quote(value: String): String = buildString {
        append('"')
        value.forEach { ch ->
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
        append('"')
    }
}
