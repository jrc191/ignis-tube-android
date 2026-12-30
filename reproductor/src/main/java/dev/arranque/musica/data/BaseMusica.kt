package dev.arranque.musica.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Base local de la biblioteca y las listas (no sale del móvil; se sincroniza aparte). */
class BaseMusica(contexto: Context) : SQLiteOpenHelper(contexto.applicationContext, "musica.db", null, 23) {
    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        crearLetras(db)
        crearEscuchas(db)
        crearOcultas(db)
        crearEtiquetasPropias(db)
        crearLetrasBuscadas(db)
        crearNovedades(db)
        crearAnalisis(db)
        crearTransiciones(db)
        db.execSQL(
            """CREATE TABLE canciones(
                id TEXT PRIMARY KEY, uri TEXT NOT NULL, titulo TEXT NOT NULL, artista TEXT NOT NULL, album TEXT NOT NULL,
                duracion INTEGER NOT NULL, pista INTEGER NOT NULL, formato TEXT NOT NULL, carpeta TEXT NOT NULL,
                lrc_uri TEXT, modificado INTEGER NOT NULL, tamano INTEGER NOT NULL, anio INTEGER NOT NULL DEFAULT 0, genero TEXT NOT NULL DEFAULT '')"""
        )
        db.execSQL("CREATE INDEX ix_canciones_carpeta ON canciones(carpeta)")
        db.execSQL("CREATE TABLE carpetas(uri TEXT PRIMARY KEY)")
        db.execSQL("CREATE TABLE listas(id INTEGER PRIMARY KEY AUTOINCREMENT, nombre TEXT NOT NULL, descripcion TEXT NOT NULL DEFAULT '', portada TEXT, portada_cancion TEXT)")
        // Sin clave foránea a canciones: una canción que desaparece un momento (unidad desconectada) no se pierde de las listas.
        db.execSQL(
            """CREATE TABLE lista_canciones(
                lista_id INTEGER NOT NULL REFERENCES listas(id) ON DELETE CASCADE,
                cancion_id TEXT NOT NULL, orden INTEGER NOT NULL, PRIMARY KEY(lista_id, cancion_id))"""
        )
        crearMezclas(db)
        crearMezclasMix(db)
        crearDescubrir(db)
        crearVersiones(db)
        crearReglas(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, antigua: Int, nueva: Int) {
        // ALAC se guardaba como «m4a» y los AIFF, sin duración ni etiquetas: se releen en la próxima sincronización.
        if (antigua < 21) db.execSQL("UPDATE canciones SET modificado=-1 WHERE formato IN ('m4a','mp4','aiff','aif','aifc')")
        if (antigua < 2) crearLetras(db)
        if (antigua < 3) {
            db.execSQL("ALTER TABLE canciones ADD COLUMN anio INTEGER NOT NULL DEFAULT 0")
            // Fuerza releer las etiquetas en la próxima sincronización para rellenar el año.
            db.execSQL("UPDATE canciones SET modificado=-1")
        }
        if (antigua < 4) {
            db.execSQL("ALTER TABLE canciones ADD COLUMN genero TEXT NOT NULL DEFAULT ''")
            db.execSQL("UPDATE canciones SET modificado=-1")
            crearEscuchas(db)
        }
        if (antigua < 5) crearOcultas(db)
        if (antigua < 6) crearEtiquetasPropias(db)
        if (antigua < 7) crearLetrasBuscadas(db)
        if (antigua < 8) {
            db.execSQL("ALTER TABLE listas ADD COLUMN descripcion TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE listas ADD COLUMN portada TEXT")
        }
        if (antigua < 9) {
            db.execSQL("ALTER TABLE listas ADD COLUMN portada_cancion TEXT")
            crearNovedades(db)
        }
        // La versión 10 traía huellas acústicas (para duplicados por sonido); se quitaron. Se borran sus tablas para liberar espacio.
        if (antigua < 11) {
            db.execSQL("DROP TABLE IF EXISTS huellas")
            db.execSQL("DROP TABLE IF EXISTS misma_grabacion")
        }
        // El año de ID3v2.4 (MP3) no se leía: se releen solo las canciones que se quedaron sin año.
        if (antigua < 12) db.execSQL("UPDATE canciones SET modificado=-1 WHERE anio=0")
        if (antigua < 13) crearAnalisis(db)
        else if (antigua < 18) for (columna in listOf("intro_fin_ms", "outro_inicio_ms", "compas_inicio_ms", "compas_fin_ms")) {
            db.execSQL("ALTER TABLE analisis ADD COLUMN $columna INTEGER")
        }
        if (antigua < 14) crearTransiciones(db)
        else {
            if (antigua < 15) {
                db.execSQL("ALTER TABLE transiciones ADD COLUMN salida_ms INTEGER")
                db.execSQL("ALTER TABLE transiciones ADD COLUMN entrada_ms INTEGER")
            }
            if (antigua < 17) {
                db.execSQL("ALTER TABLE transiciones ADD COLUMN duracion_ms INTEGER")
                db.execSQL("ALTER TABLE transiciones ADD COLUMN curvas TEXT")
            }
        }
        if (antigua < 15) crearMezclas(db)
        if (antigua < 16) crearMezclasMix(db)
        if (antigua < 19) crearDescubrir(db)
        else if (antigua < 20) db.execSQL("ALTER TABLE estribillos ADD COLUMN version INTEGER NOT NULL DEFAULT 1")
        if (antigua < 22) crearVersiones(db)
        if (antigua < 23) crearReglas(db)
    }

