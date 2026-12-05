package com.example.domain.imaging

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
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
  private const val ORIGINAL_MAX_EDGE_PX = 3072
  private const val ORIGINAL_JPEG_QUALITY = 94

  fun defaultFileName(timestampMillis: Long = System.currentTimeMillis()): String {
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timestampMillis))
    return "SnapThermal_$stamp.png"
  }

  fun defaultOriginalFileName(timestampMillis: Long = System.currentTimeMillis()): String {
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timestampMillis))
    return "SnapThermal_ORIG_$stamp.jpg"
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
   * Saves the original full-color camera JPEG into MediaStore Pictures/SnapThermal on Android 10+
   * (API 29+) without requesting storage permissions. Ensures upright orientation and mirrors
   * front-camera captures when required while keeping RAM usage bounded.
   */
  fun saveOriginalJpegToGallery(
    context: Context,
    jpegBytes: ByteArray,
    rotationDegrees: Int,
    isFrontCamera: Boolean,
    fileName: String = defaultOriginalFileName(),
  ): Result<Uri> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      return Result.failure(
        UnsupportedOperationException("Simpan otomatis memerlukan Android 10 ke atas"),
      )
    }
    if (jpegBytes.isEmpty()) {
      return Result.failure(IllegalArgumentException("Data foto asli kosong"))
    }

    // Fast path: already upright back-camera JPEG -> write untouched raw bytes directly
    if (rotationDegrees % 360 == 0 && !isFrontCamera) {
      return insertJpegToMediaStore(context, fileName) { out ->
        out.write(jpegBytes)
      }
    }

    // Decode bounded full-color bitmap, apply rotation/mirror, encode high-quality JPEG
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, bounds)
    val sampleSize = calculateMaxEdgeSampleSize(
      rawWidth = bounds.outWidth,
      rawHeight = bounds.outHeight,
      maxEdge = ORIGINAL_MAX_EDGE_PX,
    )
    val decodeOpts = BitmapFactory.Options().apply {
      inSampleSize = sampleSize
      inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val decoded = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, decodeOpts)
      ?: return Result.failure(IOException("Gagal membaca data foto asli"))

    val normalized = try {
      transformColorBitmap(decoded, rotationDegrees, isFrontCamera)
    } finally {
      // Recycled inside transformColorBitmap if transformed != decoded
    }

    return try {
      saveOriginalBitmapToGallery(
        context = context,
        bitmap = normalized,
        rotationDegrees = 0,
        isFrontCamera = false,
        fileName = fileName,
      )
    } finally {
      if (!normalized.isRecycled) {
        normalized.recycle()
      }
      if (decoded !== normalized && !decoded.isRecycled) {
        decoded.recycle()
      }
    }
  }

  /**
   * Saves an original full-color [Bitmap] as high-quality JPEG into MediaStore
   * Pictures/SnapThermal on Android 10+ (API 29+) without storage permissions.
   * Does NOT recycle the caller's [bitmap].
   */
  fun saveOriginalBitmapToGallery(
    context: Context,
    bitmap: Bitmap,
    rotationDegrees: Int = 0,
    isFrontCamera: Boolean = false,
    fileName: String = defaultOriginalFileName(),
  ): Result<Uri> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      return Result.failure(
        UnsupportedOperationException("Simpan otomatis memerlukan Android 10 ke atas"),
      )
    }
    if (bitmap.isRecycled) {
      return Result.failure(IllegalStateException("Foto sudah dihapus dari memori"))
    }

    val needsTransform = (rotationDegrees % 360 != 0) || isFrontCamera
    val outputBitmap = if (needsTransform) {
      val matrix = Matrix().apply {
        if (rotationDegrees % 360 != 0) postRotate(rotationDegrees.toFloat())
        if (isFrontCamera) postScale(-1f, 1f)
      }
      Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    } else {
      bitmap
    }

    return try {
      insertJpegToMediaStore(context, fileName) { out ->
        if (!outputBitmap.compress(Bitmap.CompressFormat.JPEG, ORIGINAL_JPEG_QUALITY, out)) {
          throw IOException("Gagal menyimpan foto asli JPEG")
        }
      }
    } finally {
      if (outputBitmap !== bitmap && !outputBitmap.isRecycled) {
        outputBitmap.recycle()
      }
    }
  }

  private fun insertJpegToMediaStore(
    context: Context,
    fileName: String,
    writer: (java.io.OutputStream) -> Unit,
  ): Result<Uri> {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
      put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
      put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
      put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/SnapThermal")
      put(MediaStore.Images.Media.IS_PENDING, 1)
    }

    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
      ?: return Result.failure(IOException("Gagal membuat entri galeri MediaStore"))

    return try {
      val stream = resolver.openOutputStream(uri)
        ?: throw IOException("Gagal membuka output stream galeri")
      stream.use { out ->
        writer(out)
      }
      val doneValues = ContentValues().apply {
        put(MediaStore.Images.Media.IS_PENDING, 0)
      }
      resolver.update(uri, doneValues, null, null)
      Result.success(uri)
    } catch (e: Exception) {
      resolver.delete(uri, null, null)
      Result.failure(e)
    }
  }

  private fun transformColorBitmap(
    source: Bitmap,
    rotationDegrees: Int,
    isFrontCamera: Boolean,
  ): Bitmap {
    val normalizedRotation = rotationDegrees % 360
    if (normalizedRotation == 0 && !isFrontCamera) return source
    val matrix = Matrix().apply {
      if (normalizedRotation != 0) postRotate(normalizedRotation.toFloat())
      if (isFrontCamera) postScale(-1f, 1f)
    }
    val transformed = Bitmap.createBitmap(
      source,
      0,
      0,
      source.width,
      source.height,
      matrix,
      true,
    )
    if (transformed !== source && !source.isRecycled) {
      source.recycle()
    }
    return transformed
  }

  private fun calculateMaxEdgeSampleSize(
    rawWidth: Int,
    rawHeight: Int,
    maxEdge: Int,
  ): Int {
    var sample = 1
    var w = rawWidth
    var h = rawHeight
    while (w / 2 >= maxEdge || h / 2 >= maxEdge) {
      sample *= 2
      w /= 2
      h /= 2
    }
    return sample
  }

  /**
   * Saves thermal preview [bitmap] into MediaStore Pictures/SnapThermal on Android 10+ (API 29+)
   * without requesting any storage permissions.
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
