@file:Suppress("unused")

package androidx.activity

/** Un paso del gesto de volver atrás: en el PC no hay gesto, solo existe el tipo. */
class BackEventCompat(val progress: Float, val swipeEdge: Int, val touchX: Float = 0f, val touchY: Float = 0f) { companion object { const val EDGE_LEFT = 0; const val EDGE_RIGHT = 1 } }
