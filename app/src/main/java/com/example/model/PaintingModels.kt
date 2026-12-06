package com.example.model

import kotlin.math.sqrt

data class Vec3(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
) {
  operator fun plus(other: Vec3): Vec3 = Vec3(x + other.x, y + other.y, z + other.z)

  operator fun minus(other: Vec3): Vec3 = Vec3(x - other.x, y - other.y, z - other.z)

  operator fun times(scalar: Float): Vec3 = Vec3(x * scalar, y * scalar, z * scalar)

  operator fun div(scalar: Float): Vec3 =
      if (scalar != 0f) Vec3(x / scalar, y / scalar, z / scalar) else ZERO

  fun dot(other: Vec3): Float = x * other.x + y * other.y + z * other.z

  fun cross(other: Vec3): Vec3 =
      Vec3(
          y * other.z - z * other.y,
          z * other.x - x * other.z,
          x * other.y - y * other.x,
      )

  fun lengthSquared(): Float = x * x + y * y + z * z

  fun length(): Float = sqrt(lengthSquared())

  fun normalized(): Vec3 {
    val len = length()
    return if (len > 1e-6f) this / len else UP
  }

  fun distanceTo(other: Vec3): Float = (this - other).length()

  companion object {
    val ZERO = Vec3(0f, 0f, 0f)
    val UP = Vec3(0f, 1f, 0f)
    val RIGHT = Vec3(1f, 0f, 0f)
    val FORWARD = Vec3(0f, 0f, -1f)
  }
}

enum class BrushType(val label: String) {
  TUBE("Tube"),
  RIBBON("Ribbon"),
  PRISM("Prism"),
  BEADS("Beads"),
}

enum class MaterialFinish(
    val label: String,
    val metallicFactor: Float,
    val roughnessFactor: Float,
    val emissiveStrength: Float,
) {
  MATTE("Matte", metallicFactor = 0.0f, roughnessFactor = 0.85f, emissiveStrength = 0.0f),
  METALLIC("Metallic", metallicFactor = 0.92f, roughnessFactor = 0.22f, emissiveStrength = 0.0f),
  GLOSSY("Glossy", metallicFactor = 0.1f, roughnessFactor = 0.12f, emissiveStrength = 0.0f),
  EMISSIVE("Neon", metallicFactor = 0.0f, roughnessFactor = 0.4f, emissiveStrength = 1.0f),
}

data class StrokePoint(
    val position: Vec3,
    val widthMultiplier: Float = 1f,
)

data class BrushStroke(
    val id: String,
    val points: List<StrokePoint>,
    val colorArgb: Int,
    val radiusMeters: Float,
    val brushType: BrushType,
    val materialFinish: MaterialFinish,
)

data class StrokeMesh(
    val positions: FloatArray,
    val normals: FloatArray,
    val colors: FloatArray,
    val indices: IntArray,
    val materialFinish: MaterialFinish,
    val colorArgb: Int,
) {
  val vertexCount: Int
    get() = positions.size / 3

  val triangleCount: Int
    get() = indices.size / 3
}

enum class ExportFormat(
    val displayName: String,
    val extension: String,
    val mimeType: String,
    val compatibilityNote: String,
) {
  GLB(
      displayName = "glTF 2.0 Binary (.glb)",
      extension = "glb",
      mimeType = "model/gltf-binary",
      compatibilityNote = "Best for Blender, Spline, Figma, Unity, Unreal & Three.js (includes PBR materials & vertex colors)",
  ),
  OBJ_BUNDLE(
      displayName = "Wavefront OBJ + MTL (.zip)",
      extension = "zip",
      mimeType = "application/zip",
      compatibilityNote = "Universal package with .obj geometry + .mtl shaders for Maya, Cinema 4D, 3ds Max & Blender",
  ),
  OBJ_SINGLE(
      displayName = "Wavefront OBJ (.obj)",
      extension = "obj",
      mimeType = "text/plain",
      compatibilityNote = "Single-file geometry with RGB vertex colors for ZBrush, Blender & MeshLab",
  ),
  PLY(
      displayName = "Stanford PLY (.ply)",
      extension = "ply",
      mimeType = "application/octet-stream",
      compatibilityNote = "Mesh & vertex colors for ZBrush, Houdini, MeshLab & 3D printing",
  ),
}

data class ExportStats(
    val strokeCount: Int,
    val vertexCount: Int,
    val triangleCount: Int,
    val boundsSizeMeters: Vec3,
)

enum class TrackingMode(val label: String) {
  AR_CORE("ARCore 6-DoF"),
  CAMERA_ORBIT("Camera + 3D"),
  STUDIO("3D Studio"),
}

enum class InteractionTool(val label: String) {
  DRAW("Draw"),
  ORBIT("Orbit"),
  ERASER("Erase"),
}
