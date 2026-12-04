package io.github.yone983.smarttubeflow.theater

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import java.io.File

/** Stores the user's skydome image (an equirectangular 2:1 picture) inside the app. */
object Skydome {
  private const val FILE_NAME = "skydome.img"
  /** GPU texture limit on Quest 3 is 8192, keep some margin for memory */
  private const val MAX_WIDTH = 8192

  fun file(context: Context) = File(context.filesDir, FILE_NAME)

  fun hasCustom(context: Context) = file(context).exists()

  /** Copies the picked image into private storage, so it stays even if the original is moved. */
  fun import(context: Context, uri: Uri): Boolean {
    val target = file(context)
    val temp = File(context.filesDir, "$FILE_NAME.tmp")
    context.contentResolver.openInputStream(uri)?.use { input ->
      temp.outputStream().use { output -> input.copyTo(output) }
    } ?: return false

    // Make sure it is a decodable image
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(temp.path, options)
    if (options.outWidth <= 0 || options.outHeight <= 0) {
      temp.delete()
      return false
    }
    return temp.renameTo(target)
  }

  fun reset(context: Context) {
    file(context).delete()
  }

  /** The skydome bitmap: the user's image, or a calm default gradient. */
  fun load(context: Context): Bitmap {
    val file = file(context)
    if (file.exists()) {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeFile(file.path, bounds)
      var sample = 1
      while (bounds.outWidth / sample > MAX_WIDTH) sample *= 2
      val bitmap =
          BitmapFactory.decodeFile(
              file.path,
              BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
              },
          )
      if (bitmap != null) return bitmap
    }
    return defaultBitmap()
  }

  private fun defaultBitmap(): Bitmap {
    val width = 2048
    val height = 1024
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val paint = Paint()
    paint.shader =
        LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            intArrayOf(0xFF05060F.toInt(), 0xFF1B1440.toInt(), 0xFF3A1F5C.toInt(), 0xFF0B0B12.toInt()),
            floatArrayOf(0f, 0.45f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
    Canvas(bitmap).drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    return bitmap
  }
}
