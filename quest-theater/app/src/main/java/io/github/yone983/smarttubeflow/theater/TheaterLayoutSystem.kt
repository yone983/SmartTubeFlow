package io.github.yone983.smarttubeflow.theater

import android.content.Context
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Pose
import com.meta.spatial.core.Quaternion
import com.meta.spatial.core.Query
import com.meta.spatial.core.SystemBase
import com.meta.spatial.core.Vector3
import com.meta.spatial.runtime.ButtonBits
import com.meta.spatial.toolkit.Controller
import com.meta.spatial.toolkit.Scale
import com.meta.spatial.toolkit.Transform
import com.meta.spatial.toolkit.Visible
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** What a held control bar button does. */
enum class Move { LEFT, RIGHT, UP, DOWN, NEAR, FAR, BIGGER, SMALLER }

/**
 * Theater layout: moves/scales the main panel (orbit around the viewer or slide in its own plane),
 * keeps the control bar and the input box under it, and lets the user grab and spin the skydome.
 * Panel callbacks run on the UI thread, so they only set requests here; the work is done per frame.
 */
class TheaterLayoutSystem(
    private val context: Context,
    private val viewer: () -> Pose,
) : SystemBase() {
  var main: Entity? = null
  var bar: Entity? = null
  var input: Entity? = null
  var sky: Entity? = null

  @Volatile var held: Move? = null
  @Volatile var sphereMode = true
  @Volatile var inputVisible = false
  @Volatile private var resetPanelRequested = false
  @Volatile private var resetSkyRequested = false

  private var scale = 1f
  private var lastTime = System.currentTimeMillis()
  private var lastMainPose: Pose? = null
  private var lastScale = -1f
  private var lastInputVisible: Boolean? = null

  // Skydome drag
  private var dragSource: Entity? = null
  private var dragStartDir = Vector3(0f, 0f, 1f)
  private var dragStartRot = Quaternion(1f, 0f, 0f, 0f)

  fun resetPanel() {
    resetPanelRequested = true
  }

  fun resetSky() {
    resetSkyRequested = true
  }

  override fun execute() {
    val now = System.currentTimeMillis()
    val dt = ((now - lastTime) / 1000f).coerceIn(0f, 0.1f)
    lastTime = now

    val main = main ?: return
    if (resetPanelRequested) {
      resetPanelRequested = false
      main.setComponent(Transform(DEFAULT_POSE))
      scale = 1f
      main.setComponent(Scale(Vector3(scale)))
    }
    if (resetSkyRequested) {
      resetSkyRequested = false
      dragSource = null
      sky?.setComponent(Transform(Pose(Vector3(0f), Quaternion(1f, 0f, 0f, 0f))))
    }

    held?.let { applyMove(main, it, dt) }
    updateFollowers(main)
    updateSkyDrag()
  }

  // ---- Main panel ----

  private fun applyMove(main: Entity, move: Move, dt: Float) {
    val pose = main.getComponent<Transform>().transform
    val head = viewer().t
    var p = pose.t
    var q = pose.q

    when (move) {
      Move.BIGGER, Move.SMALLER -> {
        val factor = 1f + (if (move == Move.BIGGER) 1f else -1f) * SCALE_PER_SEC * dt
        scale = (scale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
        main.setComponent(Scale(Vector3(scale)))
        return
      }
      Move.NEAR, Move.FAR -> {
        val v = p - head
        val dist = v.length()
        if (dist < 0.01f) return
        val factor = 1f + (if (move == Move.FAR) 1f else -1f) * DEPTH_PER_SEC * dt
        val newDist = (dist * factor).coerceIn(MIN_DISTANCE, MAX_DISTANCE)
        p = head + v * (newDist / dist)
      }
      else ->
          if (sphereMode) {
            // Orbit around the viewer at the same distance, always facing them
            val v = p - head
            val r = v.length()
            if (r < 0.01f) return
            var yaw = atan2(v.x, v.z)
            var pitch = asin((v.y / r).coerceIn(-1f, 1f))
            val step = ORBIT_DEG_PER_SEC * dt * DEG
            when (move) {
              Move.LEFT -> yaw -= step
              Move.RIGHT -> yaw += step
              Move.UP -> pitch += step
              else -> pitch -= step
            }
            pitch = pitch.coerceIn(-MAX_PITCH, MAX_PITCH)
            p = head + Vector3(cos(pitch) * sin(yaw), sin(pitch), cos(pitch) * cos(yaw)) * r
            q = facing(yaw, pitch)
          } else {
            // Slide in the panel's own plane
            val step = SLIDE_M_PER_SEC * dt
            p =
                when (move) {
                  Move.LEFT -> p - q * Vector3(step, 0f, 0f)
                  Move.RIGHT -> p + q * Vector3(step, 0f, 0f)
                  Move.UP -> p + q * Vector3(0f, step, 0f)
                  else -> p - q * Vector3(0f, step, 0f)
                }
          }
    }
    main.setComponent(Transform(Pose(p, q)))
  }

  /** Keeps the control bar (and the input box) just under the main panel, same orientation. */
  private fun updateFollowers(main: Entity) {
    val pose = main.getComponent<Transform>().transform
    val visibleChanged = lastInputVisible != inputVisible
    val last = lastMainPose
    if (!visibleChanged && last != null && lastScale == scale && same(last, pose)) {
      return
    }
    lastMainPose = Pose(pose.t, pose.q)
    lastScale = scale
    lastInputVisible = inputVisible

    val half = PANEL_HEIGHT_M * scale / 2f
    val barY = -(half + GAP_M + BAR_HEIGHT_M / 2f)
    bar?.setComponent(Transform(Pose(pose.t + pose.q * Vector3(0f, barY, -0.02f), pose.q)))

    input?.let {
      val inputY = barY - BAR_HEIGHT_M / 2f - GAP_M - INPUT_HEIGHT_M / 2f
      it.setComponent(Transform(Pose(pose.t + pose.q * Vector3(0f, inputY, -0.04f), pose.q)))
      if (visibleChanged) {
        it.setComponent(Visible(inputVisible))
      }
    }
  }

  // ---- Skydome: grab and spin ----

  /**
   * Pinch (or trigger / grip) while the pointer isn't on one of our panels grabs the skydome; it then follows the pointer.
   * Done from the controllers' state rather than from hits on the skydome mesh, which the pointer doesn't report.
   */
  private fun updateSkyDrag() {
    val sky = sky ?: return

    val source = dragSource
    if (source != null) {
      val controller = source.tryGetComponent<Controller>()
      if (controller == null || !controller.isActive || (controller.buttonState and GRAB_BUTTONS) == 0) {
        dragSource = null
        return
      }
      val dir = forward(source) ?: return
      val center = sky.getComponent<Transform>().transform.t
      val rot = (arc(dragStartDir, dir) * dragStartRot).normalize()
      sky.setComponent(Transform(Pose(center, rot)))
      return
    }

    for (entity in Query.where { has(Controller.id, Transform.id) }.eval()) {
      val controller = entity.getComponent<Controller>()
      val pressed = controller.changedButtons and controller.buttonState and GRAB_BUTTONS
      if (!controller.isActive || pressed == 0) continue
      val ray = entity.getComponent<Transform>().transform
      val dir = forward(entity) ?: continue
      if (hitsPanel(ray.t, dir)) continue

      dragSource = entity
      dragStartDir = dir
      dragStartRot = sky.getComponent<Transform>().transform.q
      return
    }
  }

  private fun forward(entity: Entity): Vector3? {
    val pose = entity.tryGetComponent<Transform>()?.transform ?: return null
    val dir = pose.q * Vector3(0f, 0f, 1f)
    return if (dir.length() > 0.001f) dir.normalize() else null
  }

  /** The pointer ray hits the main panel, the control bar or the (visible) input box. */
  private fun hitsPanel(origin: Vector3, dir: Vector3): Boolean {
    main?.let { if (hitsQuad(it, origin, dir, PANEL_WIDTH_M * scale, PANEL_HEIGHT_M * scale)) return true }
    bar?.let { if (hitsQuad(it, origin, dir, BAR_WIDTH_M, BAR_HEIGHT_M)) return true }
    input?.let { if (inputVisible && hitsQuad(it, origin, dir, INPUT_WIDTH_M, INPUT_HEIGHT_M)) return true }
    return false
  }

  private fun hitsQuad(entity: Entity, origin: Vector3, dir: Vector3, width: Float, height: Float): Boolean {
    val pose = entity.tryGetComponent<Transform>()?.transform ?: return false
    val normal = pose.q * Vector3(0f, 0f, 1f)
    val denom = dir.dot(normal)
    if (kotlin.math.abs(denom) < 1e-4f) return false
    val t = (pose.t - origin).dot(normal) / denom
    if (t <= 0f) return false
    val local = pose.q.inverse() * (origin + dir * t - pose.t)
    return kotlin.math.abs(local.x) <= width / 2f + HIT_MARGIN_M && kotlin.math.abs(local.y) <= height / 2f + HIT_MARGIN_M
  }

  // ---- Saving the layout ----

  fun save() {
    val main = main ?: return
    val p = main.getComponent<Transform>().transform
    val s = sky?.getComponent<Transform>()?.transform?.q ?: Quaternion(1f, 0f, 0f, 0f)
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        .putString("panel", listOf(p.t.x, p.t.y, p.t.z, p.q.w, p.q.x, p.q.y, p.q.z, scale).joinToString(","))
        .putString("sky", listOf(s.w, s.x, s.y, s.z).joinToString(","))
        .apply()
  }

  /** Saved main panel pose and scale, or the default. */
  fun loadPanel(): Pair<Pose, Float> {
    val v = read("panel", 8) ?: return Pair(DEFAULT_POSE, 1f)
    scale = v[7].coerceIn(MIN_SCALE, MAX_SCALE)
    return Pair(Pose(Vector3(v[0], v[1], v[2]), Quaternion(v[3], v[4], v[5], v[6]).normalize()), scale)
  }

  fun loadSky(): Quaternion {
    val v = read("sky", 4) ?: return Quaternion(1f, 0f, 0f, 0f)
    return Quaternion(v[0], v[1], v[2], v[3]).normalize()
  }

  private fun read(key: String, count: Int): List<Float>? {
    val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, null) ?: return null
    val values = raw.split(",").mapNotNull { it.toFloatOrNull() }
    return if (values.size == count && values.none { it.isNaN() }) values else null
  }

  companion object {
    private const val PREFS = "theater_layout"
    const val PANEL_WIDTH_M = 3.2f
    const val PANEL_HEIGHT_M = PANEL_WIDTH_M * 9f / 16f
    const val PANEL_DISTANCE_M = 3.0f
    const val BAR_WIDTH_M = 1.9f
    const val BAR_HEIGHT_M = BAR_WIDTH_M * 88f / 1280f
    const val INPUT_WIDTH_M = 1.9f
    const val INPUT_HEIGHT_M = INPUT_WIDTH_M * 120f / 900f
    private const val GAP_M = 0.04f
    private const val HIT_MARGIN_M = 0.05f
    val DEFAULT_POSE = Pose(Vector3(0f, 1.6f, PANEL_DISTANCE_M), Quaternion(1f, 0f, 0f, 0f))

    private const val DEG = (PI / 180.0).toFloat()
    private const val ORBIT_DEG_PER_SEC = 30f
    private const val SLIDE_M_PER_SEC = 0.6f
    private const val DEPTH_PER_SEC = 0.5f
    private const val SCALE_PER_SEC = 0.5f
    private const val MIN_SCALE = 0.25f
    private const val MAX_SCALE = 4f
    private const val MIN_DISTANCE = 0.6f
    private const val MAX_DISTANCE = 20f
    private const val MAX_PITCH = 80f * DEG

    private val GRAB_BUTTONS =
        ButtonBits.ButtonTriggerL or ButtonBits.ButtonTriggerR or
            ButtonBits.ButtonSqueezeL or ButtonBits.ButtonSqueezeR

    /** Quaternion(w, x, y, z) for a rotation of [angle] radians around a unit [axis]. */
    private fun axisAngle(axis: Vector3, angle: Float): Quaternion {
      val s = sin(angle / 2f)
      return Quaternion(cos(angle / 2f), axis.x * s, axis.y * s, axis.z * s)
    }

    /** Panel rotation so that its front (looking along +z from the viewer) faces the viewer. */
    private fun facing(yaw: Float, pitch: Float): Quaternion =
        (axisAngle(Vector3(0f, 1f, 0f), yaw) * axisAngle(Vector3(1f, 0f, 0f), -pitch)).normalize()

    /** Shortest rotation that turns unit vector [from] into unit vector [to]. */
    private fun arc(from: Vector3, to: Vector3): Quaternion {
      val d = from.dot(to)
      if (d < -0.9999f) {
        return axisAngle(Vector3(0f, 1f, 0f), PI.toFloat())
      }
      val c = from.cross(to)
      val w = 1f + d
      val n = sqrt(w * w + c.dot(c))
      return Quaternion(w / n, c.x / n, c.y / n, c.z / n)
    }

    private fun same(a: Pose, b: Pose): Boolean =
        a.t.distanceTo(b.t) < 1e-4f && kotlin.math.abs(a.q.dot(b.q)) > 0.999999f
  }
}
