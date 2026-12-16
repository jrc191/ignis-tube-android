# Reglas propias de R8 para la app de la tele (las mismas que el móvil, sin WorkManager).

# FFmpeg (nextlib): la parte nativa busca métodos y campos de estas clases por su nombre.
-keep class io.github.anilbeesetti.nextlib.** { *; }
-keep class androidx.media3.decoder.** { *; }

# Sin renombrar: lo que se busca por su nombre (código nativo, reflexión) no se rompe.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable
