package com.dailymasterpiece.app.ui.common

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/**
 * 圆形画（tondo）与椭圆画在馆方照片里是一张方图：画面居中，四角是一圈统一的背板色。
 * 这类画挂在墙上本来就是一个圆，装裱窗口也应当收成圆——否则方窗口会连同那圈背板
 * 一起露出来，框里像垫了一块脏灰。
 *
 * 清单来自对全年 365 张图的离线扫描，判据是「四角同色 + 沿四条对角线第一次换色都落在
 * 同一个内切圆上」。全年只有这三件命中，都在伦敦国家美术馆；其余 362 张四角是画本身，
 * 一律按矩形处理。
 */
enum class WindowShape { Rect, Circle, Oval }

private val tondoAccessions = setOf("NG1033", "NG1346")
private val ovalAccessions = setOf("NG192")

fun windowShapeOf(accession: String): WindowShape = when (accession) {
    in tondoAccessions -> WindowShape.Circle
    in ovalAccessions -> WindowShape.Oval
    else -> WindowShape.Rect
}

/** 椭圆窗口：馆方的椭圆画照片同样是方图，只是长宽比不等于 1。 */
val OvalWindowShape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(Path().apply { addOval(Rect(0f, 0f, size.width, size.height)) })
}
