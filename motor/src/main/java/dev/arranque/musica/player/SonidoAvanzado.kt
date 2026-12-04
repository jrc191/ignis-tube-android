package dev.arranque.musica.player

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import androidx.annotation.RequiresApi
import androidx.media3.common.C
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.id3.InternalFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment

/** Valores de ReplayGain que trae el propio archivo (etiquetas Vorbis/FLAC, ID3 de MP3 y «iTunes» de M4A). */
@UnstableApi
object ReplayGain {
    class Datos(val pistaDb: Float?, val albumDb: Float?, val picoPista: Float?)

    fun leer(pistas: Tracks): Datos {
        var pista: Float? = null; var album: Float? = null; var pico: Float? = null
        for (g in pistas.groups) {
            if (g.type != C.TRACK_TYPE_AUDIO) continue
            for (i in 0 until g.length) {
                val m = g.getTrackFormat(i).metadata ?: continue
                for (k in 0 until m.length()) {
                    val e = m.get(k)
                    val clave: String; val valor: String
                    when (e) {
                        is VorbisComment -> { clave = e.key; valor = e.value }
                        is TextInformationFrame -> { clave = e.description ?: continue; valor = e.values.firstOrNull() ?: continue }
                        is InternalFrame -> { clave = e.description; valor = e.text }
                        else -> continue
                    }
                    when (clave.uppercase()) {
                        "REPLAYGAIN_TRACK_GAIN" -> pista = decibelios(valor) ?: pista
                        "REPLAYGAIN_ALBUM_GAIN" -> album = decibelios(valor) ?: album
                        "REPLAYGAIN_TRACK_PEAK" -> pico = valor.trim().replace(',', '.').toFloatOrNull() ?: pico
                    }
                }
            }
        }
        return Datos(pista, album, pico)
    }

    private fun decibelios(t: String): Float? = t.lowercase().replace("db", "").trim().replace(',', '.').toFloatOrNull()
}

/**
 * Salida USB bit-perfect (Android 14+): pide al sistema que mande al DAC el audio tal cual, sin mezclarlo ni cambiarle la
 * frecuencia. Solo funciona si el DAC lo admite y la frecuencia de la canción coincide con una de las suyas.
 */
object BitPerfectUsb {
    @RequiresApi(34)
    fun aplicar(contexto: Context, activar: Boolean, salidaId: Int?, frecuencia: Int): Boolean {
        return try {
            val am = contexto.getSystemService(AudioManager::class.java)
            val atributos = android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build()
            val usb = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
            val dispositivo = usb.firstOrNull { it.id == salidaId } ?: usb.firstOrNull() ?: return false
            if (!activar) { am.clearPreferredMixerAttributes(atributos, dispositivo); return false }
            val admitidos = am.getSupportedMixerAttributes(dispositivo).filter { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
            val elegido = admitidos.filter { it.format.sampleRate == frecuencia }.maxByOrNull { bits(it.format.encoding) }
            if (elegido == null) { am.clearPreferredMixerAttributes(atributos, dispositivo); return false }
            am.setPreferredMixerAttributes(atributos, dispositivo, elegido)
        } catch (_: Exception) {
            false
        }
    }

    private fun bits(e: Int) = when (e) {
        AudioFormat.ENCODING_PCM_16BIT -> 16; AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
        AudioFormat.ENCODING_PCM_32BIT -> 32; AudioFormat.ENCODING_PCM_FLOAT -> 33; else -> 0
    }
}
