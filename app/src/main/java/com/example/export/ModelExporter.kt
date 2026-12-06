package com.example.export

import com.example.engine.StrokeMeshGenerator
import com.example.model.BrushStroke
import com.example.model.ExportStats
import com.example.model.MaterialFinish
import com.example.model.StrokeMesh
import com.example.model.Vec3
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

object ModelExporter {

  fun computeStats(strokes: List<BrushStroke>): ExportStats {
    if (strokes.isEmpty()) {
      return ExportStats(0, 0, 0, Vec3.ZERO)
    }
    var verts = 0
    var tris = 0
    for (stroke in strokes) {
      val mesh = StrokeMeshGenerator.generate(stroke)
      verts += mesh.vertexCount
      tris += mesh.triangleCount
    }
    val (minB, maxB) = StrokeMeshGenerator.computeBounds(strokes)
    return ExportStats(
        strokeCount = strokes.size,
        vertexCount = verts,
        triangleCount = tris,
        boundsSizeMeters = maxB - minB,
    )
  }

  private class GlbMaterialJson(
      val name: String,
      val metallic: Float,
      val roughness: Float,
      val emissive: Boolean,
  )

  private class GlbBufferViewJson(
      val byteOffset: Int,
      val byteLength: Int,
      val target: Int,
  )

  private class GlbAccessorJson(
      val bufferView: Int,
      val componentType: Int,
      val count: Int,
      val type: String,
      val min: FloatArray? = null,
      val max: FloatArray? = null,
  )

  private class GlbPrimitiveJson(
      val posAccessor: Int,
      val normAccessor: Int,
      val colAccessor: Int,
      val idxAccessor: Int,
      val materialIndex: Int,
  )

