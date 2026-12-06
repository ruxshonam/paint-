package com.example.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.MaterialFinish
import com.example.ui.theme.ArtistPaletteSwatches
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ColorMaterialSheet(
    currentColorArgb: Int,
    currentMaterial: MaterialFinish,
    onColorSelected: (Int) -> Unit,
    onMaterialSelected: (MaterialFinish) -> Unit,
    onDismiss: () -> Unit,
) {
  val hsv = remember(currentColorArgb) {
    FloatArray(3).also { android.graphics.Color.colorToHSV(currentColorArgb, it) }
  }
  var hue by remember(currentColorArgb) { mutableFloatStateOf(hsv[0]) }
  var sat by remember(currentColorArgb) { mutableFloatStateOf(hsv[1]) }
  var value by remember(currentColorArgb) { mutableFloatStateOf(hsv[2]) }

  ModalBottomSheet(
      onDismissRequest = onDismiss,
      containerColor = StudioSurface,
      contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
      Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
            text = "Pigment & Material Shader",
            style = MaterialTheme.typography.titleLarge,
        )
        Box(
            modifier =
                Modifier.size(36.dp)
                    .clip(CircleShape)
                    .background(Color(currentColorArgb))
                    .border(2.dp, Color.White, CircleShape),
        )
      }

      Spacer(modifier = Modifier.height(16.dp))

      Text(
          text = "Curated Palette",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(10.dp))

      FlowRow(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        ArtistPaletteSwatches.forEachIndexed { idx, argb ->
          val selected = argb == currentColorArgb
          Box(
              modifier =
                  Modifier.size(44.dp)
                      .clip(CircleShape)
                      .background(Color(argb))
                      .border(
                          width = if (selected) 3.dp else 1.dp,
                          color = if (selected) Color.White else StudioBorder,
                          shape = CircleShape,
                      )
                      .clickable { onColorSelected(argb) }
                      .testTag("color_swatch_$idx"),
          )
        }
      }

      Spacer(modifier = Modifier.height(18.dp))

      Text(
          text = "Custom HSV Mix",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(6.dp))

      HsvSliderRow(
          label = "Hue",
          value = hue,
          valueRange = 0f..360f,
          onValueChange = {
            hue = it
            onColorSelected(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value)))
          },
      )
      HsvSliderRow(
          label = "Saturation",
          value = sat,
          valueRange = 0f..1f,
          onValueChange = {
            sat = it
            onColorSelected(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value)))
          },
      )
      HsvSliderRow(
          label = "Brightness",
          value = value,
          valueRange = 0.1f..1f,
          onValueChange = {
            value = it
            onColorSelected(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value)))
          },
      )

      Spacer(modifier = Modifier.height(16.dp))

      Text(
          text = "Export Surface Finish (PBR)",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(10.dp))

      Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        MaterialFinish.entries.forEach { finish ->
          val selected = finish == currentMaterial
          Surface(
              color = if (selected) ElectricCyan.copy(alpha = 0.2f) else StudioSurfaceElevated,
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.dp, if (selected) ElectricCyan else StudioBorder),
              modifier =
                  Modifier.weight(1f)
                      .minimumInteractiveComponentSize()
                      .clip(RoundedCornerShape(14.dp))
                      .clickable { onMaterialSelected(finish) }
                      .testTag("material_option_${finish.name.lowercase()}"),
          ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(vertical = 12.dp),
            ) {
              Text(
                  text = finish.label,
                  style = MaterialTheme.typography.labelLarge,
                  color = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(20.dp))
    }
  }
}

@Composable
private fun HsvSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
  Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth(),
  ) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(width = 84.dp, height = 20.dp),
    )
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        colors =
            SliderDefaults.colors(
                thumbColor = ElectricCyan,
                activeTrackColor = ElectricCyan,
            ),
        modifier = Modifier.weight(1f),
    )
  }
}
