package io.github.yone983.smarttubeflow.theater

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import androidx.core.net.toUri
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.SpatialFeature
import com.meta.spatial.core.Vector3
import com.meta.spatial.runtime.LayerConfig
import com.meta.spatial.runtime.ReferenceSpace
import com.meta.spatial.runtime.SceneTexture
import com.meta.spatial.toolkit.AppSystemActivity
import com.meta.spatial.toolkit.DpDisplayOptions
import com.meta.spatial.toolkit.Grabbable
import com.meta.spatial.toolkit.IntentPanelRegistration
import com.meta.spatial.toolkit.Material
import com.meta.spatial.toolkit.Mesh
import com.meta.spatial.toolkit.MeshCollision
import com.meta.spatial.toolkit.PanelRegistration
import com.meta.spatial.toolkit.QuadShapeOptions
import com.meta.spatial.toolkit.Scale
import com.meta.spatial.toolkit.SceneObjectSystem
import com.meta.spatial.toolkit.Transform
import com.meta.spatial.toolkit.UIPanelSettings
import com.meta.spatial.toolkit.Visible
import com.meta.spatial.toolkit.createPanelEntity
import com.meta.spatial.vr.VRFeature
import io.github.yone983.smarttubeflow.theater.TheaterLayoutSystem.Companion.BAR_HEIGHT_M
import io.github.yone983.smarttubeflow.theater.TheaterLayoutSystem.Companion.BAR_WIDTH_M
import io.github.yone983.smarttubeflow.theater.TheaterLayoutSystem.Companion.INPUT_HEIGHT_M
import io.github.yone983.smarttubeflow.theater.TheaterLayoutSystem.Companion.INPUT_WIDTH_M
import io.github.yone983.smarttubeflow.theater.TheaterLayoutSystem.Companion.PANEL_HEIGHT_M
import io.github.yone983.smarttubeflow.theater.TheaterLayoutSystem.Companion.PANEL_WIDTH_M

/** Immersive theater: the user's skydome all around, SmartTube Flow on a big panel in front. */
class TheaterActivity : AppSystemActivity() {
  private var skydome: Entity? = null
  private lateinit var layout: TheaterLayoutSystem
  private var inputEdit: EditText? = null
  private var focusReceiver: BroadcastReceiver? = null

  override fun registerFeatures(): List<SpatialFeature> = listOf(VRFeature(this))

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    layout = TheaterLayoutSystem(this) { scene.getViewerPose() }
    systemManager.registerSystem(layout)

