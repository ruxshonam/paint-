package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.PaintingEntity
import com.example.ui.theme.CoralVermilion
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    paintings: List<PaintingEntity>,
    onBack: () -> Unit,
    onCreateNew: () -> Unit,
    onOpenPainting: (PaintingEntity) -> Unit,
    onDeletePainting: (PaintingEntity) -> Unit,
) {
  Scaffold(
      containerColor = ObsidianVoid,
      topBar = {
        TopAppBar(
            title = {
              Text(
                  text = "Saved 3D Paintings",
                  style = MaterialTheme.typography.titleLarge,
              )
            },
            navigationIcon = {
              IconButton(
                  onClick = onBack,
                  modifier = Modifier.testTag("gallery_back_button"),
              ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to Canvas",
                )
              }
            },
            colors =
                TopAppBarDefaults.topAppBarColors(
                    containerColor = ObsidianVoid,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            modifier = Modifier.statusBarsPadding(),
        )
      },
      floatingActionButton = {
        FloatingActionButton(
            onClick = onCreateNew,
            containerColor = ElectricCyan,
            contentColor = ObsidianVoid,
            modifier = Modifier.navigationBarsPadding().testTag("gallery_new_fab"),
        ) {
          Icon(
              imageVector = Icons.Default.Add,
              contentDescription = "New 3D Painting",
          )
        }
      },
      modifier = Modifier.fillMaxSize().testTag("gallery_screen"),
  ) { innerPadding ->
    if (paintings.isEmpty()) {
      Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.fillMaxSize().padding(innerPadding).padding(32.dp),
      ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
          Surface(
              color = StudioSurfaceElevated,
              shape = CircleShape,
              border = BorderStroke(1.dp, StudioBorder),
              modifier = Modifier.size(84.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                  imageVector = Icons.Default.ViewInAr,
                  contentDescription = null,
                  tint = ElectricCyan,
                  modifier = Modifier.size(40.dp),
              )
            }
          }
          Spacer(modifier = Modifier.height(20.dp))
          Text(
              text = "Your 3D Canvas Awaits",
              style = MaterialTheme.typography.headlineMedium,
              textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
              text =
                  "Sculpt strokes in AR space or 3D Studio, then save or export as GLB, OBJ, or PLY for Blender, Maya, or Spline.",
              style = MaterialTheme.typography.bodyLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(24.dp))
          Button(
              onClick = onCreateNew,
              colors =
                  ButtonDefaults.buttonColors(
                      containerColor = ElectricCyan,
                      contentColor = ObsidianVoid,
                  ),
              shape = RoundedCornerShape(18.dp),
              modifier = Modifier.minimumInteractiveComponentSize().testTag("gallery_new_button"),
          ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("New 3D Painting", style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    } else {
      LazyVerticalGrid(
          columns = GridCells.Adaptive(minSize = 180.dp),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.fillMaxSize().padding(innerPadding).navigationBarsPadding(),
      ) {
        items(paintings, key = { it.id }) { item ->
          PaintingCard(
              painting = item,
              onOpen = { onOpenPainting(item) },
              onDelete = { onDeletePainting(item) },
          )
        }
      }
    }
  }
}

@Composable
private fun PaintingCard(
    painting: PaintingEntity,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
  val accent = Color(painting.accentColorArgb)
  Card(
      colors = CardDefaults.cardColors(containerColor = StudioSurface),
      shape = RoundedCornerShape(20.dp),
      border = BorderStroke(1.dp, StudioBorder),
      modifier =
          Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(20.dp))
              .clickable(onClick = onOpen)
              .testTag("painting_card_${painting.id}"),
  ) {
    Column {
      // Sculptural gradient preview header
      Box(
          modifier =
              Modifier.fillMaxWidth()
                  .height(104.dp)
                  .background(
                      Brush.radialGradient(
                          colors = listOf(accent.copy(alpha = 0.42f), StudioSurfaceElevated),
                      )
                  ),
          contentAlignment = Alignment.Center,
      ) {
        Box(
            modifier =
                Modifier.size(46.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.85f)),
            contentAlignment = Alignment.Center,
        ) {
          Icon(
              imageVector = Icons.Default.ViewInAr,
              contentDescription = null,
              tint = ObsidianVoid,
              modifier = Modifier.size(24.dp),
          )
        }
      }

      Column(modifier = Modifier.padding(14.dp)) {
        Text(
            text = painting.title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${painting.strokeCount} strokes · ${painting.triangleCount} tris",
            style = MaterialTheme.typography.labelMedium,
            color = ElectricCyan,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
              text = DateFormat.getDateInstance(DateFormat.SHORT).format(Date(painting.updatedAt)),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          IconButton(
              onClick = onDelete,
              modifier = Modifier.testTag("delete_painting_${painting.id}"),
          ) {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = "Delete Painting",
                tint = CoralVermilion,
            )
          }
        }
      }
    }
  }
}
