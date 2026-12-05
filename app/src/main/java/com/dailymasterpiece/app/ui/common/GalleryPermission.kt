package com.dailymasterpiece.app.ui.common
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
/**
 * Android 8-9 has no scoped storage, so [com.dailymasterpiece.app.data.download.MediaStoreSaver]
 * writes Pictures/每日一画 through a plain File. That path needs
 * WRITE_EXTERNAL_STORAGE at runtime; API 29+ goes through MediaStore and must
 * not ask for it.
 */
internal object LegacyGalleryPermission {
    fun needed(context: Context): Boolean = Build.VERSION.SDK_INT in Build.VERSION_CODES.O..Build.VERSION_CODES.P &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
}
/**
 * Wraps a "write one image into the gallery" action: on Android 8-9 the
 * permission is requested first and the action runs after the answer (a denial
 * simply lets the normal failure path report it); everywhere else the action
 * runs immediately.
 */
@Composable
internal fun rememberGalleryWriteGate(): (() -> Unit) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        val action = pending
        pending = null
        action?.invoke() }
    return { action ->
        if (LegacyGalleryPermission.needed(context)) {
            pending = action
            launcher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            action() } } }
