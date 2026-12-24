package androidx.compose.ui.graphics

import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect as deSkia

fun android.graphics.Bitmap.asImageBitmap(): ImageBitmap = skia.asComposeImageBitmap()
fun android.graphics.RenderEffect.asComposeRenderEffect(): RenderEffect = sk.deSkia()
fun ImageBitmap.asAndroidBitmap(): android.graphics.Bitmap = android.graphics.Bitmap(asSkiaBitmap())
