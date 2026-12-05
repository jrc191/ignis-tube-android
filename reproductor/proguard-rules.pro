# Reglas propias de R8 para la versión publicada. Media3, WorkManager, Compose y kotlinx.serialization traen las suyas.

# FFmpeg (nextlib): la parte nativa busca métodos y campos de estas clases por su nombre.
-keep class io.github.anilbeesetti.nextlib.** { *; }

# Y también los búferes de Media3 que rellena el código nativo. La extensión oficial de FFmpeg trae esta regla; nextlib,
# que la sustituye, puede no traerla.
-keep class androidx.media3.decoder.** { *; }

# WorkManager guarda sus trabajos en una base de datos de Room que se crea buscando su constructor vacío por reflexión.
# La regla que trae Room 2.6 (la que usa WorkManager 2.10) conserva la clase pero no el constructor, y R8 en modo
# completo lo quitaba: la app se cerraba al arrancar (NoSuchMethodException: WorkDatabase_Impl.<init>).
-keep class * extends androidx.room.RoomDatabase { <init>(); }
# Las clases de WorkManager que también se crean por su nombre con el constructor vacío.
-keep class * extends androidx.work.InputMerger { <init>(); }

# Sin renombrar: casi todos los cierres al arrancar con R8 vienen de algo que se busca por su nombre (código nativo,
# reflexión). La fluidez sale de optimizar y quitar lo que no se usa, no de los nombres cortos.
-dontobfuscate

# Trazas de error legibles en los informes de fallo.
-keepattributes SourceFile,LineNumberTable
