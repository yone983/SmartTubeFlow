package io.github.yone983.smarttubeflow.theater

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** 2D entry: choose the skydome image and open the immersive theater. */
class LauncherActivity : Activity() {
  private lateinit var status: TextView

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    val padding = (24 * resources.displayMetrics.density).toInt()
    val layout =
        LinearLayout(this).apply {
          orientation = LinearLayout.VERTICAL
          gravity = Gravity.CENTER
          setPadding(padding, padding, padding, padding)
        }

    layout.addView(
        TextView(this).apply {
          text = getString(R.string.app_name)
          textSize = 26f
          gravity = Gravity.CENTER
        })
    status = TextView(this).apply {
      gravity = Gravity.CENTER
      setPadding(0, padding / 2, 0, padding / 2)
    }
    layout.addView(status)

    layout.addView(button(if (isJapanese()) "シアターを開く" else "Open theater") { openTheater() })
    layout.addView(button(if (isJapanese()) "背景画像（360°）を選ぶ" else "Choose skydome image (360°)") { pickImage() })
    layout.addView(button(if (isJapanese()) "背景を既定に戻す" else "Reset skydome") {
      Skydome.reset(this)
      updateStatus()
    })

    setContentView(layout)
    updateStatus()
  }

  private fun isJapanese() = resources.configuration.locales[0].language == "ja"

  private fun button(label: String, onClick: () -> Unit) =
      Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { onClick() }
      }

  private fun updateStatus() {
    status.text =
        if (Skydome.hasCustom(this)) {
          if (isJapanese()) "背景: 選んだ画像" else "Skydome: your image"
        } else {
          if (isJapanese()) "背景: 既定" else "Skydome: default"
        }
  }

  private fun pickImage() {
    val intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
          addCategory(Intent.CATEGORY_OPENABLE)
          type = "image/*"
        }
    startActivityForResult(intent, REQUEST_IMAGE)
  }

  @Deprecated("Simple enough for this screen")
  override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
    super.onActivityResult(requestCode, resultCode, data)
    if (requestCode != REQUEST_IMAGE || resultCode != RESULT_OK) return
    val uri = data?.data ?: return
    val ok = runCatching { Skydome.import(this, uri) }.getOrDefault(false)
    Toast.makeText(
            this,
            if (ok) (if (isJapanese()) "背景画像を設定しました" else "Skydome image set")
            else (if (isJapanese()) "画像を読み込めませんでした" else "Could not read the image"),
            Toast.LENGTH_SHORT)
        .show()
    updateStatus()
  }

  private fun openTheater() {
    startActivity(
        Intent(this, TheaterActivity::class.java).apply {
          action = Intent.ACTION_MAIN
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
  }

  companion object {
    private const val REQUEST_IMAGE = 1
  }
}
