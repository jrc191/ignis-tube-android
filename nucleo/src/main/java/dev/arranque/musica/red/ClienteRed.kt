package dev.arranque.musica.red

/** Reglas del lado de la tele del contrato v1, sin Android: así se prueban en la JVM. */
object ClienteRed {
    /** Si la tele entiende a este móvil (misma versión del contrato). */
    fun compatible(version: Int): Boolean = version == ContratoRed.VERSION

    /** Base de las rutas del móvil: `http://host:puerto`, con corchetes si es IPv6 (y el `%` de su zona escapado). */
    fun base(host: String, puerto: Int): String {
        val h = host.trim().removePrefix("[").removeSuffix("]")
        val enUrl = if (':' in h) "[" + h.replace("%", "%25") + "]" else h
        return "http://$enUrl:$puerto"
    }

    /**
     * Lo que se escribe a mano para conectar sin NSD: «192.168.1.20» o «192.168.1.20:47321» (también con «http://»).
     * Sin puerto, el preferido del contrato. Null si no parece una dirección.
     */
    fun leerDireccion(texto: String): Pair<String, Int>? {
        val t = texto.trim().removePrefix("http://").trimEnd('/')
        if (t.isEmpty() || ' ' in t) return null
        val (host, puerto) = when {
            t.startsWith("[") -> {
                val fin = t.indexOf(']').takeIf { it > 0 } ?: return null
                t.substring(1, fin) to t.substring(fin + 1).removePrefix(":").ifEmpty { null }
            }
            t.count { it == ':' } == 1 -> t.substringBefore(':') to t.substringAfter(':')
            else -> t to null
        }
        if (host.isBlank() || host.any { !(it.isLetterOrDigit() || it in ".-:%") }) return null
        val p = if (puerto == null) ContratoRed.PUERTO_PREFERIDO else puerto.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        return host to p
    }

    /** El código que se teclea: solo sus cifras. Vale si son 6 (el móvil lo enseña así). */
    fun limpiarCodigo(texto: String): String = texto.filter { it.isDigit() }.take(6)
    fun codigoCompleto(texto: String): Boolean = limpiarCodigo(texto).length == 6

    /**
     * La biblioteca tras sincronizar: si el móvil dice que no cambió desde la revisión que se tiene, la que se tiene; si
     * no, la nueva. Una respuesta `sinCambios` sin biblioteca previa (no debería pasar) da la nueva, vacía.
     */
    fun aplicar(anterior: BibliotecaRed?, nueva: BibliotecaRed): BibliotecaRed =
        if (nueva.sinCambios && anterior != null && anterior.rev == nueva.rev) anterior else nueva

    /** Revisión que se manda en `?desde=`: la de la biblioteca guardada, si tiene canciones. */
    fun desde(anterior: BibliotecaRed?): String? = anterior?.takeIf { it.canciones.isNotEmpty() }?.rev
}
