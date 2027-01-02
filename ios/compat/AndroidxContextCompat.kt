@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package androidx.core.content

import android.content.Context
import android.content.pm.PackageManager
import com.leo.arperso.Platform

object ContextCompat {
    fun checkSelfPermission(context: Context, permission: String) =
        if (Platform.current.hasPermission(permission)) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
}
