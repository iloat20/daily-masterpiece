package com.dailymasterpiece.app.data.repo

// ---------------------------------------------------------------------------
// Met — the API gives a department but no medium; its departments cover both
// Chinese and Japanese works, so those are grouped as 其他 rather than being
// mislabelled 中国画 (same policy as Cleveland's `classify`).
// ---------------------------------------------------------------------------
internal fun classifyMet(department: String): String = when {
    department.contains("Drawings", true) || department.contains("Prints", true) -> "版画"
    department.contains("Paintings", true) -> "油画"
    else -> "其他"
}
