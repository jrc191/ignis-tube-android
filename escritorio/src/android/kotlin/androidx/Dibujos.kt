package androidx.core.graphics.drawable

import android.graphics.Bitmap
import android.graphics.drawable.Drawable

@Suppress("EXTENSION_SHADOWED_BY_MEMBER")
fun Drawable.toBitmap(width: Int, height: Int): Bitmap = this.toBitmap(width, height)
