@file:Suppress("unused")

package androidx.compose.ui.platform

import android.content.Context
import android.content.res.Configuration
import android.view.View
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.compositionLocalOf

// Los da la ventana (escritorio/Principal).
val LocalContext = staticCompositionLocalOf<Context> { error("Sin contexto") }
val LocalConfiguration = compositionLocalOf { Configuration() }
val LocalView = staticCompositionLocalOf<View> { error("Sin vista") }
