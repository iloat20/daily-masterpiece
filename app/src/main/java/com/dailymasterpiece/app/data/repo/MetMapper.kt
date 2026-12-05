package com.dailymasterpiece.app.data.repo
internal fun classifyMet(department: String): String = when {
    department.contains("Drawings", true) || department.contains("Prints", true) -> "版画"
    department.contains("Paintings", true) -> "油画"
    else -> "其他" }
