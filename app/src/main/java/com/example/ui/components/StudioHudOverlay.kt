package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled._3dRotation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.BrushType
import com.example.model.InteractionTool
import com.example.model.MaterialFinish
import com.example.model.TrackingMode
import com.example.ui.theme.CoralVermilion
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.viewmodel.StudioUiState
import java.util.Locale

@Composable
fun StudioHudOverlay(
    uiState: StudioUiState,
    onOpenGallery: () -> Unit,
    onOpenSaveDialog: () -> Unit,
    onOpenExportSheet: () -> Unit,
    onOpenColorMaterialSheet: () -> Unit,
    onRequestCameraPermission: () -> Unit,
    onSwitchMode: (useArCamera: Boolean) -> Unit,
    onSelectBrush: (BrushType) -> Unit,
    onSelectMaterial: (MaterialFinish) -> Unit,
    onChangeBrushRadius: (Float) -> Unit,
    onChangeDrawDepth: (Float) -> Unit,
    onSelectTool: (InteractionTool) -> Unit,
    onAirBrushPressChanged: (Boolean) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClearCanvas: () -> Unit,
    onToggleMirror: () -> Unit,
    onToggleGrid: () -> Unit,
    onRecenter: () -> Unit,
    modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize()) {
    // 1. TOP FLOATING STUDIO BAR
    Row(
        modifier =
            Modifier.align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
      // Left: Gallery + Title Pill
      Surface(
          color = StudioSurface.copy(alpha = 0.88f),
          shape = RoundedCornerShape(22.dp),
          border = BorderStroke(1.dp, StudioBorder),
          modifier = Modifier.weight(1f, fill = false),
      ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 4.dp, end = 12.dp, top = 2.dp, bottom = 2.dp),
        ) {
          IconButton(
              onClick = onOpenGallery,
              modifier = Modifier.testTag("gallery_button"),
          ) {
            Icon(
                imageVector = Icons.Default.CollectionsBookmark,
                contentDescription = "Open Saved 3D Paintings",
                tint = ElectricCyan,
            )
          }
          Column(
              modifier =
                  Modifier.clickable(onClick = onOpenSaveDialog)
                      .padding(vertical = 4.dp, horizontal = 4.dp)
          ) {
            Text(
                text = uiState.paintingTitle,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = uiState.trackingMode.label,
                style = MaterialTheme.typography.labelSmall,
                color =
                    if (uiState.trackingMode == TrackingMode.STUDIO) {
                      SolarAmber
                    } else {
                      ElectricCyan
                    },
            )
          }
        }
      }

      Spacer(modifier = Modifier.width(8.dp))

      // Right: AR/Studio switcher + Save + Export 3D
      Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
            color = StudioSurface.copy(alpha = 0.88f),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, StudioBorder),
        ) {
          Row(modifier = Modifier.padding(3.dp)) {
            val isArActive = uiState.trackingMode != TrackingMode.STUDIO
            ModePillChip(
                label = "AR",
                icon = Icons.Default.ViewInAr,
                selected = isArActive,
                onClick = {
                  if (!uiState.cameraPermissionGranted) {
                    onRequestCameraPermission()
                  } else {
                    onSwitchMode(true)
                  }
                },
                modifier = Modifier.testTag("mode_ar_chip"),
            )
            ModePillChip(
                label = "3D",
                icon = Icons.Default._3dRotation,
                selected = !isArActive,
                onClick = { onSwitchMode(false) },
                modifier = Modifier.testTag("mode_studio_chip"),
            )
          }
        }

        FilledTonalIconButton(
            onClick = onOpenSaveDialog,
            colors =
                IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = StudioSurface.copy(alpha = 0.9f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            modifier = Modifier.testTag("save_button"),
        ) {
          Icon(
              imageVector = Icons.Default.Save,
              contentDescription = "Save 3D Painting",
          )
        }

        Button(
            onClick = onOpenExportSheet,
            enabled = uiState.strokes.isNotEmpty(),
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = CoralVermilion,
                    contentColor = Color.White,
                    disabledContainerColor = StudioSurfaceElevated.copy(alpha = 0.7f),
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.testTag("export_button").minimumInteractiveComponentSize(),
        ) {
          Icon(
              imageVector = Icons.Default.IosShare,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(text = "Export", style = MaterialTheme.typography.labelLarge)
        }
      }
    }

    // 2. RIGHT UTILITY & DEPTH RAIL
    Surface(
        color = StudioSurface.copy(alpha = 0.86f),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, StudioBorder),
        modifier =
            Modifier.align(Alignment.CenterEnd)
                .padding(end = 12.dp),
    ) {
      Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(2.dp),
          modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
      ) {
        IconButton(
            onClick = onUndo,
            enabled = uiState.strokes.isNotEmpty(),
            modifier = Modifier.testTag("undo_button"),
        ) {
          Icon(
              imageVector = Icons.AutoMirrored.Filled.Undo,
              contentDescription = "Undo Stroke",
          )
        }
        IconButton(
            onClick = onRedo,
            enabled = uiState.redoStack.isNotEmpty(),
            modifier = Modifier.testTag("redo_button"),
        ) {
          Icon(
              imageVector = Icons.AutoMirrored.Filled.Redo,
              contentDescription = "Redo Stroke",
          )
        }
        IconButton(
            onClick = onToggleMirror,
            modifier = Modifier.testTag("mirror_button"),
        ) {
          Icon(
              imageVector = Icons.Default.Flip,
              contentDescription = "Toggle X-Axis Mirror Symmetry",
              tint = if (uiState.mirrorSymmetryX) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
            onClick = onToggleGrid,
            modifier = Modifier.testTag("grid_button"),
        ) {
          Icon(
              imageVector = Icons.Default.GridOn,
              contentDescription = "Toggle Reference Grid",
              tint = if (uiState.showGrid) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
            onClick = onRecenter,
            modifier = Modifier.testTag("recenter_button"),
        ) {
          Icon(
              imageVector = Icons.Default.CenterFocusStrong,
              contentDescription = "Recenter 3D Camera",
          )
        }
        IconButton(
            onClick = onClearCanvas,
            enabled = uiState.strokes.isNotEmpty(),
            modifier = Modifier.testTag("clear_button"),
        ) {
          Icon(
              imageVector = Icons.Default.DeleteSweep,
              contentDescription = "Clear Canvas",
              tint = if (uiState.strokes.isNotEmpty()) CoralVermilion else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // 3. BOTTOM FLOATING SCULPTING DOCK
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
      // Telemetry + Air-Brush + Tool Switcher Row
      Row(
          modifier = Modifier.widthIn(max = 620.dp).fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
      ) {
        // Mesh Telemetry Pill
        Surface(
            color = StudioSurface.copy(alpha = 0.85f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, StudioBorder),
        ) {
          Text(
              text =
                  String.format(
                      Locale.US,
                      "%d strokes · %d tris",
                      uiState.exportStats.strokeCount,
                      uiState.exportStats.triangleCount,
                  ),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }

        // Hold-to-Air-Draw button when in AR or Camera mode
        AnimatedVisibility(
            visible = uiState.trackingMode != TrackingMode.STUDIO,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
          val interaction = remember { MutableInteractionSource() }
          val isPressed by interaction.collectIsPressedAsState()
          LaunchedEffect(isPressed) { onAirBrushPressChanged(isPressed) }
          Surface(
              color = if (isPressed) CoralVermilion else ElectricCyan.copy(alpha = 0.92f),
              shape = RoundedCornerShape(20.dp),
              modifier =
                  Modifier.testTag("air_draw_button")
                      .minimumInteractiveComponentSize()
                      .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                              onAirBrushPressChanged(true)
                              tryAwaitRelease()
                              onAirBrushPressChanged(false)
                            }
                        )
                      },
          ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
              Icon(
                  imageVector = Icons.Default.ViewInAr,
                  contentDescription = null,
                  tint = Color(0xFF0E1017),
                  modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                  text = if (uiState.isAirBrushing) "Painting..." else "Hold Air-Draw",
                  style = MaterialTheme.typography.labelLarge,
                  color = Color(0xFF0E1017),
              )
            }
          }
        }

        // Tool Switcher: Draw / Orbit / Erase
        Surface(
            color = StudioSurface.copy(alpha = 0.88f),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, StudioBorder),
        ) {
          Row(modifier = Modifier.padding(3.dp)) {
            ToolChip(
                icon = Icons.Default.Brush,
                label = "Draw",
                selected = uiState.activeTool == InteractionTool.DRAW,
                onClick = { onSelectTool(InteractionTool.DRAW) },
                modifier = Modifier.testTag("tool_draw"),
            )
            ToolChip(
                icon = Icons.Default._3dRotation,
                label = "Orbit",
                selected = uiState.activeTool == InteractionTool.ORBIT,
                onClick = { onSelectTool(InteractionTool.ORBIT) },
                modifier = Modifier.testTag("tool_orbit"),
            )
            ToolChip(
                icon = Icons.Default.AutoFixHigh,
                label = "Erase",
                selected = uiState.activeTool == InteractionTool.ERASER,
                onClick = { onSelectTool(InteractionTool.ERASER) },
                modifier = Modifier.testTag("tool_erase"),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // Main Brush & Color Dock
      Surface(
          color = StudioSurface.copy(alpha = 0.92f),
          shape = RoundedCornerShape(24.dp),
          border = BorderStroke(1.dp, StudioBorder),
          modifier = Modifier.widthIn(max = 620.dp).fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
          // Row 1: Color orb + Brush shapes + Finish pill
          Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.fillMaxWidth(),
          ) {
            // Color & Material Orb
            Box(
                modifier =
                    Modifier.size(44.dp)
                        .clip(CircleShape)
                        .background(Color(uiState.selectedColorArgb))
                        .border(2.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                        .clickable(onClick = onOpenColorMaterialSheet)
                        .testTag("color_picker_button"),
                contentAlignment = Alignment.Center,
            ) {
              // Subtle inner shine
            }

            // Brush Profile Chips
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              BrushType.entries.forEach { brush ->
                val selected = uiState.selectedBrush == brush
                Surface(
                    color =
                        if (selected) ElectricCyan.copy(alpha = 0.18f)
                        else StudioSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    border =
                        BorderStroke(
                            1.dp,
                            if (selected) ElectricCyan else StudioBorder,
                        ),
                    modifier =
                        Modifier.minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectBrush(brush) }
                            .testTag("brush_${brush.name.lowercase()}"),
                ) {
                  Text(
                      text = brush.label,
                      style = MaterialTheme.typography.labelLarge,
                      color =
                          if (selected) ElectricCyan
                          else MaterialTheme.colorScheme.onSurface,
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                  )
                }
              }
            }

            // Material finish quick cycle pill
            Surface(
                color = StudioSurfaceElevated,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, StudioBorder),
                modifier =
                    Modifier.minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                          val entries = MaterialFinish.entries
                          val next = entries[(uiState.selectedMaterial.ordinal + 1) % entries.size]
                          onSelectMaterial(next)
                        }
                        .testTag("material_cycle_button"),
            ) {
              Text(
                  text = uiState.selectedMaterial.label,
                  style = MaterialTheme.typography.labelMedium,
                  color = SolarAmber,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
              )
            }
          }

          Spacer(modifier = Modifier.height(6.dp))

          // Row 2: Size + Depth Sliders side-by-side
          Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
              Text(
                  text = String.format(Locale.US, "Size %.0fmm", uiState.brushRadiusMeters * 1000f),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(modifier = Modifier.width(6.dp))
              Slider(
                  value = uiState.brushRadiusMeters,
                  onValueChange = onChangeBrushRadius,
                  valueRange = 0.006f..0.055f,
                  colors =
                      SliderDefaults.colors(
                          thumbColor = ElectricCyan,
                          activeTrackColor = ElectricCyan,
                      ),
                  modifier = Modifier.weight(1f).height(28.dp).testTag("brush_size_slider"),
              )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
              Text(
                  text = String.format(Locale.US, "Depth %.1fm", uiState.drawDepthMeters),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(modifier = Modifier.width(6.dp))
              Slider(
                  value = uiState.drawDepthMeters,
                  onValueChange = onChangeDrawDepth,
                  valueRange = 0.4f..3.0f,
                  colors =
                      SliderDefaults.colors(
                          thumbColor = SolarAmber,
                          activeTrackColor = SolarAmber,
                      ),
                  modifier = Modifier.weight(1f).height(28.dp).testTag("draw_depth_slider"),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ModePillChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  Surface(
      color = if (selected) ElectricCyan else Color.Transparent,
      shape = RoundedCornerShape(16.dp),
      modifier =
          modifier
              .clip(RoundedCornerShape(16.dp))
              .clickable(onClick = onClick),
  ) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
      Icon(
          imageVector = icon,
          contentDescription = label,
          tint = if (selected) Color(0xFF0E1017) else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(16.dp),
      )
      Spacer(modifier = Modifier.width(4.dp))
      Text(
          text = label,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          color = if (selected) Color(0xFF0E1017) else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun ToolChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  Surface(
      color = if (selected) ElectricCyan.copy(alpha = 0.22f) else Color.Transparent,
      shape = RoundedCornerShape(14.dp),
      modifier =
          modifier
              .clip(RoundedCornerShape(14.dp))
              .clickable(onClick = onClick),
  ) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
    ) {
      Icon(
          imageVector = icon,
          contentDescription = label,
          tint = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(16.dp),
      )
      Spacer(modifier = Modifier.width(4.dp))
      Text(
          text = label,
          style = MaterialTheme.typography.labelSmall,
          color = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
