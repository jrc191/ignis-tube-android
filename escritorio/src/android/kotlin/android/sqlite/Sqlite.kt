@file:Suppress("unused")

package android.database.sqlite

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import java.io.Closeable
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.util.concurrent.locks.ReentrantLock

class SQLiteException(m: String?, e: Throwable?) : RuntimeException(m, e)

/** SQLite por JDBC con las funciones de Android. Una conexión, con las transacciones por hilo como allí. */
class SQLiteDatabase internal constructor(archivo: File) : Closeable {
    private val con: Connection = DriverManager.getConnection("jdbc:sqlite:${archivo.path}")
    private val cerrojo = ReentrantLock()
    private var bien = false

    private inline fun <T> con(f: () -> T): T {
        cerrojo.lock()
        try { return f() } catch (e: java.sql.SQLException) { throw SQLiteException(e.message, e) } finally { cerrojo.unlock() }
    }

    private fun PreparedStatement.poner(args: Array<out Any?>) = apply { args.forEachIndexed { i, a -> when (a) { is Float -> setDouble(i + 1, a.toDouble()); else -> setObject(i + 1, a) } } }

    fun execSQL(sql: String) { con { con.createStatement().use { it.execute(sql) } } }
    fun execSQL(sql: String, args: Array<out Any?>) { con { con.prepareStatement(sql).use { it.poner(args).execute() } } }

    /** Android pasa los argumentos como texto; SQLite solo los convierte si se comparan con una columna, así que los enteros van como tales. */
    fun rawQuery(sql: String, args: Array<out String?>?): Cursor = con {
        con.prepareStatement(sql).use { p ->
            args?.forEachIndexed { i, a -> p.setString(i + 1, a) }
            p.executeQuery().use { r ->
                val n = r.metaData.columnCount
                val filas = ArrayList<List<Any?>>()
                while (r.next()) filas += (1..n).map(r::getObject)
                Cursor((1..n).map(r.metaData::getColumnLabel), filas)
            }
        }
    }

    fun delete(tabla: String, donde: String?, args: Array<out String?>?): Int =
        con { con.prepareStatement("DELETE FROM $tabla" + (donde?.let { " WHERE $it" } ?: "")).use { it.poner(args ?: emptyArray()).executeUpdate() } }

    fun update(tabla: String, v: ContentValues, donde: String?, args: Array<out String?>?): Int = con {
        con.prepareStatement("UPDATE $tabla SET " + v.valores.keys.joinToString { "$it=?" } + (donde?.let { " WHERE $it" } ?: ""))
            .use { it.poner(arrayOf(*v.valores.values.toTypedArray(), *(args ?: emptyArray()))).executeUpdate() }
    }

    fun insert(tabla: String, nulo: String?, v: ContentValues): Long = try { insertWithOnConflict(tabla, nulo, v, CONFLICT_NONE) } catch (_: SQLiteException) { -1L }
    fun insertOrThrow(tabla: String, nulo: String?, v: ContentValues): Long = insertWithOnConflict(tabla, nulo, v, CONFLICT_NONE)

    fun insertWithOnConflict(tabla: String, nulo: String?, v: ContentValues, conflicto: Int): Long = con {
        val o = when (conflicto) { CONFLICT_IGNORE -> "OR IGNORE "; CONFLICT_REPLACE -> "OR REPLACE "; else -> "" }
        val hechas = con.prepareStatement("INSERT ${o}INTO $tabla(${v.valores.keys.joinToString()}) VALUES(${v.valores.keys.joinToString { "?" }})").use { it.poner(v.valores.values.toTypedArray()).executeUpdate() }
        if (hechas == 0) -1L else con.createStatement().use { s -> s.executeQuery("SELECT last_insert_rowid()").use { it.next(); it.getLong(1) } }
    }

    // Anidadas cuentan como una, igual que en Android.
    fun beginTransaction() { cerrojo.lock(); if (cerrojo.holdCount == 1) { bien = false; con.autoCommit = false } }
    fun beginTransactionNonExclusive() = beginTransaction()
    fun setTransactionSuccessful() { if (cerrojo.holdCount == 1) bien = true }
    fun endTransaction() {
        try { if (cerrojo.holdCount == 1) { if (bien) con.commit() else con.rollback(); con.autoCommit = true } } finally { cerrojo.unlock() }
    }

    fun setForeignKeyConstraintsEnabled(si: Boolean) = execSQL("PRAGMA foreign_keys=${if (si) "ON" else "OFF"}")
    fun enableWriteAheadLogging() = execSQL("PRAGMA journal_mode=WAL").also { execSQL("PRAGMA synchronous=NORMAL") }
    var version: Int
        get() = rawQuery("PRAGMA user_version", null).let { it.moveToFirst(); it.getInt(0) }
        set(v) = execSQL("PRAGMA user_version=$v")
    override fun close() { con { con.close() } }

    companion object { const val CONFLICT_NONE = 0; const val CONFLICT_IGNORE = 4; const val CONFLICT_REPLACE = 5 }
}

abstract class SQLiteOpenHelper(private val contexto: Context, private val nombre: String, fabrica: Any?, private val version: Int) : Closeable {
    private var abierta: SQLiteDatabase? = null
    val writableDatabase: SQLiteDatabase get() = synchronized(this) { abierta ?: abrir().also { abierta = it } }
    val readableDatabase: SQLiteDatabase get() = writableDatabase

    private fun abrir(): SQLiteDatabase {
        val db = SQLiteDatabase(contexto.getDatabasePath(nombre))
        onConfigure(db)
        val v = db.version
        if (v != version) {
            db.beginTransaction()
            try {
                if (v == 0) onCreate(db) else if (v < version) onUpgrade(db, v, version)
                db.version = version
                db.setTransactionSuccessful()
            } finally { db.endTransaction() }
        }
        return db
    }

    open fun onConfigure(db: SQLiteDatabase) {}
    abstract fun onCreate(db: SQLiteDatabase)
    abstract fun onUpgrade(db: SQLiteDatabase, antigua: Int, nueva: Int)
    override fun close() { synchronized(this) { abierta?.close(); abierta = null } }
}