  /**
   * Exports all strokes into a spec-compliant glTF 2.0 Binary (.glb) file.
   * Groups geometry by MaterialFinish so PBR shaders (Matte, Metallic, Glossy, Neon)
   * and linear RGBA vertex colors import cleanly in Blender, Spline, Unity, and Unreal.
   */
  fun exportGlb(strokes: List<BrushStroke>, outputStream: OutputStream) {
    val meshes = strokes.map { StrokeMeshGenerator.generate(it) }.filter { it.vertexCount > 0 && it.indices.isNotEmpty() }
    val grouped = meshes.groupBy { it.materialFinish }

    val binStream = ByteArrayOutputStream()
    val bufferViews = ArrayList<GlbBufferViewJson>()
    val accessors = ArrayList<GlbAccessorJson>()
    val materials = ArrayList<GlbMaterialJson>()
    val primitives = ArrayList<GlbPrimitiveJson>()

    var materialIndex = 0
    for ((finish, groupMeshes) in grouped) {
      val merged = mergeMeshes(groupMeshes)
      val vertexCount = merged.vertexCount
      val indexCount = merged.indices.size
      if (vertexCount == 0 || indexCount == 0) continue

      materials.add(
          GlbMaterialJson(
              name = "SpatialBrush_${finish.label}",
              metallic = finish.metallicFactor,
              roughness = finish.roughnessFactor,
              emissive = finish == MaterialFinish.EMISSIVE,
          )
      )

      // 1. Positions (VEC3 float)
      val posOffset = align4(binStream)
      val posBounds = writeFloatArrayWithMinMax(binStream, merged.positions, components = 3)
      val posViewIdx = bufferViews.size
      bufferViews.add(GlbBufferViewJson(posOffset, merged.positions.size * 4, 34962))
      val posAccessorIdx = accessors.size
      accessors.add(GlbAccessorJson(posViewIdx, 5126, vertexCount, "VEC3", posBounds.first, posBounds.second))

      // 2. Normals (VEC3 float)
      val normOffset = align4(binStream)
      writeFloatArray(binStream, merged.normals)
      val normViewIdx = bufferViews.size
      bufferViews.add(GlbBufferViewJson(normOffset, merged.normals.size * 4, 34962))
      val normAccessorIdx = accessors.size
      accessors.add(GlbAccessorJson(normViewIdx, 5126, vertexCount, "VEC3"))

      // 3. Linear Vertex Colors (VEC4 float)
      val linearColors = FloatArray(merged.colors.size)
      var cIdx = 0
      while (cIdx < merged.colors.size) {
        linearColors[cIdx] = srgbToLinear(merged.colors[cIdx])
        linearColors[cIdx + 1] = srgbToLinear(merged.colors[cIdx + 1])
        linearColors[cIdx + 2] = srgbToLinear(merged.colors[cIdx + 2])
        linearColors[cIdx + 3] = merged.colors[cIdx + 3]
        cIdx += 4
      }
      val colOffset = align4(binStream)
      writeFloatArray(binStream, linearColors)
      val colViewIdx = bufferViews.size
      bufferViews.add(GlbBufferViewJson(colOffset, linearColors.size * 4, 34962))
      val colAccessorIdx = accessors.size
      accessors.add(GlbAccessorJson(colViewIdx, 5126, vertexCount, "VEC4"))

      // 4. Indices (UNSIGNED_INT)
      val idxOffset = align4(binStream)
      writeIntArray(binStream, merged.indices)
      val idxViewIdx = bufferViews.size
      bufferViews.add(GlbBufferViewJson(idxOffset, indexCount * 4, 34963))
      val idxAccessorIdx = accessors.size
      accessors.add(GlbAccessorJson(idxViewIdx, 5125, indexCount, "SCALAR"))

      primitives.add(
          GlbPrimitiveJson(
              posAccessor = posAccessorIdx,
              normAccessor = normAccessorIdx,
              colAccessor = colAccessorIdx,
              idxAccessor = idxAccessorIdx,
              materialIndex = materialIndex,
          )
      )
      materialIndex++
    }

    val binBytesRaw = binStream.toByteArray()
    val binPad = (4 - (binBytesRaw.size % 4)) % 4
    val binChunkLength = binBytesRaw.size + binPad

    val jsonString = buildGltfJson(materials, primitives, accessors, bufferViews, binBytesRaw.size)
    val jsonBytesRaw = jsonString.toByteArray(StandardCharsets.UTF_8)
    val jsonPad = (4 - (jsonBytesRaw.size % 4)) % 4
    val jsonChunkLength = jsonBytesRaw.size + jsonPad

    val totalLength = 12 + 8 + jsonChunkLength + 8 + binChunkLength
    val header = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
    header.putInt(0x46546C67) // "glTF"
    header.putInt(2) // version 2
    header.putInt(totalLength)

    val jsonChunkHeader = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
    jsonChunkHeader.putInt(jsonChunkLength)
    jsonChunkHeader.putInt(0x4E4F534A) // "JSON"

    val binChunkHeader = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
    binChunkHeader.putInt(binChunkLength)
    binChunkHeader.putInt(0x004E4942) // "BIN\0"

    BufferedOutputStream(outputStream).use { out ->
      out.write(header.array())
      out.write(jsonChunkHeader.array())
      out.write(jsonBytesRaw)
      repeat(jsonPad) { out.write(0x20) } // space padding for JSON chunk
      out.write(binChunkHeader.array())
      out.write(binBytesRaw)
      repeat(binPad) { out.write(0x00) } // zero padding for BIN chunk
      out.flush()
    }
  }

