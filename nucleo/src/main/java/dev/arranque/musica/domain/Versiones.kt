package dev.arranque.musica.domain

/** Número de versión semántico («0.4.0», «v0.5.0-beta.2»), comparable según semver. */
data class VersionSemantica(val numeros: List<Int>, val previa: List<String>) : Comparable<VersionSemantica> {
    val esPrevia: Boolean get() = previa.isNotEmpty()

    override fun compareTo(other: VersionSemantica): Int {
        for (i in 0 until maxOf(numeros.size, other.numeros.size, 3)) {
            val c = numeros.getOrElse(i) { 0 }.compareTo(other.numeros.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        // Una versión sin «-beta…» es posterior a cualquiera de sus previas.
        if (previa.isEmpty() || other.previa.isEmpty()) return other.previa.size.coerceAtMost(1) - previa.size.coerceAtMost(1)
        for (i in 0 until minOf(previa.size, other.previa.size)) {
            val a = previa[i]; val b = other.previa[i]
            val na = a.toIntOrNull(); val nb = b.toIntOrNull()
            val c = when {
                na != null && nb != null -> na.compareTo(nb)
                na != null -> -1
                nb != null -> 1
                else -> a.compareTo(b)
            }
            if (c != 0) return c
        }
        return previa.size.compareTo(other.previa.size)
    }

    override fun toString(): String = numeros.joinToString(".") + if (esPrevia) "-" + previa.joinToString(".") else ""

    companion object {
        /** Lee «v1.2.3-beta.1+build»; quita el sufijo «-prueba» de las compilaciones de depuración. null si no es una versión. */
        fun leer(texto: String?): VersionSemantica? {
            val t = texto?.trim()?.removePrefix("v")?.removePrefix("V")?.substringBefore('+')?.removeSuffix("-prueba") ?: return null
            if (t.isEmpty()) return null
            val base = t.substringBefore('-')
            val numeros = base.split('.').map { it.toIntOrNull() ?: return null }
            if (numeros.isEmpty() || numeros.size > 4) return null
            val previa = if ('-' in t) t.substringAfter('-').split('.').filter { it.isNotEmpty() } else emptyList()
            return VersionSemantica(numeros, previa)
        }
    }
}

/** `huella`: su SHA-256, si se sabe. */
data class ArchivoPublicado(val nombre: String, val url: String, val bytes: Long, val huella: String? = null)

/** Una versión publicada (p. ej. una release de GitHub). */
data class Publicacion(
    val etiqueta: String,
    val nombre: String,
    val notas: String,
    val previa: Boolean,
    val borrador: Boolean,
    val url: String,
    val archivos: List<ArchivoPublicado>,
) {
    val version: VersionSemantica? get() = VersionSemantica.leer(etiqueta)
}

object Versiones {
    /**
     * La publicación más nueva que la versión instalada, o null si no hay. Las versiones previas (beta, rc…) solo se
     * ofrecen a quien ya usa una previa; los borradores y las que se han decidido omitir, nunca.
     */
    fun novedad(actual: String, publicadas: List<Publicacion>, omitida: String? = null): Publicacion? {
        val instalada = VersionSemantica.leer(actual) ?: return null
        val omitir = VersionSemantica.leer(omitida)
        return publicadas.asSequence()
            .filter { !it.borrador }
            .mapNotNull { p -> p.version?.let { p to it } }
            .filter { (p, v) -> instalada.esPrevia || !(p.previa || v.esPrevia) }
            .filter { (_, v) -> v > instalada && (omitir == null || v.compareTo(omitir) != 0) }
            .maxByOrNull { it.second }?.first
    }

    /** El APK que se descarga: el que no es de depuración/prueba, si lo hay. */
    fun apk(p: Publicacion): ArchivoPublicado? {
        val apks = p.archivos.filter { it.nombre.endsWith(".apk", ignoreCase = true) }
        return apks.firstOrNull { a -> listOf("prueba", "debug", "depuracion").none { a.nombre.contains(it, ignoreCase = true) } } ?: apks.firstOrNull()
    }

    /** El número de compilación de un APK de prueba («IgnisTube-prueba-37.apk» → 37), o null si no lo lleva. */
    fun numeroPrueba(nombre: String): Int? =
        Regex("""-prueba-(\d+)\.(?:apk|msi|tar\.gz)$""", RegexOption.IGNORE_CASE).find(nombre)?.groupValues?.get(1)?.toIntOrNull()

    /**
     * Canal de pruebas: en la publicación `etiqueta` («movil-prueba», «tele-prueba»), el APK de prueba de esta app (de la
     * tele o del móvil) si su número es mayor que el `instalado` (el versionCode, que en las de prueba es ese número).
     */
    fun pruebaNueva(instalado: Long, publicadas: List<Publicacion>, etiqueta: String, tele: Boolean): Pair<Publicacion, ArchivoPublicado>? {
        val p = publicadas.firstOrNull { it.etiqueta == etiqueta && !it.borrador } ?: return null
        val apk = p.archivos.filter { esDeTele(it.nombre) == tele }
            .mapNotNull { a -> numeroPrueba(a.nombre)?.let { a to it } }
            .maxByOrNull { it.second } ?: return null
        return if (apk.second > instalado) p to apk.first else null
    }

    /**
     * El APK de una versión estable para este aparato: el de la tele o el del móvil y, entre los del móvil, el de su
     * arquitectura (`abis`, de más a menos preferida) o, si no hay, el universal.
     */
    fun apkPara(p: Publicacion, tele: Boolean, abis: List<String>): ArchivoPublicado? {
        val apks = p.archivos.filter { it.nombre.endsWith(".apk", ignoreCase = true) && esDeTele(it.nombre) == tele }
        if (tele) return apks.firstOrNull()
        val nombres = mapOf("arm64-v8a" to "arm64", "armeabi-v7a" to "armv7", "x86_64" to "x86_64", "x86" to "x86")
        for (abi in abis) {
            val n = nombres[abi] ?: continue
            apks.firstOrNull { it.nombre.endsWith("-$n.apk", ignoreCase = true) }?.let { return it }
        }
        return apks.firstOrNull { it.nombre.contains("universal", ignoreCase = true) } ?: apks.firstOrNull()
    }

    /** Lo que se instala en un PC con Windows (o Linux) de una versión, si lo lleva. */
    fun instalador(p: Publicacion, linux: Boolean): ArchivoPublicado? = p.archivos.firstOrNull { it.nombre.endsWith(if (linux) "-linux.tar.gz" else ".msi", ignoreCase = true) }

    private fun esDeTele(nombre: String) = nombre.contains("TV", ignoreCase = false)

    /** «12,3 MB». */
    fun tamano(bytes: Long): String = when {
        bytes <= 0 -> ""
        bytes < 1_000_000 -> "${(bytes + 999) / 1000} kB"
        else -> String.format(java.util.Locale.forLanguageTag("es"), "%.1f MB", bytes / 1_000_000.0)
    }

    /** De las notas de un APK de prueba, lo que ayuda a saber qué se instala: «feat/x · 4426890». Null si no lo dicen. */
    fun origenPrueba(notas: String): String? =
        Regex("""Rama (\S+), commit ([0-9a-f]{7,40})""").find(notas)?.destructured?.let { (rama, commit) -> "$rama · ${commit.take(7)}" }

    /** Notas en texto plano: sin almohadillas de títulos, negritas ni enlaces de Markdown; las viñetas quedan como «•». */
    fun notasLegibles(md: String, maxLineas: Int = 60): String =
        md.replace("\r", "").lines().asSequence()
            .map { it.trimEnd() }
            .map { it.replace(Regex("^#{1,6}\\s*"), "") }
            .map { it.replace(Regex("^(\\s*)[-*+]\\s+"), "$1• ") }
            .map { it.replace(Regex("\\*\\*(.+?)\\*\\*"), "$1").replace(Regex("__(.+?)__"), "$1").replace("`", "") }
            .map { it.replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1") }
            .filter { !it.startsWith("<!--") }
            .toList()
            .dropWhile { it.isBlank() }
            .fold(mutableListOf<String>()) { acc, l -> if (!(l.isBlank() && acc.lastOrNull()?.isBlank() == true)) acc += l; acc }
            .take(maxLineas)
            .joinToString("\n").trim()
}
