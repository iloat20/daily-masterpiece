package com.dailymasterpiece.app.ui.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Bottom navigation icons: built-in Material icons (material-icons-extended),
 * no custom vectors needed. Order matches Routes.TODAY / TIMELINE / EXPLORE / SETTINGS.
 */
val BottomNavIcons: List<ImageVector> = listOf(
    Icons.Outlined.Image,
    Icons.Outlined.Schedule,
    Icons.Outlined.Explore,
    Icons.Outlined.Settings,
)