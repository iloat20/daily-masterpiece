package com.dailymasterpiece.app

import com.dailymasterpiece.app.ui.detail.NoShareTargetException
import com.dailymasterpiece.app.ui.detail.ShareOutcome
import com.dailymasterpiece.app.ui.detail.dispatchShare
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [dispatchShare] 的结果归类规则。纯 JVM 单测：不依赖 Robolectric，也不跑 instrumentation。
 * Android 异常已在界面调用点翻译为 [NoShareTargetException]，这里不出现任何 Android 类型。
 */
class ShareDispatchTest {

    @Test
    fun `start succeeds maps to LAUNCHED`() {
        var started = false
        val outcome = dispatchShare { started = true }
        assertEquals(ShareOutcome.LAUNCHED, outcome)
        assertTrue(started)
    }

    @Test
    fun `no shareable app maps to NO_TARGET`() {
        val outcome = dispatchShare { throw NoShareTargetException() }
        assertEquals(ShareOutcome.NO_TARGET, outcome)
    }

    @Test
    fun `security exception maps to FAILED`() {
        val outcome = dispatchShare { throw SecurityException("grant denied") }
        assertEquals(ShareOutcome.FAILED, outcome)
    }

    @Test
    fun `cancellation propagates without being swallowed`() {
        val cancellation = CancellationException("scope cancelled")
        val thrown = assertThrows(CancellationException::class.java) {
            dispatchShare { throw cancellation }
        }
        assertSame(cancellation, thrown)
    }
}
