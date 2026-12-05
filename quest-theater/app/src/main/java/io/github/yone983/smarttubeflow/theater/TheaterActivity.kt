package io.github.yone983.smarttubeflow.theater

import android.content.Intent
import android.util.Log
import androidx.core.net.toUri
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Quaternion
import com.meta.spatial.core.SpatialFeature
import com.meta.spatial.core.Vector3
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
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
import com.meta.spatial.toolkit.SceneObjectSystem
import com.meta.spatial.toolkit.Transform
import com.meta.spatial.toolkit.UIPanelSettings
import com.meta.spatial.toolkit.createPanelEntity
import com.meta.spatial.vr.VRFeature

/** Immersive theater: the user's skydome all around, SmartTube Flow on a big panel in front. */
class TheaterActivity : AppSystemActivity() {
  private var skydome: Entity? = null

  override fun registerFeatures(): List<SpatialFeature> = listOf(VRFeature(this))

  override fun registerPanels(): List<PanelRegistration> =
      listOf(
          IntentPanelRegistration(
              registrationId = R.id.smarttube_panel,
              intentCreator = {
                Intent(Intent.ACTION_MAIN).apply {
                  setClassName(SMARTTUBE_PACKAGE, SMARTTUBE_ACTIVITY)
                  putExtra("flow_theater", true) // shows SmartTube Flow's own BACK button
                }
              },
              settingsCreator = {
                UIPanelSettings(
                    shape = QuadShapeOptions(width = PANEL_WIDTH_M, height = PANEL_WIDTH_M * 9f / 16f),
                    display = DpDisplayOptions(width = 1280f, height = 720f),
                )
              },
          ),
          PanelRegistration(R.layout.input_panel) {
            config {
              width = INPUT_WIDTH_M
              height = INPUT_WIDTH_M * 120f / 900f
              layoutWidthInDp = 900f
              layoutHeightInDp = 120f
              layerConfig = LayerConfig()
              includeGlass = false
            }
            panel {
              val root = requireNotNull(rootView)
              val edit = root.findViewById<EditText>(R.id.input_text)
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

    skydome =
        Entity.create(
            listOf(
                Mesh("mesh://skybox".toUri(), hittable = MeshCollision.NoCollision),
                Material().apply { unlit = true },
                Transform(Pose(Vector3(0f))),
            ),
        )
    applySkydomeTexture()

    Entity.createPanelEntity(
        R.id.smarttube_panel,
        // The user looks along +z (view origin yaw 0), so "in front" is +z
        Transform(Pose(Vector3(0f, 1.6f, PANEL_DISTANCE_M), Quaternion(0f, 0f, 0f))),
        Grabbable(),
    )

    // Text input box, below and a bit closer than the main panel
    Entity.createPanelEntity(
        R.layout.input_panel,
        Transform(Pose(Vector3(0f, 0.5f, INPUT_DISTANCE_M), Quaternion(0f, 0f, 0f))),
        Grabbable(),
    )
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
    private const val PANEL_WIDTH_M = 3.2f
    private const val PANEL_DISTANCE_M = 3.0f
    private const val INPUT_DISTANCE_M = 2.2f
    private const val INPUT_WIDTH_M = 1.3f
    private const val ACTION_TEXT = "io.github.yone983.smarttubeflow.action.THEATER_TEXT"
  }
}
