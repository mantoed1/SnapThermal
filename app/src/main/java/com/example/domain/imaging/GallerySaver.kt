package com.example.domain.imaging

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object GallerySaver {

  private const val PAPER_PADDING_PX = 24
  private const val PAPER_BG_COLOR = 0xFFFAF8F2.toInt()

  fun defaultFileName(timestampMillis: Long = System.currentTimeMillis()): String {
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timestampMillis))
    return "SnapThermal_$stamp.png"
  }

  /**
   * Creates a clean framed PNG bitmap around the 1-bit thermal preview so edges remain
   * legible in dark-mode gallery viewers. Caller is responsible for recycling the returned bitmap.
   */
  fun createFramedReceiptBitmap(source: Bitmap): Bitmap {
    val outW = source.width + PAPER_PADDING_PX * 2
    val outH = source.height + PAPER_PADDING_PX * 2
    val framed = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(framed)
    canvas.drawColor(PAPER_BG_COLOR)
    canvas.drawBitmap(source, PAPER_PADDING_PX.toFloat(), PAPER_PADDING_PX.toFloat(), null)
    return framed
  }

  /**
   * Saves [bitmap] into MediaStore Pictures/SnapThermal on Android 10+ (API 29+) without
   * requesting any storage permissions.
   */
  fun saveToMediaStoreGallery(
    context: Context,
    bitmap: Bitmap,
    fileName: String = defaultFileName(),
  ): Result<Uri> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      return Result.failure(UnsupportedOperationException("Use SAF document creator on API < 29"))
    }
    if (bitmap.isRecycled) {
      return Result.failure(IllegalStateException("Foto sudah dihapus dari memori"))
    }

    val resolver = context.contentResolver
    val values = ContentValues().apply {
      put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
      put(MediaStore.Images.Media.MIME_TYPE, "image/png")
      put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/SnapThermal")
      put(MediaStore.Images.Media.IS_PENDING, 1)
    }

    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
      ?: return Result.failure(IOException("Gagal membuat entri galeri MediaStore"))

    val framed = createFramedReceiptBitmap(bitmap)
    return try {
      val stream = resolver.openOutputStream(uri)
        ?: throw IOException("Gagal membuka output stream galeri")
      stream.use { out ->
        if (!framed.compress(Bitmap.CompressFormat.PNG, 100, out)) {
          throw IOException("Gagal menyimpan gambar PNG")
        }
      }
      val doneValues = ContentValues().apply {
        put(MediaStore.Images.Media.IS_PENDING, 0)
      }
      resolver.update(uri, doneValues, null, null)
      Result.success(uri)
    } catch (e: Exception) {
      resolver.delete(uri, null, null)
      Result.failure(e)
    } finally {
      if (!framed.isRecycled) {
        framed.recycle()
      }
    }
  }

  /**
   * Writes [bitmap] to a user-selected SAF [Uri] (used on Android 7–9 without storage permissions).
   */
  fun saveToDocumentUri(
    context: Context,
    uri: Uri,
    bitmap: Bitmap,
  ): Result<Uri> {
    if (bitmap.isRecycled) {
      return Result.failure(IllegalStateException("Foto sudah dihapus dari memori"))
    }
    val framed = createFramedReceiptBitmap(bitmap)
    return try {
      val stream = context.contentResolver.openOutputStream(uri)
        ?: throw IOException("Gagal membuka lokasi penyimpanan")
      stream.use { out ->
        if (!framed.compress(Bitmap.CompressFormat.PNG, 100, out)) {
          throw IOException("Gagal menyimpan gambar PNG")
        }
      }
      Result.success(uri)
    } catch (e: Exception) {
      Result.failure(e)
    } finally {
      if (!framed.isRecycled) {
        framed.recycle()
      }
    }
  }
}
