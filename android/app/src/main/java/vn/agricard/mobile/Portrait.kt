package vn.agricard.mobile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream

object Portrait {
    fun decode(data: String): Bitmap? = runCatching {
        val bytes = Base64.decode(data.substringAfter(','), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()

    fun fromUri(context: Context, uri: Uri): String {
        context.contentResolver.openInputStream(uri)?.use {
            require(it.readBytesLimited(10 * 1024 * 1024 + 1) <= 10 * 1024 * 1024) { "Ảnh gốc tối đa 10 MB." }
        } ?: error("Không đọc được ảnh đã chọn.")
        val bitmap = if (android.os.Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val factor = minOf(1.0, 800.0 / maxOf(info.size.width, info.size.height))
                decoder.setTargetSize(maxOf(1, (info.size.width * factor).toInt()), maxOf(1, (info.size.height * factor).toInt()))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, options) }
            require(options.outWidth > 0 && options.outHeight > 0) { "Tệp không phải ảnh hợp lệ." }
            options.inJustDecodeBounds = false
            while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 1200) options.inSampleSize *= 2
            context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, options) }
                ?: error("Không giải mã được ảnh.")
        }
        val cropped = Bitmap.createBitmap(160, 200, Bitmap.Config.ARGB_8888)
        val ratio = 160.0 / 200
        val width = minOf(bitmap.width, (bitmap.height * ratio).toInt())
        val height = minOf(bitmap.height, (bitmap.width / ratio).toInt())
        val x = (bitmap.width - width) / 2; val y = (bitmap.height - height) / 2
        Canvas(cropped).drawBitmap(bitmap, Rect(x, y, x + width, y + height), Rect(0, 0, 160, 200), null)
        bitmap.recycle()
        try {
            for (quality in 85 downTo 15 step 10) {
                val out = ByteArrayOutputStream()
                cropped.compress(Bitmap.CompressFormat.JPEG, quality, out)
                val bytes = out.toByteArray()
                if (bytes.size <= 12288) return "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
            }
            error("Ảnh quá nhiều chi tiết, vui lòng chọn ảnh khác.")
        } finally { cropped.recycle() }
    }

    private fun java.io.InputStream.readBytesLimited(limit: Int): Int {
        val buffer = ByteArray(8192); var total = 0
        while (total < limit) { val n = read(buffer, 0, minOf(buffer.size, limit - total)); if (n < 0) break; total += n }
        return total
    }
}
