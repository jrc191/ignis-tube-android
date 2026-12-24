package androidx.core.content.res

import android.content.Context
import android.graphics.Typeface

@Suppress("UNUSED_PARAMETER")
object ResourcesCompat { fun getFont(c: Context, id: Int): Typeface = Typeface(org.jetbrains.skia.FontMgr.default.makeFromData(org.jetbrains.skia.Data.makeFromBytes(dev.arranque.musica.R.bytes(id)))) }
