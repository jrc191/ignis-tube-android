package dev.arranque.musica.escritorio

import dev.arranque.musica.escritorio.linux.Linux
import java.awt.Desktop
import java.io.File

/**
 * La app se actualiza sola: descargada la versión nueva, se cierra, se cambia por ella sin enseñar ningún instalador y se vuelve a
 * abrir. Windows no deja sustituir un programa en marcha, así que lo hace un pequeño script que espera a que se cierre; en Linux,
 * igual, con el programa en la carpeta del usuario.
 */
internal object Actualizador {
    /** Con lo que se abre la app al terminar: `--actualizada=1` si estaba sonando, y `--sin-actualizar=<código>` si no se pudo. */
    const val BIEN = "--actualizada="
    const val MAL = "--sin-actualizar="

    private val carpeta get() = File(CARPETA, "actualizacion")

    /** Prepara el cambio por la versión de `msi` (en Linux, un `.tar.gz`). Después hay que cerrar la app. false si esto no es la app instalada. */
    fun preparar(msi: File, sonando: Boolean): Boolean {
        if (Linux.es) return prepararEnLinux(msi, sonando)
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

    /** `…/ignis-tube/bin/ignis-tube`: se cambia la carpeta entera, y si algo falla se deja la que había. */
    private fun prepararEnLinux(paquete: File, sonando: Boolean): Boolean {
        val exe = System.getProperty("jpackage.app-path")?.let(::File)?.takeIf { it.isFile } ?: return false
        val programa = exe.parentFile.parentFile
        if (!programa.parentFile.canWrite()) return false
        carpeta.mkdirs()
        val propio = File(carpeta, "nueva.tar.gz")
        paquete.copyTo(propio, overwrite = true); paquete.delete()
        val guion = File(carpeta, "actualizar.sh").apply { writeText(guionLinux(programa, exe, propio, ProcessHandle.current().pid(), sonando)) }
        ProcessBuilder("setsid", "sh", guion.path).directory(carpeta).redirectErrorStream(true).redirectOutput(File(carpeta, "salida.txt")).apply { environment().keys.removeIf { it.startsWith("_JPACKAGE") || it == "LD_LIBRARY_PATH" } }.start().outputStream.close()
        return true
    }

    internal fun guionLinux(programa: File, exe: File, paquete: File, pid: Long, sonando: Boolean): String {
        fun t(s: String) = "'" + s.replace("'", "'\\''") + "'"
        return """
            programa=${t(programa.path)}; exe=${t(exe.path)}; paquete=${t(paquete.path)}
            i=0; while kill -0 $pid 2>/dev/null && [ ${'$'}i -lt 100 ]; do sleep 0.2; i=${'$'}((i+1)); done
            kill -9 $pid 2>/dev/null
            rm -rf "${'$'}programa.nueva" "${'$'}programa.vieja"
            con=${t(MAL)}1
            if mkdir "${'$'}programa.nueva" && tar -xzf "${'$'}paquete" -C "${'$'}programa.nueva" --strip-components=1 && [ -x "${'$'}programa.nueva/bin/${exe.name}" ]; then
              if mv "${'$'}programa" "${'$'}programa.vieja" && mv "${'$'}programa.nueva" "${'$'}programa"; then con=${t(BIEN + if (sonando) "1" else "0")}
              else con=${t(MAL)}2; [ -d "${'$'}programa" ] || mv "${'$'}programa.vieja" "${'$'}programa"; fi
            fi
            rm -rf "${'$'}programa.nueva" "${'$'}programa.vieja"
            # Los accesos del menú pueden haber cambiado con la versión.
            sh "${'$'}programa/instalar.sh" --accesos
            cd / && exec "${'$'}exe" "${'$'}con"
        """.trimIndent() + "\n"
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
    fun limpiar() { listOf("nueva.msi", "actualizar.ps1", "nueva.tar.gz", "actualizar.sh").forEach { File(carpeta, it).delete() } }

    /** El último recurso, si no se pudo cambiar sola: el instalador de siempre. */
    fun abrirInstalador() { try { File(carpeta, "nueva.msi").takeIf { it.isFile }?.let { Desktop.getDesktop().open(it) } } catch (_: Exception) {} }
}
