package com.example.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.export.ModelExporter
import com.example.model.BrushStroke
import com.example.model.ExportFormat
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class PaintingRepository(
    private val context: Context,
    private val dao: PaintingDao,
) {
  private val paintingsDir = File(context.filesDir, "paintings").apply { mkdirs() }
  private val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }

  val allPaintings: Flow<List<PaintingEntity>> = dao.observeAllPaintings()

  suspend fun savePainting(
      existingId: String?,
      title: String,
      strokes: List<BrushStroke>,
  ): PaintingEntity =
      withContext(Dispatchers.IO) {
        val id = existingId ?: UUID.randomUUID().toString()
        val existing = existingId?.let { dao.getPaintingById(it) }
        val now = System.currentTimeMillis()
        val stats = ModelExporter.computeStats(strokes)
        val accent = strokes.lastOrNull()?.colorArgb ?: 0xFF2EE6D6.toInt()

        val sceneFile = File(paintingsDir, "$id.spatial.json")
        sceneFile.writeText(PaintingSerializer.toJsonString(strokes))

        val entity =
            PaintingEntity(
                id = id,
                title = title.trim().ifBlank { "Untitled 3D Sculpture" },
                strokeCount = stats.strokeCount,
                vertexCount = stats.vertexCount,
                triangleCount = stats.triangleCount,
                accentColorArgb = accent,
                updatedAt = now,
                createdAt = existing?.createdAt ?: now,
            )
        dao.upsertPainting(entity)
        entity
      }

  suspend fun loadPaintingStrokes(id: String): List<BrushStroke> =
      withContext(Dispatchers.IO) {
        val sceneFile = File(paintingsDir, "$id.spatial.json")
        if (!sceneFile.exists()) return@withContext emptyList()
        PaintingSerializer.fromJsonString(sceneFile.readText())
      }

  suspend fun deletePainting(id: String) =
      withContext(Dispatchers.IO) {
        File(paintingsDir, "$id.spatial.json").delete()
        dao.deletePaintingById(id)
      }

  suspend fun exportToUri(
      uri: Uri,
      strokes: List<BrushStroke>,
      format: ExportFormat,
      modelName: String,
  ) =
      withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
          writeModelToStream(strokes, format, modelName, out)
        } ?: error("Unable to open output stream for export.")
      }

  suspend fun prepareShareUri(
      strokes: List<BrushStroke>,
      format: ExportFormat,
      modelName: String,
  ): Uri =
      withContext(Dispatchers.IO) {
        val safeName = modelName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "spatial_model" }
        val file = File(exportsDir, "$safeName.${format.extension}")
        file.outputStream().use { out -> writeModelToStream(strokes, format, safeName, out) }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
      }

  private fun writeModelToStream(
      strokes: List<BrushStroke>,
      format: ExportFormat,
      modelName: String,
      out: java.io.OutputStream,
  ) {
    when (format) {
      ExportFormat.GLB -> ModelExporter.exportGlb(strokes, out)
      ExportFormat.OBJ_BUNDLE -> ModelExporter.exportObjZip(strokes, modelName, out)
      ExportFormat.OBJ_SINGLE -> ModelExporter.exportObj(strokes, out)
      ExportFormat.PLY -> ModelExporter.exportPly(strokes, out)
    }
  }
}
