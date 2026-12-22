package app.applynext

import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import app.applynext.core.topicPages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Reads the official notice. Scanned pages have no text, and phones older than Android 15 cannot read it. */
object Notice {
    suspend fun guide(file: File): String = withContext(Dispatchers.IO) {
        val texts = if (Build.VERSION.SDK_INT >= 35) runCatching {
            PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
                (0 until minOf(pdf.pageCount, 80)).map { n ->
                    pdf.openPage(n).use { page -> page.textContents.joinToString("\n") { it.text } }
                }
            }
        }.getOrDefault(emptyList()) else emptyList()
        topicPages(texts).toString()
    }
}
