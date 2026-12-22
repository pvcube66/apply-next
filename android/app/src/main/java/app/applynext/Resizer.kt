package app.applynext

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.io.File

/** Makes a photo or signature that fits a form's pixel size and KB limits. */
object Resizer {
    class Result(val bytes: ByteArray, val preview: Bitmap) {
        val kb get() = bytes.size / 1024.0
    }

    private fun load(context: Context, uri: Uri): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > 2000) decoder.setTargetSampleSize(longest / 2000 + 1)
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        val options = BitmapFactory.Options().apply { inSampleSize = maxOf(1, maxOf(bounds.outWidth, bounds.outHeight) / 2000) }
        return context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, options)!! }
    }

    /** [crop] fills the frame and trims the edges; otherwise the whole picture sits on white. */
    fun resize(context: Context, uri: Uri, width: Int, height: Int, minKb: Int, maxKb: Int, crop: Boolean): Result {
        val source = load(context, uri)
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val sx = width.toFloat() / source.width
        val sy = height.toFloat() / source.height
        val scale = if (crop) maxOf(sx, sy) else minOf(sx, sy)
        val w = source.width * scale
        val h = source.height * scale
        val target = RectF((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
        canvas.drawBitmap(source, null, target, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))

        fun jpeg(quality: Int) = ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
        var low = 1
        var high = 100
        var best = jpeg(1)
        while (low <= high) {
            val mid = (low + high) / 2
            val bytes = jpeg(mid)
            if (bytes.size <= maxKb * 1024) { best = bytes; low = mid + 1 } else high = mid - 1
        }
        return Result(pad(best, minKb * 1024, maxKb * 1024), out)
    }

    /** Small pictures can fall under the minimum, so add harmless JPEG comment blocks. */
    private fun pad(jpeg: ByteArray, min: Int, max: Int): ByteArray {
        if (jpeg.size >= min) return jpeg
        var missing = minOf(min + 512, max) - jpeg.size
        val out = ByteArrayOutputStream()
        out.write(jpeg, 0, 2) // start-of-image marker
        while (missing > 4) {
            val length = minOf(missing - 2, 65535)
            out.write(0xFF); out.write(0xFE); out.write(length shr 8); out.write(length and 0xFF)
            out.write(ByteArray(length - 2) { ' '.code.toByte() })
            missing -= length + 2
        }
        out.write(jpeg, 2, jpeg.size - 2)
        return out.toByteArray()
    }

    /** Returns where the file was saved. */
    fun save(context: Context, bytes: ByteArray, name: String): String {
        val file = "$name-${System.currentTimeMillis()}.jpg"
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, file)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ApplyNext")
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
            context.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
            return "Gallery → ApplyNext"
        }
        val target = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), file)
        target.writeBytes(bytes)
        return target.path
    }
}