    // SmartTube Flow tells us when one of its text fields gets or loses the focus
    focusReceiver =
        object : BroadcastReceiver() {
          override fun onReceive(context: Context, intent: Intent) {
            showInput(intent.getBooleanExtra("visible", false), intent.getStringExtra("text"))
          }
        }
    registerReceiver(focusReceiver, IntentFilter(ACTION_FOCUS), Context.RECEIVER_EXPORTED)
  }

  override fun onPause() {
    if (::layout.isInitialized) {
      layout.save()
    }
    super.onPause()
  }

  override fun onDestroy() {
    focusReceiver?.let { unregisterReceiver(it) }
    super.onDestroy()
  }

  override fun registerPanels(): List<PanelRegistration> =
      listOf(
          IntentPanelRegistration(
              registrationId = R.id.smarttube_panel,
              intentCreator = {
                Intent(Intent.ACTION_MAIN).apply {
                  setClassName(SMARTTUBE_PACKAGE, SMARTTUBE_ACTIVITY)
                  putExtra("flow_theater", true) // BACK button, text input bridge
                }
              },
              settingsCreator = {
                UIPanelSettings(
                    shape = QuadShapeOptions(width = PANEL_WIDTH_M, height = PANEL_HEIGHT_M),
                    display = DpDisplayOptions(width = 1280f, height = 720f),
                )
              },
          ),
          PanelRegistration(R.layout.control_bar) {
            config {
              width = BAR_WIDTH_M
              height = BAR_HEIGHT_M
              layoutWidthInDp = 1280f
              layoutHeightInDp = 88f
              layerConfig = LayerConfig()
              includeGlass = false
            }
            panel { setupControlBar(requireNotNull(rootView)) }
          },
          PanelRegistration(R.layout.input_panel) {
            config {
              width = INPUT_WIDTH_M
              height = INPUT_HEIGHT_M
              layoutWidthInDp = 900f
              layoutHeightInDp = 120f
              layerConfig = LayerConfig()
              includeGlass = false
            }
            panel {
              val root = requireNotNull(rootView)
              val edit = root.findViewById<EditText>(R.id.input_text)
              inputEdit = edit
              root.findViewById<Button>(R.id.input_set).setOnClickListener { sendText(edit, false) }
              root.findViewById<Button>(R.id.input_submit).setOnClickListener { sendText(edit, true) }
              edit.setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE ||
                    actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_SEND) {
                  sendText(edit, true)
                  true
                } else {
                  false
                }
              }
            }
          },
      )

  @SuppressLint("ClickableViewAccessibility")
  private fun setupControlBar(root: View) {
    val mode = root.findViewById<Button>(R.id.ctl_mode)
    mode.setOnClickListener {
      layout.sphereMode = !layout.sphereMode
      mode.setText(if (layout.sphereMode) R.string.ctl_mode_sphere else R.string.ctl_mode_plane)
    }

    // Hold to keep moving
    val holds =
        mapOf(
            R.id.ctl_left to Move.LEFT,
            R.id.ctl_right to Move.RIGHT,
            R.id.ctl_up to Move.UP,
            R.id.ctl_down to Move.DOWN,
            R.id.ctl_near to Move.NEAR,
            R.id.ctl_far to Move.FAR,
            R.id.ctl_bigger to Move.BIGGER,
            R.id.ctl_smaller to Move.SMALLER,
        )
    for ((id, move) in holds) {
      root.findViewById<View>(id).setOnTouchListener { v, event ->
        when (event.actionMasked) {
          MotionEvent.ACTION_DOWN -> {
            layout.held = move
            v.isPressed = true
          }
          MotionEvent.ACTION_UP,
          MotionEvent.ACTION_CANCEL -> {
            if (layout.held == move) layout.held = null
            v.isPressed = false
          }
        }
        true
      }
    }

    root.findViewById<View>(R.id.ctl_keyboard).setOnClickListener { showInput(!layout.inputVisible, null) }
    root.findViewById<View>(R.id.ctl_reset).setOnClickListener { layout.resetPanel() }
    root.findViewById<View>(R.id.ctl_sky_reset).setOnClickListener { layout.resetSky() }
  }

  /** Shows the input box only while SmartTube Flow is waiting for text. */
  private fun showInput(visible: Boolean, text: String?) {
    runOnUiThread {
      layout.inputVisible = visible
      val edit = inputEdit ?: return@runOnUiThread
      if (visible) {
        if (text != null) {
          edit.setText(text)
          edit.setSelection(edit.text.length)
        }
        edit.requestFocus()
        edit.post {
          getSystemService(InputMethodManager::class.java)?.showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT)
        }
      } else {
        edit.clearFocus()
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(edit.windowToken, 0)
      }
    }
  }

  /** Sends the text to SmartTube Flow's focused text field (it can't get the system keyboard itself). */
  private fun sendText(edit: EditText, submit: Boolean) {
    val text = edit.text?.toString() ?: return
    sendBroadcast(
        Intent(ACTION_TEXT).apply {
          setPackage(SMARTTUBE_PACKAGE)
          putExtra("text", text)
          putExtra("submit", submit)
        })
    if (submit) {
      edit.setText("")
      showInput(false, null)
    }
  }

  override fun onSceneReady() {
    super.onSceneReady()

    scene.setReferenceSpace(ReferenceSpace.LOCAL_FLOOR)
    scene.setLightingEnvironment(
        ambientColor = Vector3(0.6f),
        sunColor = Vector3(0f),
        sunDirection = -Vector3(1.0f, 3.0f, -2.0f),
        environmentIntensity = 0.3f,
    )
    scene.setViewOrigin(0.0f, 0.0f, 0.0f, 0.0f)
    // Panels are compositor layers: punch holes so the skydome doesn't paint over them
    scene.enableHolePunching(true)

    val sky =
        Entity.create(
            listOf(
                // Grabbed and spun from the controllers' state (see TheaterLayoutSystem#updateSkyDrag)
                Mesh("mesh://skybox".toUri(), hittable = MeshCollision.NoCollision),
                Material().apply { unlit = true },
                Transform(Pose(Vector3(0f), layout.loadSky())),
            ),
        )
    skydome = sky
    applySkydomeTexture()

    val (pose, scale) = layout.loadPanel()
    val main =
        Entity.createPanelEntity(
            R.id.smarttube_panel,
            // The user looks along +z (view origin yaw 0), so "in front" is +z
            Transform(pose),
            Scale(Vector3(scale)),
            Grabbable(),
        )
    val bar = Entity.createPanelEntity(R.layout.control_bar, Transform(pose))
    val input = Entity.createPanelEntity(R.layout.input_panel, Transform(pose), Visible(false))

    layout.sky = sky
    layout.bar = bar
    layout.input = input
    layout.main = main
  }

  private fun applySkydomeTexture() {
    val entity = skydome ?: return
    val future = systemManager.findSystem<SceneObjectSystem>().getSceneObject(entity)
    if (future == null) {
      Log.e(TAG, "Skydome scene object not found")
      return
    }
    future.thenAccept { sceneObject ->
      val material = sceneObject.mesh?.materials?.getOrNull(0)
      if (material == null) {
        Log.e(TAG, "Skydome material not found")
        return@thenAccept
      }
      material.setRepeat(1f, 1f, 0.5f, 0f)
      material.texture?.destroy()
      material.setAlbedoTexture(SceneTexture(Skydome.load(this)))
    }
  }

  companion object {
    private const val TAG = "FlowTheater"
    const val SMARTTUBE_PACKAGE = "io.github.yone983.smarttubeflow"
    const val SMARTTUBE_ACTIVITY = "com.liskovsoft.smartyoutubetv2.tv.ui.main.SplashActivity"
    private const val ACTION_TEXT = "io.github.yone983.smarttubeflow.action.THEATER_TEXT"
    private const val ACTION_FOCUS = "io.github.yone983.smarttubeflow.theater.action.TEXT_FOCUS"
  }
}
