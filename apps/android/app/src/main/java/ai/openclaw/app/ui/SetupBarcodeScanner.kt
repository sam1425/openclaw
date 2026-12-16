package ai.openclaw.app.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.media.Image
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.io.IOException

internal data class SetupBarcode(
  val rawValue: String?,
)

internal class SetupBarcodeInputImage private constructor(
  private val source: LuminanceSource,
) {
  internal fun toBinaryBitmap(): BinaryBitmap = BinaryBitmap(HybridBinarizer(source))

  companion object {
    fun fromFilePath(
      context: Context,
      uri: Uri,
    ): SetupBarcodeInputImage {
      val bitmap =
        context.contentResolver.openInputStream(uri)?.use { stream ->
          BitmapFactory.decodeStream(stream)
        } ?: throw IOException("Unable to decode image from $uri")
      return try {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        SetupBarcodeInputImage(RGBLuminanceSource(width, height, pixels))
      } finally {
        bitmap.recycle()
      }
    }

    @Suppress("UNUSED_PARAMETER")
    fun fromMediaImage(
      mediaImage: Image,
      rotationDegrees: Int,
    ): SetupBarcodeInputImage {
      val plane = mediaImage.planes[0]
      val buffer = plane.buffer
      val rowStride = plane.rowStride
      val width = mediaImage.width
      val height = mediaImage.height
      val yBytes = ByteArray(width * height)
      if (rowStride == width) {
        buffer.get(yBytes, 0, yBytes.size)
      } else {
        val row = ByteArray(rowStride)
        for (y in 0 until height) {
          buffer.position(y * rowStride)
          val remaining = minOf(rowStride, buffer.remaining())
          buffer.get(row, 0, remaining)
          System.arraycopy(row, 0, yBytes, y * width, width)
        }
      }
      // QR codes are orientation-invariant; PlanarYUVLuminanceSource does not support rotateCounterClockwise().
      val rawSource =
        PlanarYUVLuminanceSource(
          yBytes,
          width,
          height,
          0,
          0,
          width,
          height,
          false,
        )
      return SetupBarcodeInputImage(rawSource)
    }
  }
}

internal class SetupBarcodeTask<T>(
  private val result: Result<T>,
) {
  fun addOnSuccessListener(listener: (T) -> Unit): SetupBarcodeTask<T> {
    result.onSuccess(listener)
    return this
  }

  fun addOnFailureListener(listener: (Throwable) -> Unit): SetupBarcodeTask<T> {
    result.onFailure(listener)
    return this
  }

  fun addOnCompleteListener(listener: () -> Unit): SetupBarcodeTask<T> {
    listener()
    return this
  }
}

internal class SetupBarcodeScanner {
  private val reader = QRCodeReader()
  private val hints =
    mapOf(
      DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
      DecodeHintType.TRY_HARDER to true,
    )

  fun process(image: SetupBarcodeInputImage): SetupBarcodeTask<List<SetupBarcode>> {
    val result =
      runCatching {
        try {
          val decoded = reader.decode(image.toBinaryBitmap(), hints)
          listOf(SetupBarcode(decoded.text))
        } catch (_: NotFoundException) {
          emptyList()
        } finally {
          reader.reset()
        }
      }
    return SetupBarcodeTask(result)
  }

  fun close() = Unit
}

internal fun createSetupBarcodeScanner(): SetupBarcodeScanner = SetupBarcodeScanner()
