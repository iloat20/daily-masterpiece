package com.dailymasterpiece.app

import com.dailymasterpiece.app.widget.WidgetSchedule
import com.dailymasterpiece.app.widget.decodeUserInitiated
import com.dailymasterpiece.app.widget.encodeUserInitiated
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * refreshNow 的主动触发标志走 WorkManager 入参传递；这里锁定键名、缺省值与
 * 读写一致性。纯 JVM 下拿不到 WorkManager 的 Bundle，所以契约先落在 Map 上，
 * 生产侧的 Data.Builder / getBoolean 复用同一个键与同一个缺省值。
 */
class WidgetScheduleTest {

    @Test
    fun refreshDataRoundTripsUserInitiatedFlag() {
        for (flag in listOf(true, false)) {
            assertEquals(flag, decodeUserInitiated(encodeUserInitiated(flag)))
        }
    }

    @Test
    fun missingFlagDefaultsToBackgroundGated() {
        // 旧队列、缺参或老版本 worker 读不到键时，按后台路径处理：严格非计费，
        // 不会默认放行移动数据。
        assertFalse(decodeUserInitiated(emptyMap()))
    }

    @Test
    fun dataKeyNameIsStable() {
        assertEquals("widget.user_initiated", WidgetSchedule.KEY_USER_INITIATED)
    }
}
