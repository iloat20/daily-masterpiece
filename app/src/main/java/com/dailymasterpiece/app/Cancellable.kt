package com.dailymasterpiece.app

import kotlinx.coroutines.CancellationException

/**
 * Best-effort 包装：与 [runCatching] 同形，但**不吞掉** [CancellationException]。
 *
 * `runCatching` 捕获的是 `Throwable`，协程取消也走这条通道。在 suspend 上下文里
 * 用它包一个挂起调用，等于把「作用域已取消」当成普通失败吃掉：
 *  - `viewModelScope` 取消后 `load()` 仍会继续跑完并写 state；
 *  - `while (true) { emit(); delay() }` 这类循环会失去退出点；
 *  - 上游 `collect` 被取消时，flow 仍会向下游发出一个伪造的成功值。
 *
 * 需要保留「失败就当没有」语义的地方一律用这个；真正要区分结果的场景仍用
 * `try { } catch (e: CancellationException) { throw e } catch (e: Exception) { }`。
 */
internal inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }
