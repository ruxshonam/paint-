package com.example.ui.components

import android.app.Activity
import android.graphics.PixelFormat
import android.opengl.GLSurfaceView
import android.util.Log
import android.view.ViewGroup
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ar.ArAvailability
import com.example.ar.ArSessionManager
import com.example.ar.SpatialGlRenderer
import com.example.model.InteractionTool
import com.example.model.TrackingMode
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel
import kotlin.math.abs
import kotlinx.coroutines.delay

@Composable
fun SpatialViewport(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    renderer: SpatialGlRenderer,
    arSessionManager: ArSessionManager,
    modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val currentState by rememberUpdatedState(uiState)

  // Keep renderer synced with latest strokes & visual flags
  LaunchedEffect(uiState.strokes, uiState.activeStroke) {
    renderer.updateStrokes(uiState.strokes, uiState.activeStroke)
  }
  LaunchedEffect(uiState.mirrorSymmetryX, uiState.showGrid) {
    renderer.showMirrorPlane = uiState.mirrorSymmetryX
    renderer.showGrid = uiState.showGrid
  }

  // Manage ARCore / Sensor lifecycle safely around trackingMode & cameraPermissionGranted
  DisposableEffect(lifecycleOwner, uiState.trackingMode, uiState.cameraPermissionGranted) {
    val activity = context as? Activity
    fun syncMode() {
      when (currentState.trackingMode) {
        TrackingMode.AR_CORE -> {
          renderer.stopSensors()
          if (currentState.cameraPermissionGranted && activity != null) {
            val status = arSessionManager.tryCreateOrResume(activity)
            viewModel.setArAvailability(status)
            if (status == ArAvailability.READY) {
              renderer.arSession = arSessionManager.session
              renderer.trackingMode = TrackingMode.AR_CORE
            } else {
              renderer.arSession = null
              renderer.trackingMode = TrackingMode.CAMERA_ORBIT
              renderer.startSensors()
            }
          } else {
            renderer.trackingMode = TrackingMode.STUDIO
          }
        }
        TrackingMode.CAMERA_ORBIT -> {
          arSessionManager.pauseSession()
          renderer.arSession = null
          renderer.trackingMode = TrackingMode.CAMERA_ORBIT
          renderer.startSensors()
        }
        TrackingMode.STUDIO -> {
          arSessionManager.pauseSession()
          renderer.arSession = null
          renderer.stopSensors()
          renderer.trackingMode = TrackingMode.STUDIO
        }
      }
    }

    syncMode()

    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> syncMode()
        Lifecycle.Event.ON_PAUSE -> {
          arSessionManager.pauseSession()
          renderer.stopSensors()
        }
        Lifecycle.Event.ON_DESTROY -> {
          arSessionManager.closeSession()
          renderer.stopSensors()
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      renderer.stopSensors()
    }
  }

  // Air-brush continuous sampling loop while user holds "Air Draw" button
  LaunchedEffect(uiState.isAirBrushing, uiState.drawDepthMeters) {
    if (uiState.isAirBrushing) {
      val firstPt = renderer.getAirBrushPoint(currentState.drawDepthMeters)
      viewModel.beginStroke(firstPt)
      while (true) {
        delay(28L)
        val pt = renderer.getAirBrushPoint(currentState.drawDepthMeters)
        viewModel.appendStrokePoint(pt)
      }
    } else if (currentState.activeStroke != null && currentState.activeTool == InteractionTool.DRAW) {
      // Only end if it was started by airbrush (handled via release too)
    }
  }

  val glSurfaceView = remember {
    GLSurfaceView(context).apply {
      setEGLContextClientVersion(2)
      setEGLConfigChooser(8, 8, 8, 8, 16, 0)
      holder.setFormat(PixelFormat.TRANSLUCENT)
      setPreserveEGLContextOnPause(true)
      setRenderer(renderer)
      renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
    }
  }

  DisposableEffect(lifecycleOwner, glSurfaceView) {
    val obs = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> glSurfaceView.onResume()
        Lifecycle.Event.ON_PAUSE -> glSurfaceView.onPause()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
  }

  Box(modifier = modifier.fillMaxSize()) {
    // CameraX fallback passthrough layer behind transparent GLSurfaceView
    if (uiState.trackingMode == TrackingMode.CAMERA_ORBIT && uiState.cameraPermissionGranted) {
      CameraXPassthrough(modifier = Modifier.fillMaxSize())
      glSurfaceView.setZOrderMediaOverlay(true)
    } else {
      glSurfaceView.setZOrderMediaOverlay(false)
    }

    AndroidView(
        factory = {
          glSurfaceView.apply {
            layoutParams =
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
          }
        },
        modifier =
            Modifier.fillMaxSize()
                .testTag("spatial_gl_canvas")
                .pointerInput(Unit) {
                  awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    var isMultiTouch = false
                    var strokeStarted = false
                    var lastSinglePos = firstDown.position

                    val tool = currentState.activeTool
                    if (tool == InteractionTool.ERASER) {
                      val (origin, dir) = renderer.screenToRay(firstDown.position.x, firstDown.position.y)
                      viewModel.eraseAtRay(origin, dir)
                    }

                    do {
                      val event = awaitPointerEvent()
                      val pressedCount = event.changes.count { it.pressed }
                      if (pressedCount >= 2) {
                        if (strokeStarted) {
                          viewModel.endStroke()
                          strokeStarted = false
                        }
                        isMultiTouch = true
                        val pan = event.calculatePan()
                        val zoom = event.calculateZoom()
                        renderer.orbitYawDeg = (renderer.orbitYawDeg - pan.x * 0.25f)
                        renderer.orbitPitchDeg = (renderer.orbitPitchDeg + pan.y * 0.22f).coerceIn(-80f, 80f)
                        if (abs(zoom - 1f) > 0.002f) {
                          renderer.orbitDistance = (renderer.orbitDistance / zoom).coerceIn(0.45f, 6.0f)
                        }
                        event.changes.forEach { it.consume() }
                      } else if (pressedCount == 1 && !isMultiTouch) {
                        val change = event.changes.firstOrNull { it.pressed } ?: break
                        val pos = change.position
                        when (currentState.activeTool) {
                          InteractionTool.DRAW -> {
                            if (!strokeStarted) {
                              val startWorld =
                                  renderer.screenToWorldPoint(
                                      lastSinglePos.x,
                                      lastSinglePos.y,
                                      currentState.drawDepthMeters,
                                  )
                              viewModel.beginStroke(startWorld)
                              strokeStarted = true
                            }
                            val worldPt =
                                renderer.screenToWorldPoint(
                                    pos.x,
                                    pos.y,
                                    currentState.drawDepthMeters,
                                )
                            viewModel.appendStrokePoint(worldPt)
                          }
                          InteractionTool.ORBIT -> {
                            val dx = pos.x - lastSinglePos.x
                            val dy = pos.y - lastSinglePos.y
                            renderer.orbitYawDeg -= dx * 0.28f
                            renderer.orbitPitchDeg = (renderer.orbitPitchDeg + dy * 0.24f).coerceIn(-80f, 80f)
                          }
                          InteractionTool.ERASER -> {
                            val (origin, dir) = renderer.screenToRay(pos.x, pos.y)
                            viewModel.eraseAtRay(origin, dir)
                          }
                        }
                        lastSinglePos = pos
                        change.consume()
                      }
                    } while (event.changes.any { it.pressed })

                    if (strokeStarted) {
                      viewModel.endStroke()
                    }
                  }
                },
    )

    // Subtle spatial reticle when air-brushing or in AR modes
    if (uiState.isAirBrushing || uiState.trackingMode == TrackingMode.AR_CORE) {
      val reticleColor = Color(uiState.selectedColorArgb)
      Canvas(modifier = Modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radiusPx = if (uiState.isAirBrushing) 14.dp.toPx() else 9.dp.toPx()
        drawCircle(
            color = reticleColor.copy(alpha = if (uiState.isAirBrushing) 0.95f else 0.55f),
            radius = radiusPx,
            center = center,
            style = Stroke(width = 2.dp.toPx()),
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.85f),
            radius = 2.5.dp.toPx(),
            center = center,
        )
      }
    }
  }
}

@Composable
private fun CameraXPassthrough(modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val previewView = remember {
    PreviewView(context).apply {
      implementationMode = PreviewView.ImplementationMode.COMPATIBLE
      scaleType = PreviewView.ScaleType.FILL_CENTER
    }
  }

  DisposableEffect(lifecycleOwner) {
    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
    var cameraProvider: ProcessCameraProvider? = null
    val executor = ContextCompat.getMainExecutor(context)

    cameraProviderFuture.addListener(
        {
          runCatching {
            val provider = cameraProviderFuture.get()
            cameraProvider = provider
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            provider.unbindAll()
            provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
          }.onFailure { Log.w("CameraXPassthrough", "CameraX preview unavailable", it) }
        },
        executor,
    )

    onDispose {
      runCatching { cameraProvider?.unbindAll() }
    }
  }

  AndroidView(factory = { previewView }, modifier = modifier)
}
