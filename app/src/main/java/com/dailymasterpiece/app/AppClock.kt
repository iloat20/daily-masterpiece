package com.dailymasterpiece.app

import android.content.Context
import java.time.Clock

/**
 * 进程内唯一的时间轴。
 *
 * 所有需要"今天"的地方都应从这里取，而不是各自调 [java.time.LocalDate.now]。
 * 目前仍有一部分调用点直连系统时钟，边界由 ClockSeamTest 守住。
 *
 * 回落到 [Clock.systemDefaultZone] 而不是抛异常：Glance 预览、单元测试和
 * 尚未完成注入的组件都不会因此崩掉，只是暂时读系统时间。
 */
internal fun Context.appClock(): Clock =
    (applicationContext as? DailyApp)?.clock ?: Clock.systemDefaultZone()
