package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ar.ArAvailability
import com.example.data.PaintingEntity
import com.example.data.PaintingRepository
import com.example.data.SpatialDatabase
import com.example.engine.StrokeMeshGenerator
import com.example.export.ModelExporter
import com.example.model.BrushStroke
import com.example.model.BrushType
import com.example.model.ExportFormat
import com.example.model.ExportStats
import com.example.model.InteractionTool
import com.example.model.MaterialFinish
import com.example.model.StrokePoint
import com.example.model.TrackingMode
import com.example.model.Vec3
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class StudioUiState(
    val currentPaintingId: String? = null,
    val paintingTitle: String = "Untitled Sculpture",
    val hasUnsavedChanges: Boolean = false,
    val strokes: List<BrushStroke> = emptyList(),
    val redoStack: List<BrushStroke> = emptyList(),
    val activeStroke: BrushStroke? = null,
    val selectedBrush: BrushType = BrushType.TUBE,
    val selectedMaterial: MaterialFinish = MaterialFinish.MATTE,
    val selectedColorArgb: Int = 0xFF2EE6D6.toInt(),
    val brushRadiusMeters: Float = 0.018f,
    val drawDepthMeters: Float = 1.15f,
    val mirrorSymmetryX: Boolean = false,
    val showGrid: Boolean = true,
    val activeTool: InteractionTool = InteractionTool.DRAW,
    val trackingMode: TrackingMode = TrackingMode.STUDIO,
    val arAvailability: ArAvailability = ArAvailability.CHECKING,
    val cameraPermissionGranted: Boolean = false,
    val isAirBrushing: Boolean = false,
    val exportStats: ExportStats = ExportStats(0, 0, 0, Vec3.ZERO),
    val isExporting: Boolean = false,
    val statusMessage: String? = null,
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

  private val repository: PaintingRepository =
      PaintingRepository(
          context = application.applicationContext,
          dao = SpatialDatabase.getInstance(application).paintingDao(),
      )

  private val _uiState = MutableStateFlow(StudioUiState())
  val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

  val savedPaintings: StateFlow<List<PaintingEntity>> =
      repository.allPaintings.stateIn(
          scope = viewModelScope,
          started = SharingStarted.WhileSubscribed(5000),
          initialValue = emptyList(),
      )

  private val activePoints = mutableListOf<StrokePoint>()
  private var currentStrokeId: String = ""

  fun onCameraPermissionChanged(granted: Boolean, arAvailability: ArAvailability) {
    _uiState.update { state ->
      val nextMode =
          when {
            !granted -> TrackingMode.STUDIO
            arAvailability == ArAvailability.READY -> TrackingMode.AR_CORE
            else -> TrackingMode.CAMERA_ORBIT
          }
      state.copy(
          cameraPermissionGranted = granted,
          arAvailability = arAvailability,
          trackingMode = nextMode,
      )
    }
  }

  fun setArAvailability(availability: ArAvailability) {
    _uiState.update { state ->
      val nextMode =
          when {
            !state.cameraPermissionGranted -> TrackingMode.STUDIO
            availability == ArAvailability.READY && state.trackingMode != TrackingMode.STUDIO ->
                TrackingMode.AR_CORE
            availability != ArAvailability.READY && state.trackingMode == TrackingMode.AR_CORE ->
                TrackingMode.CAMERA_ORBIT
            else -> state.trackingMode
          }
      state.copy(arAvailability = availability, trackingMode = nextMode)
    }
  }

  fun switchToStudioOrAr(useArCamera: Boolean) {
    _uiState.update { state ->
      val nextMode =
          if (!useArCamera) {
            TrackingMode.STUDIO
          } else if (state.arAvailability == ArAvailability.READY) {
            TrackingMode.AR_CORE
          } else {
            TrackingMode.CAMERA_ORBIT
          }
      state.copy(trackingMode = nextMode)
    }
  }

  fun setBrushType(brushType: BrushType) {
    _uiState.update { it.copy(selectedBrush = brushType, activeTool = InteractionTool.DRAW) }
  }

  fun setMaterialFinish(finish: MaterialFinish) {
    _uiState.update { it.copy(selectedMaterial = finish) }
  }

  fun setColorArgb(argb: Int) {
    _uiState.update { it.copy(selectedColorArgb = argb) }
  }

  fun setBrushRadius(radiusMeters: Float) {
    _uiState.update { it.copy(brushRadiusMeters = radiusMeters.coerceIn(0.006f, 0.06f)) }
  }

  fun setDrawDepth(depthMeters: Float) {
    _uiState.update { it.copy(drawDepthMeters = depthMeters.coerceIn(0.4f, 3.0f)) }
  }

  fun setActiveTool(tool: InteractionTool) {
    _uiState.update { it.copy(activeTool = tool, isAirBrushing = false) }
  }

  fun toggleMirrorSymmetry() {
    _uiState.update { it.copy(mirrorSymmetryX = !it.mirrorSymmetryX) }
  }

  fun toggleGrid() {
    _uiState.update { it.copy(showGrid = !it.showGrid) }
  }

  fun setAirBrushing(active: Boolean) {
    _uiState.update { it.copy(isAirBrushing = active) }
  }

  fun beginStroke(worldPos: Vec3) {
    val state = _uiState.value
    activePoints.clear()
    activePoints.add(StrokePoint(worldPos, 1f))
    currentStrokeId = UUID.randomUUID().toString()
    val preview =
        BrushStroke(
            id = currentStrokeId,
            points = activePoints.toList(),
            colorArgb = state.selectedColorArgb,
            radiusMeters = state.brushRadiusMeters,
            brushType = state.selectedBrush,
            materialFinish = state.selectedMaterial,
        )
    _uiState.update { it.copy(activeStroke = preview) }
  }

  fun appendStrokePoint(worldPos: Vec3) {
    if (activePoints.isEmpty()) {
      beginStroke(worldPos)
      return
    }
    val last = activePoints.last().position
    if (last.distanceTo(worldPos) < 0.01f) return
    activePoints.add(StrokePoint(worldPos, 1f))
    val current = _uiState.value.activeStroke ?: return
    _uiState.update { it.copy(activeStroke = current.copy(points = activePoints.toList())) }
  }

  fun endStroke() {
    val current = _uiState.value.activeStroke
    activePoints.clear()
    if (current == null || current.points.isEmpty()) {
      _uiState.update { it.copy(activeStroke = null) }
      return
    }

    val added = mutableListOf(current)
    if (_uiState.value.mirrorSymmetryX) {
      val mirroredPoints =
          current.points.map { pt ->
            pt.copy(position = Vec3(-pt.position.x, pt.position.y, pt.position.z))
          }
      added.add(
          current.copy(
              id = UUID.randomUUID().toString(),
              points = mirroredPoints,
          )
      )
    }

    val updatedStrokes = _uiState.value.strokes + added
    _uiState.update {
      it.copy(
          strokes = updatedStrokes,
          redoStack = emptyList(),
          activeStroke = null,
          hasUnsavedChanges = true,
      )
    }
    recomputeStatsAsync(updatedStrokes)
  }

  fun eraseAtRay(rayOrigin: Vec3, rayDir: Vec3) {
    val strokes = _uiState.value.strokes
    if (strokes.isEmpty()) return

    var closestIdx = -1
    var closestDist = Float.POSITIVE_INFINITY
    strokes.forEachIndexed { index, stroke ->
      val hit = StrokeMeshGenerator.rayHitDistance(rayOrigin, rayDir, stroke)
      if (hit != null && hit < closestDist) {
        closestDist = hit
        closestIdx = index
      }
    }
    if (closestIdx >= 0) {
      val removed = strokes[closestIdx]
      val next = strokes.toMutableList().apply { removeAt(closestIdx) }
      _uiState.update {
        it.copy(
            strokes = next,
            redoStack = it.redoStack + removed,
            hasUnsavedChanges = true,
        )
      }
      recomputeStatsAsync(next)
    }
  }

  fun undo() {
    val state = _uiState.value
    if (state.strokes.isEmpty()) return
    val last = state.strokes.last()
    val next = state.strokes.dropLast(1)
    _uiState.update {
      it.copy(
          strokes = next,
          redoStack = it.redoStack + last,
          hasUnsavedChanges = true,
      )
    }
    recomputeStatsAsync(next)
  }

  fun redo() {
    val state = _uiState.value
    if (state.redoStack.isEmpty()) return
    val restored = state.redoStack.last()
    val next = state.strokes + restored
    _uiState.update {
      it.copy(
          strokes = next,
          redoStack = it.redoStack.dropLast(1),
          hasUnsavedChanges = true,
      )
    }
    recomputeStatsAsync(next)
  }

  fun clearCanvas() {
    _uiState.update {
      it.copy(
          strokes = emptyList(),
          redoStack = emptyList(),
          activeStroke = null,
          exportStats = ExportStats(0, 0, 0, Vec3.ZERO),
          hasUnsavedChanges = false,
      )
    }
  }

  fun startNewPainting() {
    _uiState.update {
      it.copy(
          currentPaintingId = null,
          paintingTitle = "Untitled Sculpture",
          hasUnsavedChanges = false,
          strokes = emptyList(),
          redoStack = emptyList(),
          activeStroke = null,
          exportStats = ExportStats(0, 0, 0, Vec3.ZERO),
      )
    }
  }

  fun savePainting(title: String) {
    val strokes = _uiState.value.strokes
    if (strokes.isEmpty()) {
      showMessage("Draw at least one stroke before saving.")
      return
    }
    viewModelScope.launch {
      val saved = repository.savePainting(_uiState.value.currentPaintingId, title, strokes)
      _uiState.update {
        it.copy(
            currentPaintingId = saved.id,
            paintingTitle = saved.title,
            hasUnsavedChanges = false,
            statusMessage = "Saved \"${saved.title}\"",
        )
      }
    }
  }

  fun loadPainting(entity: PaintingEntity) {
    viewModelScope.launch {
      val loaded = repository.loadPaintingStrokes(entity.id)
      _uiState.update {
        it.copy(
            currentPaintingId = entity.id,
            paintingTitle = entity.title,
            strokes = loaded,
            redoStack = emptyList(),
            activeStroke = null,
            hasUnsavedChanges = false,
            statusMessage = "Loaded \"${entity.title}\"",
        )
      }
      recomputeStatsAsync(loaded)
    }
  }

  fun deletePainting(id: String) {
    viewModelScope.launch {
      repository.deletePainting(id)
      if (_uiState.value.currentPaintingId == id) {
        _uiState.update { it.copy(currentPaintingId = null) }
      }
      showMessage("Painting deleted")
    }
  }

  fun exportToUri(uri: Uri, format: ExportFormat, modelName: String) {
    val strokes = _uiState.value.strokes
    if (strokes.isEmpty()) return
    viewModelScope.launch {
      _uiState.update { it.copy(isExporting = true) }
      runCatching { repository.exportToUri(uri, strokes, format, modelName) }
          .onSuccess {
            _uiState.update {
              it.copy(
                  isExporting = false,
                  statusMessage = "Exported $modelName.${format.extension}",
              )
            }
          }
          .onFailure { err ->
            _uiState.update {
              it.copy(
                  isExporting = false,
                  statusMessage = "Export failed: ${err.localizedMessage ?: "Unknown error"}",
              )
            }
          }
    }
  }

  fun prepareShareUri(
      format: ExportFormat,
      modelName: String,
      onReady: (Uri, ExportFormat) -> Unit,
  ) {
    val strokes = _uiState.value.strokes
    if (strokes.isEmpty()) return
    viewModelScope.launch {
      _uiState.update { it.copy(isExporting = true) }
      runCatching { repository.prepareShareUri(strokes, format, modelName) }
          .onSuccess { uri ->
            _uiState.update { it.copy(isExporting = false) }
            onReady(uri, format)
          }
          .onFailure { err ->
            _uiState.update {
              it.copy(
                  isExporting = false,
                  statusMessage = "Share failed: ${err.localizedMessage ?: "Unknown error"}",
              )
            }
          }
    }
  }

  fun clearMessage() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  private fun showMessage(msg: String) {
    _uiState.update { it.copy(statusMessage = msg) }
  }

  private fun recomputeStatsAsync(strokes: List<BrushStroke>) {
    viewModelScope.launch {
      val stats = withContext(Dispatchers.Default) { ModelExporter.computeStats(strokes) }
      _uiState.update { it.copy(exportStats = stats) }
    }
  }
}
