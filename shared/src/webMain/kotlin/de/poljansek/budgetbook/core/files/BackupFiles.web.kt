package de.poljansek.budgetbook.core.files

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openFilePicker
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

@Suppress("UNUSED_PARAMETER")
@OptIn(ExperimentalEncodingApi::class, ExperimentalWasmJsInterop::class)
private fun triggerDownload(fileName: String, mime: String, base64: String) {
    js(
        """
        {
          var binary = atob(base64);
          var len = binary.length;
          var array = new Uint8Array(len);
          for (var i = 0; i < len; i++) array[i] = binary.charCodeAt(i);
          var blob = new Blob([array], { type: mime });
          var url = URL.createObjectURL(blob);
          var a = document.createElement('a');
          a.href = url;
          a.download = fileName;
          document.body.appendChild(a);
          a.click();
          document.body.removeChild(a);
          URL.revokeObjectURL(url);
        }
        """
    )
}

@OptIn(ExperimentalEncodingApi::class, ExperimentalWasmJsInterop::class)
actual suspend fun saveBackupFile(bytes: ByteArray, suggestedName: String, extension: String) {
    val fileName = "$suggestedName.$extension"
    val mime = if (extension == "json") "application/json" else "text/csv"
    triggerDownload(fileName, mime, Base64.encode(bytes))
}

actual suspend fun pickBackupFile(extension: String): PickedFile? {
    val file = FileKit.openFilePicker(type = FileKitType.File(extensions = listOf(extension)))
        ?: return null
    return PickedFile(name = file.name, bytes = file.readBytes())
}
