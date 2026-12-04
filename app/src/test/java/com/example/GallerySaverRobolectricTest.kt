package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.domain.imaging.GallerySaver
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GallerySaverRobolectricTest {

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
