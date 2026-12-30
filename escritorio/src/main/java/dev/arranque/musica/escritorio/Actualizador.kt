package dev.arranque.musica.escritorio

import java.awt.Desktop
import java.io.File

/**
 * La app se actualiza sola: descargada la versión nueva, se cierra, se cambia por ella sin enseñar ningún instalador y se vuelve a
 * abrir. Windows no deja sustituir un programa en marcha, así que lo hace un pequeño script que espera a que se cierre.
 */
internal object Actualizador {
    /** Con lo que se abre la app al terminar: `--actualizada=1` si estaba sonando, y `--sin-actualizar=<código>` si Windows no pudo. */
    const val BIEN = "--actualizada="
    const val MAL = "--sin-actualizar="

    private val carpeta get() = File(CARPETA, "actualizacion")

    /** Prepara el cambio por la versión de `msi`. Después hay que cerrar la app. false si esto no es la app instalada en Windows. */
    fun preparar(msi: File, sonando: Boolean): Boolean {
        val exe = System.getProperty("jpackage.app-path")?.let(::File)?.takeIf { it.isFile && it.extension.equals("exe", ignoreCase = true) } ?: return false
        carpeta.mkdirs()
        val propio = File(carpeta, "nueva.msi")
        msi.copyTo(propio, overwrite = true); msi.delete()
        // Con BOM: sin él, el PowerShell de Windows no lee bien las tildes de las rutas.
        val guion = File(carpeta, "actualizar.ps1").apply { writeText("\uFEFF" + guion(exe, propio, File(carpeta, "registro.txt"), sonando)) }
        ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden", "-File", guion.path)
            .directory(File(System.getProperty("java.io.tmpdir"))).redirectErrorStream(true).redirectOutput(File(carpeta, "salida.txt")).start().outputStream.close()
        return true
    }

    internal fun guion(exe: File, msi: File, registro: File, sonando: Boolean): String {
        fun t(s: String) = "'" + s.replace("'", "''") + "'"
        return """
            ${'$'}exe = ${t(exe.path)}
            function Abiertas { @(Get-Process | Where-Object { ${'$'}_.Path -eq ${'$'}exe }) }
            for (${'$'}i = 0; ${'$'}i -lt 100 -and (Abiertas).Count; ${'$'}i++) { Start-Sleep -Milliseconds 200 }
            Abiertas | Stop-Process -Force
            Start-Sleep -Milliseconds 300
            ${'$'}p = Start-Process msiexec.exe -ArgumentList ${t("/i \"${msi.path}\" /qn /norestart /l* \"${registro.path}\"")} -Wait -PassThru
            ${'$'}c = ${'$'}p.ExitCode
            if (${'$'}c -eq 0 -or ${'$'}c -eq 3010) { ${'$'}con = ${t(BIEN + if (sonando) "1" else "0")} } else { ${'$'}con = ${t(MAL)} + ${'$'}c }
            Start-Process ${'$'}exe -ArgumentList ${'$'}con -WorkingDirectory (Split-Path ${'$'}exe)
        """.trimIndent().replace("\n", "\r\n") + "\r\n"
    }

    /** Lo que se descargó ya no hace falta. */
    fun limpiar() { listOf("nueva.msi", "actualizar.ps1").forEach { File(carpeta, it).delete() } }

    /** El último recurso, si no se pudo cambiar sola: el instalador de siempre. */
    fun abrirInstalador() { try { File(carpeta, "nueva.msi").takeIf { it.isFile }?.let { Desktop.getDesktop().open(it) } } catch (_: Exception) {} }
}
