package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ar.ArSessionManager
import com.example.ar.SpatialGlRenderer
import com.example.model.ExportFormat
import com.example.ui.components.SpatialViewport
import com.example.ui.components.StudioHudOverlay
import com.example.ui.sheets.ColorMaterialSheet
import com.example.ui.sheets.ExportModelSheet
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.viewmodel.StudioViewModel

@Composable
fun StudioScreen(
    viewModel: StudioViewModel,
    onNavigateToGallery: () -> Unit,
) {
  val context = LocalContext.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  val renderer = remember { SpatialGlRenderer(context.applicationContext) }
  val arSessionManager = remember { ArSessionManager(context.applicationContext) }

  var showColorSheet by remember { mutableStateOf(false) }
  var showExportSheet by remember { mutableStateOf(false) }
  var showSaveDialog by remember { mutableStateOf(false) }
  var showCameraPromptBanner by remember { mutableStateOf(false) }

  var pendingExportFormat by remember { mutableStateOf(ExportFormat.GLB) }
  var pendingExportName by remember { mutableStateOf("spatial_sculpture") }

  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(uiState.statusMessage) {
    val msg = uiState.statusMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    viewModel.clearMessage()
  }

  val cameraPermissionLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        showCameraPromptBanner = false
        val availability = arSessionManager.checkAvailability()
        viewModel.onCameraPermissionChanged(granted, availability)
      }

  val createDocumentLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri != null) {
          viewModel.exportToUri(uri, pendingExportFormat, pendingExportName)
          showExportSheet = false
        }
      }

  LaunchedEffect(Unit) {
    val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    val availability = arSessionManager.checkAvailability()
    viewModel.onCameraPermissionChanged(granted, availability)
    if (!granted) {
      showCameraPromptBanner = true
    }
  }

  Box(modifier = Modifier.fillMaxSize()) {
    SpatialViewport(
        uiState = uiState,
        viewModel = viewModel,
        renderer = renderer,
        arSessionManager = arSessionManager,
        modifier = Modifier.fillMaxSize(),
    )

    StudioHudOverlay(
        uiState = uiState,
        onOpenGallery = onNavigateToGallery,
        onOpenSaveDialog = { showSaveDialog = true },
        onOpenExportSheet = { showExportSheet = true },
        onOpenColorMaterialSheet = { showColorSheet = true },
        onRequestCameraPermission = {
          cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        },
        onSwitchMode = { useAr -> viewModel.switchToStudioOrAr(useAr) },
        onSelectBrush = viewModel::setBrushType,
        onSelectMaterial = viewModel::setMaterialFinish,
        onChangeBrushRadius = viewModel::setBrushRadius,
        onChangeDrawDepth = viewModel::setDrawDepth,
        onSelectTool = viewModel::setActiveTool,
        onAirBrushPressChanged = viewModel::setAirBrushing,
        onUndo = viewModel::undo,
        onRedo = viewModel::redo,
        onClearCanvas = viewModel::clearCanvas,
        onToggleMirror = viewModel::toggleMirrorSymmetry,
        onToggleGrid = viewModel::toggleGrid,
        onRecenter = { renderer.recenterCamera() },
    )

    // Non-blocking AR Camera permission prompt card when camera isn't granted yet
    AnimatedVisibility(
        visible = showCameraPromptBanner && !uiState.cameraPermissionGranted,
        modifier =
            Modifier.align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 74.dp, start = 16.dp, end = 16.dp),
    ) {
      Surface(
          color = StudioSurface.copy(alpha = 0.95f),
          shape = RoundedCornerShape(20.dp),
          border = BorderStroke(1.dp, StudioBorder),
          modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.CameraAlt,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Camera Access for AR Drawing",
                style = MaterialTheme.typography.titleMedium,
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(
              text =
                  "Allow camera access to paint 3D strokes directly in your physical space, or keep sculpting in 3D Studio mode.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(12.dp))
          Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.End,
          ) {
            TextButton(
                onClick = { showCameraPromptBanner = false },
                modifier = Modifier.testTag("dismiss_camera_prompt"),
            ) {
              Text("Use 3D Studio")
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = ObsidianVoid,
                    ),
                modifier = Modifier.minimumInteractiveComponentSize().testTag("grant_camera_button"),
            ) {
              Text("Enable AR Camera")
            }
          }
        }
      }
    }

    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 68.dp),
    )
  }

  if (showColorSheet) {
    ColorMaterialSheet(
        currentColorArgb = uiState.selectedColorArgb,
        currentMaterial = uiState.selectedMaterial,
        onColorSelected = viewModel::setColorArgb,
        onMaterialSelected = viewModel::setMaterialFinish,
        onDismiss = { showColorSheet = false },
    )
  }

  if (showExportSheet) {
    ExportModelSheet(
        defaultTitle = uiState.paintingTitle,
        stats = uiState.exportStats,
        isExporting = uiState.isExporting,
        onSaveToDevice = { format, name ->
          pendingExportFormat = format
          pendingExportName = name
          createDocumentLauncher.launch("$name.${format.extension}")
        },
        onShareModel = { format, name ->
          viewModel.prepareShareUri(format, name) { uri, fmt ->
            val shareIntent =
                Intent(Intent.ACTION_SEND).apply {
                  type = fmt.mimeType
                  putExtra(Intent.EXTRA_STREAM, uri)
                  putExtra(Intent.EXTRA_SUBJECT, "$name.${fmt.extension}")
                  addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            context.startActivity(Intent.createChooser(shareIntent, "Share 3D Model"))
            showExportSheet = false
          }
        },
        onDismiss = { showExportSheet = false },
    )
  }

  if (showSaveDialog) {
    var titleDraft by remember(uiState.paintingTitle) { mutableStateOf(uiState.paintingTitle) }
    AlertDialog(
        onDismissRequest = { showSaveDialog = false },
        containerColor = StudioSurface,
        title = { Text("Save 3D Painting") },
        text = {
          OutlinedTextField(
              value = titleDraft,
              onValueChange = { titleDraft = it },
              label = { Text("Painting Title") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("save_title_input"),
          )
        },
        confirmButton = {
          Button(
              onClick = {
                viewModel.savePainting(titleDraft)
                showSaveDialog = false
              },
              colors =
                  ButtonDefaults.buttonColors(
                      containerColor = ElectricCyan,
                      contentColor = ObsidianVoid,
                  ),
              modifier = Modifier.testTag("confirm_save_button"),
          ) {
            Text("Save")
          }
        },
        dismissButton = {
          TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
        },
    )
  }
}
