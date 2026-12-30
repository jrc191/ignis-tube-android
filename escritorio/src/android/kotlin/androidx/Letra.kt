package androidx.compose.ui.text.font

import androidx.compose.ui.text.platform.Font

/** `Font(R.font.…)` de Android, desde los recursos del programa. */
fun Font(resId: Int, weight: FontWeight = FontWeight.Normal, style: FontStyle = FontStyle.Normal, variationSettings: FontVariation.Settings): Font =
    Font("fuente-$resId-${weight.weight}", dev.arranque.musica.R.bytes(resId), weight, style, variationSettings)
