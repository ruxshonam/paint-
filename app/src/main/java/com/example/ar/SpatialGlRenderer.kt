package com.example.ar

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.view.Surface
import android.view.WindowManager
import com.example.engine.StrokeMeshGenerator
import com.example.model.BrushStroke
import com.example.model.MaterialFinish
import com.example.model.StrokeMesh
import com.example.model.TrackingMode
import com.example.model.Vec3
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import java.util.concurrent.ConcurrentHashMap
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

class SpatialGlRenderer(
    private val context: Context,
) : GLSurfaceView.Renderer, SensorEventListener {

  private class GpuStrokeBuffers(
      val posBuffer: FloatBuffer,
      val normBuffer: FloatBuffer,
      val colBuffer: FloatBuffer,
      val idxBuffer: ShortBuffer,
      val indexCount: Int,
      val materialFinish: MaterialFinish,
  )

  private val bgRenderer = ArCameraBackgroundRenderer()

  private var meshProgram = 0
  private var uMvpHandle = 0
  private var uModelViewHandle = 0
  private var uLightDirHandle = 0
  private var uCameraPosHandle = 0
  private var uMetallicHandle = 0
  private var uRoughnessHandle = 0
  private var uEmissiveHandle = 0
  private var aPosHandle = 0
  private var aNormHandle = 0
  private var aColHandle = 0

  private var lineProgram = 0
  private var uLineMvpHandle = 0
  private var aLinePosHandle = 0
  private var aLineColHandle = 0

  private var gridVertexBuffer: FloatBuffer? = null
  private var gridColorBuffer: FloatBuffer? = null
  private var gridVertexCount = 0

  private var mirrorVertexBuffer: FloatBuffer? = null
  private var mirrorColorBuffer: FloatBuffer? = null
  private var mirrorVertexCount = 0

  private var viewportWidth = 1
  private var viewportHeight = 1
  private var displayGeometryDirty = true

  @Volatile var trackingMode: TrackingMode = TrackingMode.STUDIO
  @Volatile var arSession: Session? = null
  @Volatile var showMirrorPlane: Boolean = false
  @Volatile var showGrid: Boolean = true
  @Volatile var isArTrackingGood: Boolean = false
    private set

  // Orbit camera state for Studio & Camera+3D modes
  @Volatile var orbitYawDeg = 28f
  @Volatile var orbitPitchDeg = 18f
  @Volatile var orbitDistance = 1.6f
  @Volatile var targetX = 0f
  @Volatile var targetY = 0.05f
  @Volatile var targetZ = 0f

  // Subtle gyroscope / rotation vector delta for Camera+3D mode
  private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
  private var baseSensorRotationMatrix: FloatArray? = null
  private val currentSensorMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
  private val sensorDeltaMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }

  private val viewMatrix = FloatArray(16)
  private val projMatrix = FloatArray(16)
  private val vpMatrix = FloatArray(16)
  private val invVpMatrix = FloatArray(16)
  private val cameraPos = FloatArray(3)
  private val cameraForward = FloatArray(3)

  private val gpuCache = ConcurrentHashMap<String, GpuStrokeBuffers>()
  @Volatile private var committedStrokes: List<BrushStroke> = emptyList()
  @Volatile private var activeStroke: BrushStroke? = null
  @Volatile private var activeBuffers: GpuStrokeBuffers? = null
  @Volatile private var activeStrokePointCount: Int = -1

  fun startSensors() {
    val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        ?: sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    if (sensor != null) {
      sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
    }
  }

  fun stopSensors() {
    sensorManager.unregisterListener(this)
    baseSensorRotationMatrix = null
  }

  fun recenterCamera() {
    orbitYawDeg = 0f
    orbitPitchDeg = 12f
    orbitDistance = 1.55f
    targetX = 0f
    targetY = 0f
    targetZ = 0f
    baseSensorRotationMatrix = null
    Matrix.setIdentityM(sensorDeltaMatrix, 0)
  }

  fun updateStrokes(committed: List<BrushStroke>, active: BrushStroke?) {
    committedStrokes = committed
    activeStroke = active
    val activeIds = committed.mapTo(HashSet()) { it.id }
    gpuCache.keys.removeAll { it !in activeIds }
  }

  override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
    GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    GLES20.glEnable(GLES20.GL_BLEND)
    GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

    bgRenderer.createOnGlThread()

    meshProgram = ShaderProgram.createProgram(MESH_VERTEX_SHADER, MESH_FRAGMENT_SHADER)
    uMvpHandle = GLES20.glGetUniformLocation(meshProgram, "u_Mvp")
    uModelViewHandle = GLES20.glGetUniformLocation(meshProgram, "u_View")
    uLightDirHandle = GLES20.glGetUniformLocation(meshProgram, "u_LightDir")
    uCameraPosHandle = GLES20.glGetUniformLocation(meshProgram, "u_CameraPos")
    uMetallicHandle = GLES20.glGetUniformLocation(meshProgram, "u_Metallic")
    uRoughnessHandle = GLES20.glGetUniformLocation(meshProgram, "u_Roughness")
    uEmissiveHandle = GLES20.glGetUniformLocation(meshProgram, "u_Emissive")
    aPosHandle = GLES20.glGetAttribLocation(meshProgram, "a_Position")
    aNormHandle = GLES20.glGetAttribLocation(meshProgram, "a_Normal")
    aColHandle = GLES20.glGetAttribLocation(meshProgram, "a_Color")

    lineProgram = ShaderProgram.createProgram(LINE_VERTEX_SHADER, LINE_FRAGMENT_SHADER)
    uLineMvpHandle = GLES20.glGetUniformLocation(lineProgram, "u_Mvp")
    aLinePosHandle = GLES20.glGetAttribLocation(lineProgram, "a_Position")
    aLineColHandle = GLES20.glGetAttribLocation(lineProgram, "a_Color")

    buildStudioGrid()
    buildMirrorGuide()
    gpuCache.clear()
  }

  override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
    viewportWidth = width.coerceAtLeast(1)
    viewportHeight = height.coerceAtLeast(1)
    GLES20.glViewport(0, 0, viewportWidth, viewportHeight)
    displayGeometryDirty = true
  }

  override fun onDrawFrame(gl: GL10?) {
    val mode = trackingMode
    val session = arSession

    if (mode == TrackingMode.AR_CORE && session != null) {
      drawArCoreFrame(session)
    } else {
      drawFallbackOrStudioFrame(mode)
    }
  }

  private fun drawArCoreFrame(session: Session) {
    GLES20.glClearColor(0.05f, 0.06f, 0.08f, 1f)
    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

    if (displayGeometryDirty) {
      val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
      @Suppress("DEPRECATION")
      val rotation = wm.defaultDisplay?.rotation ?: Surface.ROTATION_0
      session.setDisplayGeometry(rotation, viewportWidth, viewportHeight)
      displayGeometryDirty = false
    }

    val frame: Frame =
        try {
          session.setCameraTextureName(bgRenderer.textureId)
          session.update()
        } catch (_: Throwable) {
          drawFallbackOrStudioFrame(TrackingMode.CAMERA_ORBIT)
          return
        }

    bgRenderer.draw(frame)

    val arCamera = frame.camera
    isArTrackingGood = arCamera.trackingState == TrackingState.TRACKING

    arCamera.getViewMatrix(viewMatrix, 0)
    arCamera.getProjectionMatrix(projMatrix, 0, 0.05f, 40f)
    Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
    Matrix.invertM(invVpMatrix, 0, vpMatrix, 0)

    val pose = arCamera.pose
    cameraPos[0] = pose.tx()
    cameraPos[1] = pose.ty()
    cameraPos[2] = pose.tz()
    val zAxis = pose.zAxis
    cameraForward[0] = -zAxis[0]
    cameraForward[1] = -zAxis[1]
    cameraForward[2] = -zAxis[2]

    if (showGrid) {
      // Show subtle reference origin grid slightly below AR origin if no planes or always faint
      drawGridLines(vpMatrix)
    }
    if (showMirrorPlane) {
      drawMirrorLines(vpMatrix)
    }

    // Also render faint plane markers for tracked AR planes
    if (isArTrackingGood) {
      val planes = session.getAllTrackables(Plane::class.java)
      if (planes.isNotEmpty()) {
        // Subtle floor/wall awareness handled via grid; keep view uncluttered
      }
    }

    drawAllStrokes()
  }

  private fun drawFallbackOrStudioFrame(mode: TrackingMode) {
    isArTrackingGood = true
    if (mode == TrackingMode.CAMERA_ORBIT) {
      GLES20.glClearColor(0f, 0f, 0f, 0f)
    } else {
      GLES20.glClearColor(0.06f, 0.07f, 0.10f, 1f)
    }
    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

    val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
    Matrix.perspectiveM(projMatrix, 0, 50f, aspect, 0.05f, 40f)

    val yawRad = Math.toRadians(orbitYawDeg.toDouble()).toFloat()
    val pitchRad = Math.toRadians(orbitPitchDeg.toDouble()).toFloat()
    val eyeX = targetX + orbitDistance * cos(pitchRad) * sin(yawRad)
    val eyeY = targetY + orbitDistance * sin(pitchRad)
    val eyeZ = targetZ + orbitDistance * cos(pitchRad) * cos(yawRad)

    val baseView = FloatArray(16)
    Matrix.setLookAtM(baseView, 0, eyeX, eyeY, eyeZ, targetX, targetY, targetZ, 0f, 1f, 0f)

    if (mode == TrackingMode.CAMERA_ORBIT) {
      Matrix.multiplyMM(viewMatrix, 0, sensorDeltaMatrix, 0, baseView, 0)
    } else {
      baseView.copyInto(viewMatrix)
    }

    cameraPos[0] = eyeX
    cameraPos[1] = eyeY
    cameraPos[2] = eyeZ
    val len = kotlin.math.sqrt((targetX - eyeX) * (targetX - eyeX) + (targetY - eyeY) * (targetY - eyeY) + (targetZ - eyeZ) * (targetZ - eyeZ)).coerceAtLeast(1e-4f)
    cameraForward[0] = (targetX - eyeX) / len
    cameraForward[1] = (targetY - eyeY) / len
    cameraForward[2] = (targetZ - eyeZ) / len

    Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
    Matrix.invertM(invVpMatrix, 0, vpMatrix, 0)

    if (showGrid) {
      drawGridLines(vpMatrix)
    }
    if (showMirrorPlane) {
      drawMirrorLines(vpMatrix)
    }

    drawAllStrokes()
  }

  private fun drawAllStrokes() {
    GLES20.glUseProgram(meshProgram)
    GLES20.glUniformMatrix4fv(uMvpHandle, 1, false, vpMatrix, 0)
    GLES20.glUniformMatrix4fv(uModelViewHandle, 1, false, viewMatrix, 0)
    GLES20.glUniform3f(uLightDirHandle, 0.45f, 0.85f, 0.65f)
    GLES20.glUniform3f(uCameraPosHandle, cameraPos[0], cameraPos[1], cameraPos[2])

    val snapshot = committedStrokes
    for (stroke in snapshot) {
      val buffers =
          gpuCache.getOrPut(stroke.id) {
            uploadStrokeMesh(StrokeMeshGenerator.generate(stroke))
          }
      drawGpuStroke(buffers)
    }

    val current = activeStroke
    if (current != null) {
      val ptCount = current.points.size
      if (activeBuffers == null || activeStrokePointCount != ptCount) {
        activeBuffers = uploadStrokeMesh(StrokeMeshGenerator.generate(current, smoothCurve = false))
        activeStrokePointCount = ptCount
      }
      activeBuffers?.let { drawGpuStroke(it) }
    } else {
      activeBuffers = null
      activeStrokePointCount = -1
    }
  }

  private fun drawGpuStroke(gpu: GpuStrokeBuffers) {
    if (gpu.indexCount <= 0) return

    GLES20.glUniform1f(uMetallicHandle, gpu.materialFinish.metallicFactor)
    GLES20.glUniform1f(uRoughnessHandle, gpu.materialFinish.roughnessFactor)
    GLES20.glUniform1f(uEmissiveHandle, gpu.materialFinish.emissiveStrength)

    gpu.posBuffer.position(0)
    gpu.normBuffer.position(0)
    gpu.colBuffer.position(0)
    gpu.idxBuffer.position(0)

    GLES20.glVertexAttribPointer(aPosHandle, 3, GLES20.GL_FLOAT, false, 0, gpu.posBuffer)
    GLES20.glVertexAttribPointer(aNormHandle, 3, GLES20.GL_FLOAT, false, 0, gpu.normBuffer)
    GLES20.glVertexAttribPointer(aColHandle, 4, GLES20.GL_FLOAT, false, 0, gpu.colBuffer)
    GLES20.glEnableVertexAttribArray(aPosHandle)
    GLES20.glEnableVertexAttribArray(aNormHandle)
    GLES20.glEnableVertexAttribArray(aColHandle)

    GLES20.glDrawElements(GLES20.GL_TRIANGLES, gpu.indexCount, GLES20.GL_UNSIGNED_SHORT, gpu.idxBuffer)

    GLES20.glDisableVertexAttribArray(aPosHandle)
    GLES20.glDisableVertexAttribArray(aNormHandle)
    GLES20.glDisableVertexAttribArray(aColHandle)
  }

  private fun uploadStrokeMesh(mesh: StrokeMesh): GpuStrokeBuffers {
    val posBuf =
        ByteBuffer.allocateDirect(mesh.positions.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
              put(mesh.positions)
              position(0)
            }
    val normBuf =
        ByteBuffer.allocateDirect(mesh.normals.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
              put(mesh.normals)
              position(0)
            }
    val colBuf =
        ByteBuffer.allocateDirect(mesh.colors.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
              put(mesh.colors)
              position(0)
            }
    val safeIndexCount = mesh.indices.size
    val idxBuf =
        ByteBuffer.allocateDirect(safeIndexCount * 2)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
            .apply {
              for (i in mesh.indices) {
                put(i.toShort())
              }
              position(0)
            }
    return GpuStrokeBuffers(posBuf, normBuf, colBuf, idxBuf, safeIndexCount, mesh.materialFinish)
  }

  /**
   * Unprojects a 2D screen touch into a 3D world-space ray (origin, normalized direction).
   */
  fun screenToRay(screenX: Float, screenY: Float): Pair<Vec3, Vec3> {
    val ndcX = (2f * screenX / viewportWidth.toFloat()) - 1f
    val ndcY = 1f - (2f * screenY / viewportHeight.toFloat())

    val nearClip = floatArrayOf(ndcX, ndcY, -1f, 1f)
    val farClip = floatArrayOf(ndcX, ndcY, 1f, 1f)
    val nearWorld = FloatArray(4)
    val farWorld = FloatArray(4)

    Matrix.multiplyMV(nearWorld, 0, invVpMatrix, 0, nearClip, 0)
    Matrix.multiplyMV(farWorld, 0, invVpMatrix, 0, farClip, 0)

    val nw = if (kotlin.math.abs(nearWorld[3]) > 1e-6f) nearWorld[3] else 1f
    val fw = if (kotlin.math.abs(farWorld[3]) > 1e-6f) farWorld[3] else 1f

    val origin = Vec3(nearWorld[0] / nw, nearWorld[1] / nw, nearWorld[2] / nw)
    val farPt = Vec3(farWorld[0] / fw, farWorld[1] / fw, farWorld[2] / fw)
    val dir = (farPt - origin).normalized()
    return origin to dir
  }

  /**
   * Projects a screen touch point onto a virtual plane perpendicular to camera forward at `depthMeters`.
   */
  fun screenToWorldPoint(screenX: Float, screenY: Float, depthMeters: Float): Vec3 {
    val (rayOrigin, rayDir) = screenToRay(screenX, screenY)
    val camPos = Vec3(cameraPos[0], cameraPos[1], cameraPos[2])
    val camFwd = Vec3(cameraForward[0], cameraForward[1], cameraForward[2]).normalized()
    val planeCenter = camPos + camFwd * depthMeters
    val denom = rayDir.dot(camFwd)
    if (kotlin.math.abs(denom) < 1e-4f) {
      return camPos + rayDir * depthMeters
    }
    val t = ((planeCenter - rayOrigin).dot(camFwd)) / denom
    return rayOrigin + rayDir * t.coerceIn(0.15f, 8f)
  }

  fun getAirBrushPoint(depthMeters: Float): Vec3 {
    val camPos = Vec3(cameraPos[0], cameraPos[1], cameraPos[2])
    val camFwd = Vec3(cameraForward[0], cameraForward[1], cameraForward[2]).normalized()
    return camPos + camFwd * depthMeters
  }

  private fun buildStudioGrid() {
    val pos = ArrayList<Float>()
    val col = ArrayList<Float>()
    val y = -0.35f
    val extent = 1.6f
    val step = 0.2f
    var v = -extent
    while (v <= extent + 0.001f) {
      val isCenter = kotlin.math.abs(v) < 0.01f
      val alpha = if (isCenter) 0.45f else 0.16f
      val r = if (isCenter) 0.18f else 0.55f
      val g = if (isCenter) 0.90f else 0.62f
      val b = if (isCenter) 0.84f else 0.78f

      // Line along Z
      pos.add(v); pos.add(y); pos.add(-extent)
      pos.add(v); pos.add(y); pos.add(extent)
      repeat(2) { col.add(r); col.add(g); col.add(b); col.add(alpha) }

      // Line along X
      pos.add(-extent); pos.add(y); pos.add(v)
      pos.add(extent); pos.add(y); pos.add(v)
      repeat(2) { col.add(r); col.add(g); col.add(b); col.add(alpha) }

      v += step
    }

    // Subtle Y-up origin axis indicator
    pos.add(0f); pos.add(y); pos.add(0f)
    pos.add(0f); pos.add(y + 0.25f); pos.add(0f)
    repeat(2) { col.add(1f); col.add(0.42f); col.add(0.29f); col.add(0.6f) }

    gridVertexCount = pos.size / 3
    gridVertexBuffer =
        ByteBuffer.allocateDirect(pos.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
          pos.forEach { put(it) }
          position(0)
        }
    gridColorBuffer =
        ByteBuffer.allocateDirect(col.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
          col.forEach { put(it) }
          position(0)
        }
  }

  private fun buildMirrorGuide() {
    val pos = ArrayList<Float>()
    val col = ArrayList<Float>()
    val h = 0.6f
    val d = 0.6f
    // Vertical dashed border on X = 0
    val pts =
        listOf(
            0f to -0.35f, -d to -0.35f,
            0f to -0.35f, d to -0.35f,
            -d to -0.35f, -d to h,
            d to -0.35f, d to h,
            -d to h, d to h,
        )
    // Add 4 edges of X=0 plane
    val lines =
        floatArrayOf(
            0f, -0.35f, -d, 0f, -0.35f, d,
            0f, h, -d, 0f, h, d,
            0f, -0.35f, -d, 0f, h, -d,
            0f, -0.35f, d, 0f, h, d,
        )
    for (f in lines) pos.add(f)
    repeat(lines.size / 3) {
      col.add(0.18f); col.add(0.90f); col.add(0.84f); col.add(0.45f)
    }
    mirrorVertexCount = pos.size / 3
    mirrorVertexBuffer =
        ByteBuffer.allocateDirect(pos.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
          pos.forEach { put(it) }
          position(0)
        }
    mirrorColorBuffer =
        ByteBuffer.allocateDirect(col.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
          col.forEach { put(it) }
          position(0)
        }
  }

  private fun drawGridLines(mvp: FloatArray) {
    val vb = gridVertexBuffer ?: return
    val cb = gridColorBuffer ?: return
    drawLinesInternal(mvp, vb, cb, gridVertexCount, lineWidth = 1.5f)
  }

  private fun drawMirrorLines(mvp: FloatArray) {
    val vb = mirrorVertexBuffer ?: return
    val cb = mirrorColorBuffer ?: return
    drawLinesInternal(mvp, vb, cb, mirrorVertexCount, lineWidth = 2.5f)
  }

  private fun drawLinesInternal(
      mvp: FloatArray,
      vb: FloatBuffer,
      cb: FloatBuffer,
      count: Int,
      lineWidth: Float,
  ) {
    vb.position(0)
    cb.position(0)
    GLES20.glUseProgram(lineProgram)
    GLES20.glLineWidth(lineWidth)
    GLES20.glUniformMatrix4fv(uLineMvpHandle, 1, false, mvp, 0)
    GLES20.glVertexAttribPointer(aLinePosHandle, 3, GLES20.GL_FLOAT, false, 0, vb)
    GLES20.glVertexAttribPointer(aLineColHandle, 4, GLES20.GL_FLOAT, false, 0, cb)
    GLES20.glEnableVertexAttribArray(aLinePosHandle)
    GLES20.glEnableVertexAttribArray(aLineColHandle)
    GLES20.glDrawArrays(GLES20.GL_LINES, 0, count)
    GLES20.glDisableVertexAttribArray(aLinePosHandle)
    GLES20.glDisableVertexAttribArray(aLineColHandle)
  }

  override fun onSensorChanged(event: SensorEvent) {
    if (trackingMode != TrackingMode.CAMERA_ORBIT) return
    val rot = FloatArray(16)
    SensorManager.getRotationMatrixFromVector(rot, event.values)
    val base = baseSensorRotationMatrix
    if (base == null) {
      val inv = FloatArray(16)
      Matrix.invertM(inv, 0, rot, 0)
      baseSensorRotationMatrix = inv
    } else {
      Matrix.multiplyMM(currentSensorMatrix, 0, rot, 0, base, 0)
      currentSensorMatrix.copyInto(sensorDeltaMatrix)
    }
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

  companion object {
    private const val MESH_VERTEX_SHADER =
        """
        uniform mat4 u_Mvp;
        attribute vec3 a_Position;
        attribute vec3 a_Normal;
        attribute vec4 a_Color;
        varying vec3 v_WorldPos;
        varying vec3 v_Normal;
        varying vec4 v_Color;
        void main() {
          v_WorldPos = a_Position;
          v_Normal = normalize(a_Normal);
          v_Color = a_Color;
          gl_Position = u_Mvp * vec4(a_Position, 1.0);
        }
        """

    private const val MESH_FRAGMENT_SHADER =
        """
        precision mediump float;
        uniform vec3 u_LightDir;
        uniform vec3 u_CameraPos;
        uniform float u_Metallic;
        uniform float u_Roughness;
        uniform float u_Emissive;
        varying vec3 v_WorldPos;
        varying vec3 v_Normal;
        varying vec4 v_Color;
        void main() {
          vec3 N = normalize(v_Normal);
          vec3 L = normalize(u_LightDir);
          vec3 V = normalize(u_CameraPos - v_WorldPos);
          vec3 H = normalize(L + V);

          // Two-sided fill light so sculptures look rich from every angle
          float ndotl = max(dot(N, L), 0.0);
          float rimFill = max(dot(N, -L), 0.0) * 0.28;
          float skyAmbient = 0.28 + 0.12 * N.y;

          float shininess = mix(96.0, 12.0, u_Roughness);
          float specStrength = mix(0.25, 0.95, u_Metallic + (1.0 - u_Roughness) * 0.6);
          float spec = pow(max(dot(N, H), 0.0), shininess) * specStrength;

          // Fresnel edge highlight
          float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.0) * (0.15 + 0.35 * u_Metallic);

          vec3 base = v_Color.rgb;
          vec3 lit = base * (skyAmbient + ndotl * 0.78 + rimFill)
                   + mix(vec3(1.0), base, u_Metallic) * (spec + fresnel);
          vec3 emissive = base * u_Emissive * 0.65;

          gl_FragColor = vec4(clamp(lit + emissive, 0.0, 1.0), v_Color.a);
        }
        """

    private const val LINE_VERTEX_SHADER =
        """
        uniform mat4 u_Mvp;
        attribute vec3 a_Position;
        attribute vec4 a_Color;
        varying vec4 v_Color;
        void main() {
          v_Color = a_Color;
          gl_Position = u_Mvp * vec4(a_Position, 1.0);
        }
        """

    private const val LINE_FRAGMENT_SHADER =
        """
        precision mediump float;
        varying vec4 v_Color;
        void main() {
          gl_FragColor = v_Color;
        }
        """
  }
}
