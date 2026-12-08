package com.dailymasterpiece.app

import com.dailymasterpiece.app.data.db.Painting
import com.dailymasterpiece.app.domain.DailySchedule
import com.dailymasterpiece.app.domain.Rehang
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/**
 * 快照测试。365 个槽的顺序不可能靠肉眼 review，于是钉一个指纹：
 * 2027 年的挂法一旦变化，测试失败，改的人必须明确承认“我改了这一年”。
 * 指纹只覆盖顺序本身（画家、ID 顺序），不依赖渲染或时间。
 */
class ScheduleSnapshotTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val real: List<Painting> = json.decodeFromString(
        ListSerializer(Painting.serializer()),
        File("src/main/assets/seed_paintings.json").readText()
    )

    private fun fingerprint(order: List<Int>): String =
        MessageDigest.getInstance("SHA-256")
            .digest(order.joinToString(",").toByteArray())
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    @Test
    fun the2027HangIsTheOneWeReviewed() {
        // 有意改动重挂算法后，用失败信息里的实际指纹替换这里的值，并在提交里说明。
        assertEquals(
            "2027 的挂法变了：确认是有意改动后更新指纹",
            "453f8305148676f839f66f353d9404bf09d1be1ba9a4db75958cf1fe9c2199d5",
            fingerprint(DailySchedule.order(real, 2027)),
        )
    }

    @Test
    fun theScheduleIsExactlyTheRehang() {
        listOf(2026, 2027, 2031, 2044).forEach { year ->
            assertEquals("$year diverged from Rehang", Rehang.order(real, year), DailySchedule.order(real, year))
        }
    }
}
