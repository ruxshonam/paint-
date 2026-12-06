package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.SpatialBrushTheme
import com.example.viewmodel.StudioViewModel

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    setContent {
      SpatialBrushTheme {
        val navController = rememberNavController()
        val studioViewModel: StudioViewModel = viewModel()
        val savedPaintings by studioViewModel.savedPaintings.collectAsStateWithLifecycle()

        NavHost(navController = navController, startDestination = ROUTE_STUDIO) {
          composable(ROUTE_STUDIO) {
            StudioScreen(
                viewModel = studioViewModel,
                onNavigateToGallery = { navController.navigate(ROUTE_GALLERY) },
            )
          }
          composable(ROUTE_GALLERY) {
            GalleryScreen(
                paintings = savedPaintings,
                onBack = { navController.popBackStack() },
                onCreateNew = {
                  studioViewModel.startNewPainting()
                  navController.popBackStack()
                },
                onOpenPainting = { entity ->
                  studioViewModel.loadPainting(entity)
                  navController.popBackStack()
                },
                onDeletePainting = { entity ->
                  studioViewModel.deletePainting(entity.id)
                },
            )
          }
        }
      }
    }
  }

  companion object {
    const val ROUTE_STUDIO = "studio"
    const val ROUTE_GALLERY = "gallery"
  }
}
