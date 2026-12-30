@file:Suppress("unused", "UNUSED_PARAMETER")

package androidx.compose.ui.window

interface DialogWindowProvider { val window: android.view.Window }

fun DialogProperties(usePlatformDefaultWidth: Boolean, decorFitsSystemWindows: Boolean): DialogProperties =
    DialogProperties(usePlatformDefaultWidth = usePlatformDefaultWidth, usePlatformInsets = false, scrimColor = androidx.compose.ui.graphics.Color.Transparent)
