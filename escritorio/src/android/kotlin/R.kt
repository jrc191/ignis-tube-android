@file:Suppress("ClassName", "ConstPropertyName")

package dev.arranque.musica

/** Los recursos de la app del móvil, por el nombre con que van dentro del programa. */
object R {
    object font { const val inter = 1; const val manrope = 2 }
    object raw { const val intro_bienvenida = 11; const val intro_entrada = 12; const val intro_marca = 13 }
    object mipmap { const val ic_launcher = 21 }
    object drawable { const val ic_compartir = 31; const val ic_notificacion = 32 }
    object string { const val app_name = 41 }

    private val rutas = mapOf(1 to "fuentes/inter.ttf", 2 to "fuentes/manrope.ttf", 11 to "sonidos/intro_bienvenida.ogg", 12 to "sonidos/intro_entrada.ogg", 13 to "sonidos/intro_marca.ogg", 21 to "icono.png")
    fun ruta(id: Int): String = rutas.getValue(id)
    fun bytes(id: Int): ByteArray = R::class.java.classLoader.getResourceAsStream(ruta(id))!!.use { it.readBytes() }
    fun imagen(id: Int): android.graphics.Bitmap? = rutas[id]?.let { bytes(id) }?.let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }
}
