package vn.agricard.mobile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Portrait decoding, 160x200 center-cropping, and JPEG compression (<= 12 KB) for Java Card storage. */
object Portrait {

    private const val MAX_SOURCE_BYTES = 10 * 1024 * 1024
    private const val TARGET_WIDTH = 160
    private const val TARGET_HEIGHT = 200
    private const val MAX_CARD_JPEG_BYTES = 12_288

    fun decode(data: String): Bitmap? = runCatching {
        val bytes = Base64.decode(data.substringAfter(','), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()

    fun fromUri(context: Context, uri: Uri): String {
        validateSourceSize(context, uri)
        val sourceBitmap = decodeScaledBitmap(context, uri)
        val cropped = cropToCardAspect(sourceBitmap)
        sourceBitmap.recycle()
        return try {
            compressUnderLimit(cropped)
        } finally {
            cropped.recycle()
        }
    }

    private fun validateSourceSize(context: Context, uri: Uri) {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            require(stream.readBytesLimited(MAX_SOURCE_BYTES + 1) <= MAX_SOURCE_BYTES) {
                "Ảnh gốc tối đa 10 MB."
            }
        } ?: error("Không đọc được ảnh đã chọn.")
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(
                ImageDecoder.createSource(context.contentResolver, uri)
            ) { decoder, info, _ ->
                val factor = minOf(1.0, 800.0 / maxOf(info.size.width, info.size.height))
                decoder.setTargetSize(
                    maxOf(1, (info.size.width * factor).toInt()),
                    maxOf(1, (info.size.height * factor).toInt())
                )
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }

        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, options) }
        require(options.outWidth > 0 && options.outHeight > 0) { "Tệp không phải ảnh hợp lệ." }
        options.inJustDecodeBounds = false
        while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 1200) {
            options.inSampleSize *= 2
        }
        return context.contentResolver.openInputStream(uri).use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: error("Không giải mã được ảnh.")
    }

    private fun cropToCardAspect(source: Bitmap): Bitmap {
        val cropped = Bitmap.createBitmap(TARGET_WIDTH, TARGET_HEIGHT, Bitmap.Config.ARGB_8888)
        val ratio = TARGET_WIDTH.toDouble() / TARGET_HEIGHT
        val cropWidth = minOf(source.width, (source.height * ratio).toInt())
        val cropHeight = minOf(source.height, (source.width / ratio).toInt())
        val left = (source.width - cropWidth) / 2
        val top = (source.height - cropHeight) / 2
        Canvas(cropped).drawBitmap(
            source,
            Rect(left, top, left + cropWidth, top + cropHeight),
            Rect(0, 0, TARGET_WIDTH, TARGET_HEIGHT),
            null
        )
        return cropped
    }

    private fun compressUnderLimit(cropped: Bitmap): String {
        for (quality in 85 downTo 15 step 10) {
            val out = ByteArrayOutputStream()
            cropped.compress(Bitmap.CompressFormat.JPEG, quality, out)
            val bytes = out.toByteArray()
            if (bytes.size <= MAX_CARD_JPEG_BYTES) {
                return "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
            }
        }
        error("Ảnh quá nhiều chi tiết, vui lòng chọn ảnh khác.")
    }

    private fun InputStream.readBytesLimited(limit: Int): Int {
        val buffer = ByteArray(8192)
        var total = 0
        while (total < limit) {
            val n = read(buffer, 0, minOf(buffer.size, limit - total))
            if (n < 0) break
            total += n
        }
        return total
    }
}
