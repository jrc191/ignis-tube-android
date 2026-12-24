@file:Suppress("unused")

package androidx.activity.result.contract

import android.net.Uri
import androidx.activity.compose.Dialogos
import androidx.activity.result.PickVisualMediaRequest

object ActivityResultContracts {
    interface Contrato<I, O> { fun pedir(i: I): O }

    class RequestPermission : Contrato<String, Boolean> { override fun pedir(i: String) = true }
    class OpenDocumentTree : Contrato<Uri?, Uri?> { override fun pedir(i: Uri?) = Dialogos.carpeta("Elige una carpeta con música") }
    class OpenDocument : Contrato<Array<String>, Uri?> {
        override fun pedir(i: Array<String>) = Dialogos.abrir("Abrir", if (i.any { "json" in it }) listOf("json") else if (i.any { "mpegurl" in it }) listOf("m3u", "m3u8") else emptyList())
    }
    class CreateDocument(private val tipo: String) : Contrato<String, Uri?> { override fun pedir(i: String) = Dialogos.guardar("Guardar", i) }
    class PickVisualMedia : Contrato<PickVisualMediaRequest, Uri?> {
        object ImageOnly
        override fun pedir(i: PickVisualMediaRequest) = Dialogos.abrir("Elige una foto", listOf("jpg", "jpeg", "png", "webp"))
    }
}
