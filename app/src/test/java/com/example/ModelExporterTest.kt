package com.example

import com.example.data.PaintingSerializer
import com.example.engine.StrokeMeshGenerator
import com.example.export.ModelExporter
import com.example.model.BrushStroke
import com.example.model.BrushType
import com.example.model.MaterialFinish
import com.example.model.StrokePoint
import com.example.model.Vec3
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelExporterTest {

  private fun sampleStrokes(): List<BrushStroke> =
      BrushType.entries.mapIndexed { idx, brushType ->
        BrushStroke(
            id = "stroke_$idx",
            points =
                listOf(
                    StrokePoint(Vec3(0f, idx * 0.1f, 0f)),
                    StrokePoint(Vec3(0.15f, idx * 0.1f + 0.05f, 0.1f)),
                    StrokePoint(Vec3(0.30f, idx * 0.1f + 0.12f, -0.05f)),
                    StrokePoint(Vec3(0.45f, idx * 0.1f, 0.08f)),
                ),
            colorArgb = 0xFF2EE6D6.toInt(),
            radiusMeters = 0.02f,
            brushType = brushType,
            materialFinish = MaterialFinish.entries[idx % MaterialFinish.entries.size],
        )
      }

  @Test
  fun `all brush types generate non-empty valid indexed meshes`() {
    for (stroke in sampleStrokes()) {
      val mesh = StrokeMeshGenerator.generate(stroke)
      assertTrue("Vertices empty for ${stroke.brushType}", mesh.vertexCount > 0)
      assertTrue("Triangles empty for ${stroke.brushType}", mesh.triangleCount > 0)
      assertEquals(mesh.vertexCount * 3, mesh.positions.size)
      assertEquals(mesh.vertexCount * 3, mesh.normals.size)
      assertEquals(mesh.vertexCount * 4, mesh.colors.size)
      assertTrue(mesh.indices.all { it in 0 until mesh.vertexCount })
    }
  }

  @Test
  fun `exportGlb writes valid glTF 2 binary container`() {
    val out = ByteArrayOutputStream()
    ModelExporter.exportGlb(sampleStrokes(), out)
    val bytes = out.toByteArray()

    assertTrue(bytes.size > 20)
    val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    assertEquals(0x46546C67, bb.getInt()) // "glTF"
    assertEquals(2, bb.getInt()) // version 2
    assertEquals(bytes.size, bb.getInt()) // totalLength

    val jsonLen = bb.getInt()
    assertEquals(0x4E4F534A, bb.getInt()) // "JSON"
    assertEquals(0, jsonLen % 4)
  }

  @Test
  fun `exportObjZip contains both obj and mtl entries`() {
    val out = ByteArrayOutputStream()
    ModelExporter.exportObjZip(sampleStrokes(), "my_sculpture", out)

    val entries = mutableMapOf<String, String>()
    ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zip ->
      var entry = zip.nextEntry
      while (entry != null) {
        entries[entry.name] = zip.readBytes().decodeToString()
        entry = zip.nextEntry
      }
    }

    assertTrue(entries.containsKey("my_sculpture.obj"))
    assertTrue(entries.containsKey("my_sculpture.mtl"))
    val objText = entries.getValue("my_sculpture.obj")
    assertTrue(objText.contains("mtllib my_sculpture.mtl"))
    assertTrue(objText.contains("\nv "))
    assertTrue(objText.contains("\nvn "))
    assertTrue(objText.contains("\nf "))
  }

  @Test
  fun `exportPly writes valid header and matching vertex face counts`() {
    val strokes = sampleStrokes()
    val stats = ModelExporter.computeStats(strokes)
    val out = ByteArrayOutputStream()
    ModelExporter.exportPly(strokes, out)
    val plyText = out.toByteArray().decodeToString()

    assertTrue(plyText.startsWith("ply\nformat ascii 1.0"))
    assertTrue(plyText.contains("element vertex ${stats.vertexCount}"))
    assertTrue(plyText.contains("element face ${stats.triangleCount}"))
  }

  @Test
  fun `painting serializer round-trips strokes losslessly`() {
    val original = sampleStrokes()
    val json = PaintingSerializer.toJsonString(original)
    val decoded = PaintingSerializer.fromJsonString(json)

    assertEquals(original.size, decoded.size)
    original.zip(decoded).forEach { (a, b) ->
      assertEquals(a.id, b.id)
      assertEquals(a.brushType, b.brushType)
      assertEquals(a.materialFinish, b.materialFinish)
      assertEquals(a.colorArgb, b.colorArgb)
      assertEquals(a.points.size, b.points.size)
    }
  }
}