  private fun buildGltfJson(
      materials: List<GlbMaterialJson>,
      primitives: List<GlbPrimitiveJson>,
      accessors: List<GlbAccessorJson>,
      bufferViews: List<GlbBufferViewJson>,
      binByteLength: Int,
  ): String {
    val sb = StringBuilder(2048)
    sb.append("{")
    sb.append("\"asset\":{\"version\":\"2.0\",\"generator\":\"Spatial Brush AR\"},")
    sb.append("\"scene\":0,\"scenes\":[{\"nodes\":[0]}],")
    sb.append("\"nodes\":[{\"name\":\"SpatialPainting\",\"mesh\":0}],")
    sb.append("\"meshes\":[{\"name\":\"SpatialPaintingMesh\",\"primitives\":[")
    primitives.forEachIndexed { idx, p ->
      if (idx > 0) sb.append(',')
      sb.append("{\"attributes\":{\"POSITION\":").append(p.posAccessor)
      sb.append(",\"NORMAL\":").append(p.normAccessor)
      sb.append(",\"COLOR_0\":").append(p.colAccessor)
      sb.append("},\"indices\":").append(p.idxAccessor)
      sb.append(",\"material\":").append(p.materialIndex)
      sb.append(",\"mode\":4}")
    }
    sb.append("]}],")

    sb.append("\"materials\":[")
    materials.forEachIndexed { idx, m ->
      if (idx > 0) sb.append(',')
      sb.append("{\"name\":\"").append(m.name).append("\",")
      sb.append("\"pbrMetallicRoughness\":{\"baseColorFactor\":[1.0,1.0,1.0,1.0],")
      sb.append(String.format(Locale.US, "\"metallicFactor\":%.3f,", m.metallic))
      sb.append(String.format(Locale.US, "\"roughnessFactor\":%.3f},", m.roughness))
      if (m.emissive) {
        sb.append("\"emissiveFactor\":[0.55,0.55,0.55],")
      }
      sb.append("\"doubleSided\":false}")
    }
    sb.append("],")

    sb.append("\"accessors\":[")
    accessors.forEachIndexed { idx, a ->
      if (idx > 0) sb.append(',')
      sb.append("{\"bufferView\":").append(a.bufferView)
      sb.append(",\"componentType\":").append(a.componentType)
      sb.append(",\"count\":").append(a.count)
      sb.append(",\"type\":\"").append(a.type).append("\"")
      if (a.min != null && a.max != null) {
        sb.append(",\"min\":[")
        a.min.forEachIndexed { i, v ->
          if (i > 0) sb.append(',')
          sb.append(String.format(Locale.US, "%.6f", v))
        }
        sb.append("],\"max\":[")
        a.max.forEachIndexed { i, v ->
          if (i > 0) sb.append(',')
          sb.append(String.format(Locale.US, "%.6f", v))
        }
        sb.append("]")
      }
      sb.append("}")
    }
    sb.append("],")

    sb.append("\"bufferViews\":[")
    bufferViews.forEachIndexed { idx, bv ->
      if (idx > 0) sb.append(',')
      sb.append("{\"buffer\":0,\"byteOffset\":").append(bv.byteOffset)
      sb.append(",\"byteLength\":").append(bv.byteLength)
      sb.append(",\"target\":").append(bv.target).append("}")
    }
    sb.append("],")

    sb.append("\"buffers\":[{\"byteLength\":").append(binByteLength).append("}]")
    sb.append("}")
    return sb.toString()
  }

  /**
   * Exports a ZIP containing <baseName>.obj and <baseName>.mtl with clean material definitions.
   */
  fun exportObjZip(strokes: List<BrushStroke>, baseName: String, outputStream: OutputStream) {
    val safeName = baseName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "spatial_painting" }
    val objBuf = ByteArrayOutputStream()
    val mtlBuf = ByteArrayOutputStream()
    exportObj(strokes, objBuf, "$safeName.mtl", mtlBuf)