    /** Listas que se rellenan solas: sus condiciones, en JSON ([dev.arranque.musica.domain.ListaPorReglas]). */
    private fun crearReglas(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS listas_reglas(id TEXT PRIMARY KEY, datos TEXT NOT NULL)")
    }

    /** Qué archivo suena en lugar de una canción de YouTube Music, elegido a mano; `cancion_id` nulo = siempre la de YouTube. */
    private fun crearVersiones(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS versiones_elegidas(enlinea_id TEXT PRIMARY KEY, cancion_id TEXT)")
    }

    /**
     * «Descubrir»: canciones descartadas para cada lista (se borran con la lista) y dónde empieza el estribillo de cada
     * canción (una caché, como `analisis`: no va en la copia de seguridad). `version`: la de cómo se buscó.
     */
    private fun crearDescubrir(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS descartes(lista_id INTEGER NOT NULL REFERENCES listas(id) ON DELETE CASCADE, " +
                "cancion_id TEXT NOT NULL, PRIMARY KEY(lista_id, cancion_id))"
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS estribillos(cancion_id TEXT PRIMARY KEY, ms INTEGER NOT NULL, version INTEGER NOT NULL DEFAULT 1)")
    }

    /**
     * Transiciones elegidas entre dos canciones concretas: estilo, segundos y, si se eligieron en el editor de mezcla,
     * dónde sale una y entra la otra, la duración exacta y las curvas de cada carril en JSON (null = automático).
     * Sin clave foránea: sobreviven a un reescaneo.
     */
    private fun crearTransiciones(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS transiciones(de_id TEXT NOT NULL, a_id TEXT NOT NULL, estilo TEXT NOT NULL, segundos INTEGER NOT NULL, " +
                "salida_ms INTEGER, entrada_ms INTEGER, duracion_ms INTEGER, curvas TEXT, PRIMARY KEY(de_id, a_id))"
        )
    }

    /**
     * Mezcla guardada de cada lista: el orden en que suena mezclada (el de la lista no se toca). Se borra con la lista;
     * sin clave foránea a canciones, como `lista_canciones`.
     */
    private fun crearMezclas(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS mezclas(lista_id INTEGER NOT NULL REFERENCES listas(id) ON DELETE CASCADE, " +
                "posicion INTEGER NOT NULL, cancion_id TEXT NOT NULL, PRIMARY KEY(lista_id, posicion))"
        )
    }

    /**
     * Análisis del sonido de cada canción (final real, tempo, tonalidad, intro, outro y compases). Es una caché: se puede
     * recalcular, así que no va en la copia de seguridad. `version` es la de los cálculos con que se hizo.
     */
    private fun crearAnalisis(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS analisis(cancion_id TEXT PRIMARY KEY, version INTEGER NOT NULL, fin_ms INTEGER, bpm REAL, camelot TEXT, " +
                "intro_fin_ms INTEGER, outro_inicio_ms INTEGER, compas_inicio_ms INTEGER, compas_fin_ms INTEGER)"
        )
    }

    /** Mezcla guardada de cada mix automático («Tus favoritas», «Mix de…»), por su clave. */
    private fun crearMezclasMix(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS mezclas_mix(clave TEXT NOT NULL, posicion INTEGER NOT NULL, cancion_id TEXT NOT NULL, PRIMARY KEY(clave, posicion))")
    }

    /** Favoritas e historial de escucha por día y hora (para las listas automáticas y los resúmenes por periodo). */
    private fun crearNovedades(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS favoritos(cancion_id TEXT PRIMARY KEY, fecha INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS escuchas_dia(cancion_id TEXT NOT NULL, dia INTEGER NOT NULL, hora INTEGER NOT NULL, veces INTEGER NOT NULL, ms INTEGER NOT NULL, PRIMARY KEY(cancion_id, dia, hora))")
    }

    /** Canciones cuya letra ya se buscó en línea (hubiera o no resultado): así la búsqueda automática solo ocurre la primera vez. */
    private fun crearLetrasBuscadas(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS letras_buscadas(cancion_id TEXT PRIMARY KEY)")
    }

    /** Etiquetas corregidas por el usuario. Van aparte de las del fichero (que no se tocan) y sobreviven a los reescaneos. */
    private fun crearEtiquetasPropias(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS etiquetas_propias(cancion_id TEXT PRIMARY KEY, titulo TEXT, artista TEXT, album TEXT)")
    }

    /** Canciones que el usuario ha ocultado por repetidas. Sin clave foránea: sobreviven a un reescaneo. */
    private fun crearOcultas(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS ocultas(cancion_id TEXT PRIMARY KEY)")
    }

    private fun crearEscuchas(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS escuchas(cancion_id TEXT PRIMARY KEY, veces INTEGER NOT NULL, ms INTEGER NOT NULL, ultima INTEGER NOT NULL)")
    }

    private fun crearLetras(db: SQLiteDatabase) {
        // Letras propias o descargadas a petición; van por id de canción y no tocan los ficheros del usuario.
        db.execSQL("CREATE TABLE IF NOT EXISTS letras(cancion_id TEXT PRIMARY KEY, texto TEXT NOT NULL)")
    }
}
