@file:Suppress("unused", "UNUSED_PARAMETER")

package android.media

import android.os.Handler

/** Una salida de sonido de Windows. */
class AudioDeviceInfo(val id: Int, val type: Int, val productName: CharSequence, val isSink: Boolean = true) {
    companion object {
        const val TYPE_BUILTIN_EARPIECE = 1; const val TYPE_BUILTIN_SPEAKER = 2; const val TYPE_WIRED_HEADSET = 3; const val TYPE_WIRED_HEADPHONES = 4
        const val TYPE_LINE_ANALOG = 5; const val TYPE_BLUETOOTH_SCO = 7; const val TYPE_BLUETOOTH_A2DP = 8; const val TYPE_HDMI = 9; const val TYPE_USB_DEVICE = 11
        const val TYPE_USB_ACCESSORY = 12; const val TYPE_USB_HEADSET = 22; const val TYPE_HEARING_AID = 23; const val TYPE_BLE_HEADSET = 26; const val TYPE_BLE_SPEAKER = 27
        const val TYPE_DOCK = 13; const val TYPE_LINE_DIGITAL = 6; const val TYPE_HDMI_ARC = 10; const val TYPE_AUX_LINE = 19; const val TYPE_REMOTE_SUBMIX = 25
    }
}

abstract class AudioDeviceCallback {
    open fun onAudioDevicesAdded(nuevos: Array<out AudioDeviceInfo>?) {}
    open fun onAudioDevicesRemoved(quitados: Array<out AudioDeviceInfo>?) {}
}

class AudioAttributes private constructor() {
    class Builder { fun setUsage(u: Int) = this; fun setContentType(c: Int) = this; fun build() = AudioAttributes() }
    companion object { const val USAGE_MEDIA = 1; const val CONTENT_TYPE_MUSIC = 2 }
}

/** El volumen es el de la app (no toca el de Windows) y las salidas, las que da mpv. Los pone el motor en [Puente]. */
class AudioManager {
    interface Puente {
        var volumen: Int
        val salidas: List<AudioDeviceInfo>
        fun alCambiarSalidas(f: () -> Unit): () -> Unit
    }

    fun getStreamMaxVolume(f: Int) = 100
    fun getStreamVolume(f: Int) = puente?.volumen ?: 100
    fun setStreamVolume(f: Int, v: Int, banderas: Int) { puente?.volumen = v.coerceIn(0, 100) }
    fun getDevices(f: Int): Array<AudioDeviceInfo> = puente?.salidas.orEmpty().toTypedArray()
    fun getAudioDevicesForAttributes(a: AudioAttributes): List<AudioDeviceInfo> = emptyList()

    private val avisos = HashMap<AudioDeviceCallback, () -> Unit>()
    fun registerAudioDeviceCallback(c: AudioDeviceCallback, h: Handler) { puente?.alCambiarSalidas { h.post { c.onAudioDevicesAdded(null) } }?.let { avisos[c] = it } }
    fun unregisterAudioDeviceCallback(c: AudioDeviceCallback) { avisos.remove(c)?.invoke() }

    companion object {
        const val STREAM_MUSIC = 3
        const val GET_DEVICES_OUTPUTS = 2
        @Volatile var puente: Puente? = null
    }
}

/** Aquí no hace falta: el decodificador del PC no reserva memoria de más por pedirle un tramo largo. */
class MediaMetadataRetriever {
    fun setDataSource(c: android.content.Context, u: android.net.Uri) {}
    fun extractMetadata(que: Int): String? = null
    fun release() {}
    companion object { const val METADATA_KEY_DURATION = 9 }
}
