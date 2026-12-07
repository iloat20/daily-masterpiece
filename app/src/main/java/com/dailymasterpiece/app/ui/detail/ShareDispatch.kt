package com.dailymasterpiece.app.ui.detail

import kotlinx.coroutines.CancellationException

/**
 * 设备上没有任何应用能接收该分享时，由界面调用点从系统「无可用目标」异常翻译过来的模块内异常。
 *
 * 刻意不把系统框架异常类型带进纯逻辑：这样 [dispatchShare] 保持纯 JVM 可测，
 * 框架类型只出现在界面调用点。
 */
internal class NoShareTargetException : Exception()

/**
 * 分享 chooser 的拉起结果。
 */
enum class ShareOutcome {
    /** chooser 已成功交给系统，等待用户选择应用。 */
    LAUNCHED,

    /** 设备上没有任何应用能接收该分享（系统找不到可处理 ACTION_SEND 的目标）。 */
    NO_TARGET,

    /** 其它拉起失败，例如权限受限或系统异常。 */
    FAILED
}

/**
 * 把「拉起分享 chooser」这类会抛系统异常的调用收敛成可单测的纯结果归类。
 *
 * 异常归类规则：
 *  - [NoShareTargetException] → [ShareOutcome.NO_TARGET]；
 *  - 其它 [Exception]（[SecurityException] 等）→ [ShareOutcome.FAILED]；
 *  - [CancellationException] 原样抛出：协程取消必须能正常传播，不能被当成普通失败吞掉。
 *
 * @param start 真正执行 `startActivity` 的调用；Intent 由调用方组装，本函数只负责结果归类。
 */
internal fun dispatchShare(start: () -> Unit): ShareOutcome =
    try {
        start()
        ShareOutcome.LAUNCHED
    } catch (e: CancellationException) {
        throw e
    } catch (e: NoShareTargetException) {
        ShareOutcome.NO_TARGET
    } catch (e: Exception) {
        ShareOutcome.FAILED
    }
