package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.domain.imaging.GallerySaver
import com.example.domain.imaging.ThermalImageProcessor
import com.example.ui.viewmodel.CameraUiState
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GallerySaverRobolectricTest {

  @Test
  fun `camera autoSaveOriginal defaults to OFF`() {
    val defaultState = CameraUiState()
    assertFalse(defaultState.autoSaveOriginal)
  }

  @Test
  fun `defaultOriginalFileName produces JPEG filename with ORIG marker`() {
    val name = GallerySaver.defaultOriginalFileName(1700000000000L)
    assertTrue(name.startsWith("SnapThermal_ORIG_"))
    assertTrue(name.endsWith(".jpg"))
  }

  @Test
  fun `createFramedReceiptBitmap adds 24px thermal paper border on all sides`() {
    val src = Bitmap.createBitmap(384, 512, Bitmap.Config.ARGB_8888).apply {
      eraseColor(Color.BLACK)
    }
    val framed = GallerySaver.createFramedReceiptBitmap(src)
    assertEquals(384 + 48, framed.width)
    assertEquals(512 + 48, framed.height)
    assertEquals(Bitmap.Config.ARGB_8888, framed.config)
    framed.recycle()
    src.recycle()
  }

  @Test
  fun `saveToMediaStoreGallery succeeds without storage permissions on API 36`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val src = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
      eraseColor(Color.WHITE)
    }
    val result = GallerySaver.saveToMediaStoreGallery(
      context = context,
      bitmap = src,
      fileName = "SnapThermal_test.png",
    )
    assertTrue(result.isSuccess)
    src.recycle()
  }

  @Test
  fun `saveOriginalBitmapToGallery saves color JPEG without recycling caller bitmap`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val src = Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888).apply {
      eraseColor(Color.rgb(255, 90, 31))
    }
    val result = GallerySaver.saveOriginalBitmapToGallery(
      context = context,
      bitmap = src,
      rotationDegrees = 90,
      isFrontCamera = true,
      fileName = "SnapThermal_ORIG_test.jpg",
    )
    assertTrue(result.isSuccess)
    assertFalse(src.isRecycled)
    src.recycle()
  }

  @Test
  fun `saveOriginalJpegToGallery saves raw upright JPEG bytes on API 36`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val src = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply {
      eraseColor(Color.BLUE)
    }
    val baos = ByteArrayOutputStream()
    src.compress(Bitmap.CompressFormat.JPEG, 90, baos)
    src.recycle()

    val result = GallerySaver.saveOriginalJpegToGallery(
      context = context,
      jpegBytes = baos.toByteArray(),
      rotationDegrees = 0,
      isFrontCamera = false,
      fileName = "SnapThermal_ORIG_raw_test.jpg",
    )
    assertTrue(result.isSuccess)
  }

  @Test
  fun `decodeWorkingBitmapFromUri preserves aspect ratio and scales to target width`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val tempFile = File.createTempFile("snapthermal_gallery_pick", ".png", context.cacheDir)
    val src = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888).apply {
      eraseColor(Color.TRANSPARENT)
    }
    FileOutputStream(tempFile).use { out ->
      src.compress(Bitmap.CompressFormat.PNG, 100, out)
    }
    src.recycle()

    try {
      val decoded = ThermalImageProcessor.decodeWorkingBitmapFromUri(
        context = context,
        uri = Uri.fromFile(tempFile),
        maxWidth = 576,
      )
      assertEquals(576, decoded.width)
      assertEquals(288, decoded.height)
      assertEquals(Bitmap.Config.ARGB_8888, decoded.config)
      decoded.recycle()
    } finally {
      tempFile.delete()
    }
  }

  @Test
  fun `saveToDocumentUri writes non-empty PNG file`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val tempFile = File.createTempFile("snapthermal_doc_test", ".png", context.cacheDir)
    val src = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
      eraseColor(Color.BLACK)
    }
    try {
      val result = GallerySaver.saveToDocumentUri(
        context = context,
        uri = Uri.fromFile(tempFile),
        bitmap = src,
      )
      assertTrue(result.isSuccess)
      assertTrue(tempFile.length() > 0)
    } finally {
      src.recycle()
      tempFile.delete()
    }
  }
}
