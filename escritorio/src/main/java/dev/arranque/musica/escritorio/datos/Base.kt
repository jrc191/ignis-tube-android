package dev.arranque.musica.escritorio.datos

import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet

/**
 * SQLite de la app de Windows. Una sola conexión, protegida por un cerrojo: es rápida, gasta poco y no hay «base ocupada».
 * El esquema va por versiones (`user_version`): para cambiarlo se añade un paso a [PASOS], nunca se edita uno publicado.
 */
class Base(archivo: File) : java.io.Closeable {
    private val con: Connection

    init {
        archivo.absoluteFile.parentFile.mkdirs()
        con = DriverManager.getConnection("jdbc:sqlite:${archivo.path}")
        con.createStatement().use { s ->
            s.execute("PRAGMA journal_mode=WAL"); s.execute("PRAGMA synchronous=NORMAL"); s.execute("PRAGMA foreign_keys=ON"); s.execute("PRAGMA cache_size=-2048")
        }
        val v = leer("PRAGMA user_version") { it.getInt(1) }.first()
        for (i in v until PASOS.size) enTransaccion {
            PASOS[i].split(";").map { it.trim() }.filter { it.isNotEmpty() }.forEach { sql -> con.createStatement().use { it.execute(sql) } }
            con.createStatement().use { it.execute("PRAGMA user_version=${i + 1}") }
        }
    }

    private fun PreparedStatement.con(args: Array<out Any?>) = apply { args.forEachIndexed { i, a -> setObject(i + 1, a) } }

    @Synchronized
    fun <T> leer(sql: String, vararg args: Any?, fila: (ResultSet) -> T): List<T> =
        con.prepareStatement(sql).use { s -> s.con(args).executeQuery().use { r -> buildList { while (r.next()) add(fila(r)) } } }

    @Synchronized
    fun escribir(sql: String, vararg args: Any?): Int = con.prepareStatement(sql).use { it.con(args).executeUpdate() }

    /** Lo mismo con muchas filas, preparándolo una vez. */
    @Synchronized
    fun enLote(sql: String, filas: List<Array<Any?>>) = con.prepareStatement(sql).use { s -> filas.forEach { s.con(it).addBatch() }; s.executeBatch(); Unit }

    @Synchronized
    fun <T> enTransaccion(f: () -> T): T {
        if (!con.autoCommit) return f()
        con.autoCommit = false
        try { return f().also { con.commit() } } catch (e: Throwable) { con.rollback(); throw e } finally { con.autoCommit = true }
    }

    @Synchronized override fun close() = con.close()

    private companion object {
        val PASOS = listOf(
            """
            CREATE TABLE ajuste(clave TEXT PRIMARY KEY, valor TEXT NOT NULL) WITHOUT ROWID;
            CREATE TABLE carpeta(ruta TEXT PRIMARY KEY) WITHOUT ROWID;
            CREATE TABLE cancion(id TEXT PRIMARY KEY, uri TEXT NOT NULL, titulo TEXT NOT NULL, artista TEXT NOT NULL, album TEXT NOT NULL,
              duracion INTEGER NOT NULL, pista INTEGER NOT NULL, formato TEXT NOT NULL, carpeta TEXT NOT NULL, lrc TEXT, anadida INTEGER NOT NULL,
              anio INTEGER NOT NULL, genero TEXT NOT NULL, modificada INTEGER NOT NULL DEFAULT 0) WITHOUT ROWID;
            CREATE INDEX cancion_carpeta ON cancion(carpeta);
            CREATE TABLE favorita(cancion TEXT PRIMARY KEY, cuando INTEGER NOT NULL) WITHOUT ROWID;
            CREATE TABLE lista(id INTEGER PRIMARY KEY AUTOINCREMENT, nombre TEXT NOT NULL, descripcion TEXT NOT NULL DEFAULT '', creada INTEGER NOT NULL);
            CREATE TABLE lista_cancion(lista INTEGER NOT NULL REFERENCES lista(id) ON DELETE CASCADE, posicion INTEGER NOT NULL, cancion TEXT NOT NULL,
              PRIMARY KEY(lista, posicion)) WITHOUT ROWID;
            CREATE TABLE escucha(cancion TEXT NOT NULL, dia INTEGER NOT NULL, hora INTEGER NOT NULL, veces INTEGER NOT NULL, ms INTEGER NOT NULL,
              ultima INTEGER NOT NULL, PRIMARY KEY(cancion, dia, hora)) WITHOUT ROWID;
            CREATE TABLE letra(cancion TEXT PRIMARY KEY, texto TEXT, buscada INTEGER NOT NULL) WITHOUT ROWID;
            CREATE TABLE seguido(id TEXT PRIMARY KEY, nombre TEXT NOT NULL, foto TEXT, modo TEXT NOT NULL, desde INTEGER NOT NULL, conocidos TEXT NOT NULL) WITHOUT ROWID
            """,
        )
    }
}