    ZipOutputStream(BufferedOutputStream(outputStream)).use { zip ->
      zip.putNextEntry(ZipEntry("$safeName.obj"))
      zip.write(objBuf.toByteArray())
      zip.closeEntry()

      zip.putNextEntry(ZipEntry("$safeName.mtl"))
      zip.write(mtlBuf.toByteArray())
      zip.closeEntry()
      zip.flush()
    }
  }

  /**
   * Exports Wavefront OBJ. If mtlFileName & mtlOut are provided, writes clean `v x y z` + `.mtl`
   * references; otherwise includes RGB vertex colors (`v x y z r g b`) supported by MeshLab/Blender/ZBrush.
   */
  fun exportObj(
      strokes: List<BrushStroke>,
      objOut: OutputStream,
      mtlFileName: String? = null,
      mtlOut: OutputStream? = null,
  ) {
    val writer = objOut.bufferedWriter(StandardCharsets.UTF_8)
    writer.appendLine("# Exported from Spatial Brush AR")
    if (mtlFileName != null) {
      writer.appendLine("mtllib $mtlFileName")
    }

    val usedMaterials = LinkedHashMap<String, Pair<Int, MaterialFinish>>()
    var vertexOffset = 1

    strokes.forEachIndexed { idx, stroke ->
      val mesh = StrokeMeshGenerator.generate(stroke)
      if (mesh.vertexCount == 0 || mesh.indices.isEmpty()) return@forEachIndexed

      val matKey =
          String.format(
              Locale.US,
              "mat_%06X_%s",
              stroke.colorArgb and 0xFFFFFF,
              stroke.materialFinish.name.lowercase(Locale.US),
          )
      usedMaterials[matKey] = stroke.colorArgb to stroke.materialFinish

      writer.appendLine("o stroke_${idx + 1}_${stroke.brushType.name.lowercase(Locale.US)}")
      if (mtlFileName != null) {
        writer.appendLine("usemtl $matKey")
      }

      val r = ((stroke.colorArgb ushr 16) and 0xFF) / 255f
      val g = ((stroke.colorArgb ushr 8) and 0xFF) / 255f
      val b = (stroke.colorArgb and 0xFF) / 255f

      for (v in 0 until mesh.vertexCount) {
        val px = mesh.positions[v * 3]
        val py = mesh.positions[v * 3 + 1]
        val pz = mesh.positions[v * 3 + 2]
        if (mtlFileName == null) {
          writer.appendLine(String.format(Locale.US, "v %.6f %.6f %.6f %.4f %.4f %.4f", px, py, pz, r, g, b))
        } else {
          writer.appendLine(String.format(Locale.US, "v %.6f %.6f %.6f", px, py, pz))
        }
      }

      for (v in 0 until mesh.vertexCount) {
        val nx = mesh.normals[v * 3]
        val ny = mesh.normals[v * 3 + 1]
        val nz = mesh.normals[v * 3 + 2]
        writer.appendLine(String.format(Locale.US, "vn %.5f %.5f %.5f", nx, ny, nz))
      }

      var i = 0
      while (i + 2 < mesh.indices.size) {
        val i0 = mesh.indices[i] + vertexOffset
        val i1 = mesh.indices[i + 1] + vertexOffset
        val i2 = mesh.indices[i + 2] + vertexOffset
        writer.appendLine("f $i0//$i0 $i1//$i1 $i2//$i2")
        i += 3
      }
      vertexOffset += mesh.vertexCount
    }
    writer.flush()

    if (mtlOut != null) {
      val mtlWriter = mtlOut.bufferedWriter(StandardCharsets.UTF_8)
      mtlWriter.appendLine("# Material library for Spatial Brush AR")
      for ((name, pair) in usedMaterials) {
        val (argb, finish) = pair
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        mtlWriter.appendLine("newmtl $name")
        mtlWriter.appendLine(String.format(Locale.US, "Kd %.4f %.4f %.4f", r, g, b))
        when (finish) {
          MaterialFinish.MATTE -> {
            mtlWriter.appendLine("Ks 0.05 0.05 0.05")
            mtlWriter.appendLine("Ns 12.0")
          }
          MaterialFinish.METALLIC -> {
            mtlWriter.appendLine(String.format(Locale.US, "Ks %.4f %.4f %.4f", r * 0.9f, g * 0.9f, b * 0.9f))
            mtlWriter.appendLine("Ns 220.0")
            mtlWriter.appendLine("Pm 0.92")
          }
          MaterialFinish.GLOSSY -> {
            mtlWriter.appendLine("Ks 0.85 0.85 0.85")
            mtlWriter.appendLine("Ns 450.0")
          }
          MaterialFinish.EMISSIVE -> {
            mtlWriter.appendLine("Ks 0.2 0.2 0.2")
            mtlWriter.appendLine("Ns 60.0")
            mtlWriter.appendLine(String.format(Locale.US, "Ke %.4f %.4f %.4f", r * 0.8f, g * 0.8f, b * 0.8f))
          }
        }
        mtlWriter.appendLine("d 1.0")
        mtlWriter.appendLine("illum 2")
        mtlWriter.appendLine()
      }
      mtlWriter.flush()
    }
  }

  /**
   * Exports Stanford PLY ASCII with per-vertex position, normal, and RGB color.
   */
  fun exportPly(strokes: List<BrushStroke>, outputStream: OutputStream) {
    val meshes = strokes.map { StrokeMeshGenerator.generate(it) }.filter { it.vertexCount > 0 && it.indices.isNotEmpty() }
    val totalVertices = meshes.sumOf { it.vertexCount }
    val totalFaces = meshes.sumOf { it.triangleCount }

    val writer = outputStream.bufferedWriter(StandardCharsets.UTF_8)
    writer.appendLine("ply")
    writer.appendLine("format ascii 1.0")
    writer.appendLine("comment Exported from Spatial Brush AR")
    writer.appendLine("element vertex $totalVertices")
    writer.appendLine("property float x")
    writer.appendLine("property float y")
    writer.appendLine("property float z")
    writer.appendLine("property float nx")
    writer.appendLine("property float ny")
    writer.appendLine("property float nz")
    writer.appendLine("property uchar red")
    writer.appendLine("property uchar green")
    writer.appendLine("property uchar blue")
    writer.appendLine("element face $totalFaces")
    writer.appendLine("property list uchar int vertex_indices")
    writer.appendLine("end_header")

    for (mesh in meshes) {
      for (v in 0 until mesh.vertexCount) {
        val px = mesh.positions[v * 3]
        val py = mesh.positions[v * 3 + 1]
        val pz = mesh.positions[v * 3 + 2]
        val nx = mesh.normals[v * 3]
        val ny = mesh.normals[v * 3 + 1]
        val nz = mesh.normals[v * 3 + 2]
        val r = (mesh.colors[v * 4] * 255f).toInt().coerceIn(0, 255)
        val g = (mesh.colors[v * 4 + 1] * 255f).toInt().coerceIn(0, 255)
        val b = (mesh.colors[v * 4 + 2] * 255f).toInt().coerceIn(0, 255)
        writer.appendLine(String.format(Locale.US, "%.6f %.6f %.6f %.5f %.5f %.5f %d %d %d", px, py, pz, nx, ny, nz, r, g, b))
      }
    }

    var vertexOffset = 0
    for (mesh in meshes) {
      var i = 0
      while (i + 2 < mesh.indices.size) {
        val i0 = mesh.indices[i] + vertexOffset
        val i1 = mesh.indices[i + 1] + vertexOffset
        val i2 = mesh.indices[i + 2] + vertexOffset
        writer.appendLine("3 $i0 $i1 $i2")
        i += 3
      }
      vertexOffset += mesh.vertexCount
    }
    writer.flush()
  }

  private fun mergeMeshes(meshes: List<StrokeMesh>): StrokeMesh {
    val totalPos = meshes.sumOf { it.positions.size }
    val totalNorm = meshes.sumOf { it.normals.size }
    val totalCol = meshes.sumOf { it.colors.size }
    val totalIdx = meshes.sumOf { it.indices.size }

    val positions = FloatArray(totalPos)
    val normals = FloatArray(totalNorm)
    val colors = FloatArray(totalCol)
    val indices = IntArray(totalIdx)

    var pCursor = 0
    var nCursor = 0
    var cCursor = 0
    var iCursor = 0
    var vertexOffset = 0

    for (mesh in meshes) {
      mesh.positions.copyInto(positions, pCursor)
      mesh.normals.copyInto(normals, nCursor)
      mesh.colors.copyInto(colors, cCursor)
      for (idx in mesh.indices) {
        indices[iCursor++] = idx + vertexOffset
      }
      pCursor += mesh.positions.size
      nCursor += mesh.normals.size
      cCursor += mesh.colors.size
      vertexOffset += mesh.vertexCount
    }

    return StrokeMesh(
        positions = positions,
        normals = normals,
        colors = colors,
        indices = indices,
        materialFinish = meshes.first().materialFinish,
        colorArgb = meshes.first().colorArgb,
    )
  }

  private fun align4(stream: ByteArrayOutputStream): Int {
    val rem = stream.size() % 4
    if (rem != 0) {
      repeat(4 - rem) { stream.write(0) }
    }
    return stream.size()
  }

  private fun writeFloatArray(stream: ByteArrayOutputStream, data: FloatArray) {
    val bb = ByteBuffer.allocate(data.size * 4).order(ByteOrder.LITTLE_ENDIAN)
    for (f in data) bb.putFloat(f)
    stream.write(bb.array())
  }

  private fun writeFloatArrayWithMinMax(
      stream: ByteArrayOutputStream,
      data: FloatArray,
      components: Int,
  ): Pair<FloatArray, FloatArray> {
    val minVals = FloatArray(components) { Float.POSITIVE_INFINITY }
    val maxVals = FloatArray(components) { Float.NEGATIVE_INFINITY }
    val bb = ByteBuffer.allocate(data.size * 4).order(ByteOrder.LITTLE_ENDIAN)
    for (i in data.indices) {
      val v = data[i]
      val c = i % components
      minVals[c] = min(minVals[c], v)
      maxVals[c] = max(maxVals[c], v)
      bb.putFloat(v)
    }
    stream.write(bb.array())
    return minVals to maxVals
  }

  private fun writeIntArray(stream: ByteArrayOutputStream, data: IntArray) {
    val bb = ByteBuffer.allocate(data.size * 4).order(ByteOrder.LITTLE_ENDIAN)
    for (idx in data) bb.putInt(idx)
    stream.write(bb.array())
  }

  private fun srgbToLinear(c: Float): Float {
    val clamped = c.coerceIn(0f, 1f)
    return if (clamped <= 0.04045f) {
      clamped / 12.92f
    } else {
      ((clamped + 0.055f) / 1.055f).pow(2.4f)
    }
  }
}
