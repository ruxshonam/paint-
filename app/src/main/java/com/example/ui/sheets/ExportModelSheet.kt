package com.example.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ExportFormat
import com.example.model.ExportStats
import com.example.ui.theme.CoralVermilion
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportModelSheet(
    defaultTitle: String,
    stats: ExportStats,
    isExporting: Boolean,
    onSaveToDevice: (ExportFormat, String) -> Unit,
    onShareModel: (ExportFormat, String) -> Unit,
    onDismiss: () -> Unit,
) {
  var selectedFormat by remember { mutableStateOf(ExportFormat.GLB) }
  var fileName by remember(defaultTitle) {
    mutableStateOf(
        defaultTitle
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "spatial_sculpture" }
    )
  }

  ModalBottomSheet(
      onDismissRequest = onDismiss,
      containerColor = StudioSurface,
      contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("export_sheet"),
    ) {
      Text(
          text = "Export 3D Model",
          style = MaterialTheme.typography.titleLarge,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
          text = "Ready for Blender, Maya, Cinema 4D, ZBrush, Spline, Unity & Unreal",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Spacer(modifier = Modifier.height(14.dp))

      // Mesh Telemetry Summary Card
      Surface(
          color = StudioSurfaceElevated,
          shape = RoundedCornerShape(16.dp),
          border = BorderStroke(1.dp, StudioBorder),
          modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          MetricColumn("STROKES", "${stats.strokeCount}")
          MetricColumn("VERTICES", "${stats.vertexCount}")
          MetricColumn("TRIANGLES", "${stats.triangleCount}")
          MetricColumn(
              "SIZE (CM)",
              String.format(
                  Locale.US,
                  "%.0f×%.0f×%.0f",
                  stats.boundsSizeMeters.x * 100f,
                  stats.boundsSizeMeters.y * 100f,
                  stats.boundsSizeMeters.z * 100f,
              ),
          )
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      OutlinedTextField(
          value = fileName,
          onValueChange = { fileName = it },
          label = { Text("Model File Name") },
          suffix = { Text(".${selectedFormat.extension}") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("export_filename_input"),
      )

      Spacer(modifier = Modifier.height(14.dp))

      Text(
          text = "3D Format",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(8.dp))

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ExportFormat.entries.forEach { format ->
          val selected = format == selectedFormat
          Surface(
              color = if (selected) ElectricCyan.copy(alpha = 0.14f) else StudioSurfaceElevated,
              shape = RoundedCornerShape(16.dp),
              border = BorderStroke(1.dp, if (selected) ElectricCyan else StudioBorder),
              modifier =
                  Modifier.fillMaxWidth()
                      .clip(RoundedCornerShape(16.dp))
                      .clickable { selectedFormat = format }
                      .testTag("export_format_${format.name.lowercase()}"),
          ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(14.dp),
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = format.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = format.compatibilityNote,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              if (selected) {
                Spacer(modifier = Modifier.width(10.dp))
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Selected Format",
                    tint = ElectricCyan,
                )
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(18.dp))

      Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
            onClick = { onShareModel(selectedFormat, fileName.ifBlank { "spatial_sculpture" }) },
            enabled = !isExporting,
            shape = RoundedCornerShape(16.dp),
            modifier =
                Modifier.weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("export_share_button"),
        ) {
          Icon(
              imageVector = Icons.Default.Share,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("Share")
        }

        Button(
            onClick = { onSaveToDevice(selectedFormat, fileName.ifBlank { "spatial_sculpture" }) },
            enabled = !isExporting,
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = CoralVermilion,
                    contentColor = Color.White,
                ),
            shape = RoundedCornerShape(16.dp),
            modifier =
                Modifier.weight(1.3f)
                    .minimumInteractiveComponentSize()
                    .testTag("export_save_device_button"),
        ) {
          if (isExporting) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp),
            )
          } else {
            Icon(
                imageVector = Icons.Default.Download,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
          }
          Spacer(modifier = Modifier.width(8.dp))
          Text("Save to Device")
        }
      }

      Spacer(modifier = Modifier.height(18.dp))
    }
  }
}

@Composable
private fun MetricColumn(label: String, value: String) {
  Column(horizontalAlignment = Alignment.Start) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
        text = value,
        style = MaterialTheme.typography.labelLarge,
        color = ElectricCyan,
    )
  }
}
