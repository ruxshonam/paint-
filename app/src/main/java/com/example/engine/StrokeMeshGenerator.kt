package com.example.engine

import com.example.model.BrushStroke
import com.example.model.BrushType
import com.example.model.StrokeMesh
import com.example.model.StrokePoint
import com.example.model.Vec3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

object StrokeMeshGenerator {

  fun generate(stroke: BrushStroke, smoothCurve: Boolean = true): StrokeMesh {
    val rawPoints = stroke.points
    if (rawPoints.isEmpty()) {
      return emptyMesh(stroke)
    }

    val sampled =
        if (smoothCurve && rawPoints.size >= 3) {
          subdivideChaikin(rawPoints, iterations = 1)
        } else {
          rawPoints
        }

    val r = ((stroke.colorArgb ushr 16) and 0xFF) / 255f
    val g = ((stroke.colorArgb ushr 8) and 0xFF) / 255f
    val b = (stroke.colorArgb and 0xFF) / 255f
    val a = ((stroke.colorArgb ushr 24) and 0xFF) / 255f

    return when (stroke.brushType) {
      BrushType.TUBE -> generateExtrudedTube(sampled, stroke, sides = 10, flatShaded = false, r, g, b, a)
      BrushType.PRISM -> generateExtrudedTube(sampled, stroke, sides = 4, flatShaded = true, r, g, b, a)
      BrushType.RIBBON -> generateRibbon(sampled, stroke, r, g, b, a)
      BrushType.BEADS -> generateBeads(sampled, stroke, r, g, b, a)
    }
  }

  private fun emptyMesh(stroke: BrushStroke) =
      StrokeMesh(
          positions = FloatArray(0),
          normals = FloatArray(0),
          colors = FloatArray(0),
          indices = IntArray(0),
          materialFinish = stroke.materialFinish,
          colorArgb = stroke.colorArgb,
      )

  private fun subdivideChaikin(points: List<StrokePoint>, iterations: Int): List<StrokePoint> {
    var current = points
    repeat(iterations) {
      if (current.size < 3) return current
      val next = ArrayList<StrokePoint>(current.size * 2)
      next.add(current.first())
      for (i in 0 until current.size - 1) {
        val p0 = current[i]
        val p1 = current[i + 1]
        val q =
            StrokePoint(
                position = p0.position * 0.75f + p1.position * 0.25f,
                widthMultiplier = p0.widthMultiplier * 0.75f + p1.widthMultiplier * 0.25f,
            )
        val r =
            StrokePoint(
                position = p0.position * 0.25f + p1.position * 0.75f,
                widthMultiplier = p0.widthMultiplier * 0.25f + p1.widthMultiplier * 0.75f,
            )
        next.add(q)
        next.add(r)
      }
      next.add(current.last())
      current = next
    }
    return current
  }

  private fun generateExtrudedTube(
      points: List<StrokePoint>,
      stroke: BrushStroke,
      sides: Int,
      flatShaded: Boolean,
      r: Float,
      g: Float,
      b: Float,
      a: Float,
  ): StrokeMesh {
    if (points.size == 1) {
      return generateSingleSphereMesh(
          center = points[0].position,
          radius = stroke.radiusMeters * points[0].widthMultiplier,
          stroke = stroke,
          r = r,
          g = g,
          b = b,
          a = a,
      )
    }

    val n = points.size
    val tangents = computeTangents(points)
    val frames = computeParallelTransportFrames(tangents)

    val positions = ArrayList<Float>()
    val normals = ArrayList<Float>()
    val colors = ArrayList<Float>()
    val indices = ArrayList<Int>()

    if (!flatShaded) {
      // Smooth tube with tapered tips
      val ringVertexCount = sides
      for (i in 0 until n) {
        val t = i.toFloat() / max(1, n - 1)
        val taper =
            when {
              n >= 4 && i == 0 -> 0.35f
              n >= 4 && i == n - 1 -> 0.35f
              else -> 1f
            }
        val radius = stroke.radiusMeters * points[i].widthMultiplier * taper
        val center = points[i].position
        val (right, up) = frames[i]

        for (s in 0 until sides) {
          val angle = (2.0 * PI * s / sides).toFloat()
          val cosA = cos(angle)
          val sinA = sin(angle)
          val normal = (right * cosA + up * sinA).normalized()
          val pos = center + normal * radius
          addVertex(positions, normals, colors, pos, normal, r, g, b, a)
        }
      }

      for (i in 0 until n - 1) {
        val ring0 = i * ringVertexCount
        val ring1 = (i + 1) * ringVertexCount
        for (s in 0 until sides) {
          val sNext = (s + 1) % sides
          val aIdx = ring0 + s
          val bIdx = ring0 + sNext
          val cIdx = ring1 + s
          val dIdx = ring1 + sNext
          indices.add(aIdx)
          indices.add(cIdx)
          indices.add(bIdx)
          indices.add(bIdx)
          indices.add(cIdx)
          indices.add(dIdx)
        }
      }

      // Start cap
      val startCenterIdx = positions.size / 3
      val startTangent = tangents.first()
      val startTip = points.first().position - startTangent * (stroke.radiusMeters * 0.35f)
      addVertex(positions, normals, colors, startTip, startTangent * -1f, r, g, b, a)
      for (s in 0 until sides) {
        val sNext = (s + 1) % sides
        indices.add(startCenterIdx)
        indices.add(s)
        indices.add(sNext)
      }

      // End cap
      val endCenterIdx = positions.size / 3
      val endTangent = tangents.last()
      val endTip = points.last().position + endTangent * (stroke.radiusMeters * 0.35f)
      addVertex(positions, normals, colors, endTip, endTangent, r, g, b, a)
      val lastRing = (n - 1) * ringVertexCount
      for (s in 0 until sides) {
        val sNext = (s + 1) % sides
        indices.add(endCenterIdx)
        indices.add(lastRing + sNext)
        indices.add(lastRing + s)
      }
    } else {
      // Flat-shaded Prism with crisp crystal facets
      val ringPositions = ArrayList<List<Vec3>>(n)
      for (i in 0 until n) {
        val taper =
            when {
              n >= 4 && (i == 0 || i == n - 1) -> 0.4f
              else -> 1f
            }
        val radius = stroke.radiusMeters * points[i].widthMultiplier * taper
        val center = points[i].position
        val (right, up) = frames[i]
        val ring =
            (0 until sides).map { s ->
              val angle = (2.0 * PI * s / sides + PI / sides).toFloat()
              val offset = right * cos(angle) + up * sin(angle)
              center + offset * radius
            }
        ringPositions.add(ring)
      }

      for (i in 0 until n - 1) {
        val r0 = ringPositions[i]
        val r1 = ringPositions[i + 1]
        for (s in 0 until sides) {
          val sNext = (s + 1) % sides
          val p00 = r0[s]
          val p01 = r0[sNext]
          val p10 = r1[s]
          val p11 = r1[sNext]
          addFlatQuad(positions, normals, colors, indices, p00, p10, p11, p01, r, g, b, a)
        }
      }

      // Start & end caps
      val startCenter = points.first().position - tangents.first() * (stroke.radiusMeters * 0.35f)
      val firstRing = ringPositions.first()
      for (s in 0 until sides) {
        val sNext = (s + 1) % sides
        addFlatTriangle(positions, normals, colors, indices, startCenter, firstRing[s], firstRing[sNext], r, g, b, a)
      }

      val endCenter = points.last().position + tangents.last() * (stroke.radiusMeters * 0.35f)
      val lastRing = ringPositions.last()
      for (s in 0 until sides) {
        val sNext = (s + 1) % sides
        addFlatTriangle(positions, normals, colors, indices, endCenter, lastRing[sNext], lastRing[s], r, g, b, a)
      }
    }

    return StrokeMesh(
        positions = positions.toFloatArray(),
        normals = normals.toFloatArray(),
        colors = colors.toFloatArray(),
        indices = indices.toIntArray(),
        materialFinish = stroke.materialFinish,
        colorArgb = stroke.colorArgb,
    )
  }

  private fun generateRibbon(
      points: List<StrokePoint>,
      stroke: BrushStroke,
      r: Float,
      g: Float,
      b: Float,
      a: Float,
  ): StrokeMesh {
    if (points.size == 1) {
      return generateSingleSphereMesh(points[0].position, stroke.radiusMeters, stroke, r, g, b, a)
    }
    val n = points.size
    val tangents = computeTangents(points)
    val frames = computeParallelTransportFrames(tangents)

    val positions = ArrayList<Float>()
    val normals = ArrayList<Float>()
    val colors = ArrayList<Float>()
    val indices = ArrayList<Int>()

    // 4-point beveled rectangular blade cross-section so it is a valid closed manifold mesh
    val ringPositions = ArrayList<List<Vec3>>(n)
    for (i in 0 until n) {
      val taper = if (n >= 4 && (i == 0 || i == n - 1)) 0.25f else 1f
      val halfW = stroke.radiusMeters * 1.9f * points[i].widthMultiplier * taper
      val halfH = stroke.radiusMeters * 0.26f * points[i].widthMultiplier * taper
      val center = points[i].position
      val (right, up) = frames[i]

      ringPositions.add(
          listOf(
              center + right * halfW + up * halfH,
              center - right * halfW + up * halfH,
              center - right * halfW - up * halfH,
              center + right * halfW - up * halfH,
          )
      )
    }

    for (i in 0 until n - 1) {
      val r0 = ringPositions[i]
      val r1 = ringPositions[i + 1]
      for (s in 0 until 4) {
        val sNext = (s + 1) % 4
        addFlatQuad(positions, normals, colors, indices, r0[s], r1[s], r1[sNext], r0[sNext], r, g, b, a)
      }
    }

    val rStart = ringPositions.first()
    addFlatQuad(positions, normals, colors, indices, rStart[0], rStart[1], rStart[2], rStart[3], r, g, b, a)
    val rEnd = ringPositions.last()
    addFlatQuad(positions, normals, colors, indices, rEnd[3], rEnd[2], rEnd[1], rEnd[0], r, g, b, a)

    return StrokeMesh(
        positions = positions.toFloatArray(),
        normals = normals.toFloatArray(),
        colors = colors.toFloatArray(),
        indices = indices.toIntArray(),
        materialFinish = stroke.materialFinish,
        colorArgb = stroke.colorArgb,
    )
  }

  private fun generateBeads(
      points: List<StrokePoint>,
      stroke: BrushStroke,
      r: Float,
      g: Float,
      b: Float,
      a: Float,
  ): StrokeMesh {
    val positions = ArrayList<Float>()
    val normals = ArrayList<Float>()
    val colors = ArrayList<Float>()
    val indices = ArrayList<Int>()

    val spacing = max(stroke.radiusMeters * 1.8f, 0.012f)
    var lastPlaced: Vec3? = null

    for (pt in points) {
      val prev = lastPlaced
      if (prev == null || prev.distanceTo(pt.position) >= spacing) {
        appendSphere(
            positions = positions,
            normals = normals,
            colors = colors,
            indices = indices,
            center = pt.position,
            radius = stroke.radiusMeters * pt.widthMultiplier * 0.9f,
            rings = 6,
            sectors = 10,
            r = r,
            g = g,
            b = b,
            a = a,
        )
        lastPlaced = pt.position
      }
    }

    return StrokeMesh(
        positions = positions.toFloatArray(),
        normals = normals.toFloatArray(),
        colors = colors.toFloatArray(),
        indices = indices.toIntArray(),
        materialFinish = stroke.materialFinish,
        colorArgb = stroke.colorArgb,
    )
  }

  private fun generateSingleSphereMesh(
      center: Vec3,
      radius: Float,
      stroke: BrushStroke,
      r: Float,
      g: Float,
      b: Float,
      a: Float,
  ): StrokeMesh {
    val positions = ArrayList<Float>()
    val normals = ArrayList<Float>()
    val colors = ArrayList<Float>()
    val indices = ArrayList<Int>()
    appendSphere(positions, normals, colors, indices, center, radius, 8, 12, r, g, b, a)
    return StrokeMesh(
        positions = positions.toFloatArray(),
        normals = normals.toFloatArray(),
        colors = colors.toFloatArray(),
        indices = indices.toIntArray(),
        materialFinish = stroke.materialFinish,
        colorArgb = stroke.colorArgb,
    )
  }

  private fun appendSphere(
      positions: MutableList<Float>,
      normals: MutableList<Float>,
      colors: MutableList<Float>,
      indices: MutableList<Int>,
      center: Vec3,
      radius: Float,
      rings: Int,
      sectors: Int,
      r: Float,
      g: Float,
      b: Float,
      a: Float,
  ) {
    val baseIdx = positions.size / 3
    for (ring in 0..rings) {
      val phi = (PI * ring / rings).toFloat()
      val y = cos(phi)
      val sinPhi = sin(phi)
      for (sector in 0..sectors) {
        val theta = (2.0 * PI * sector / sectors).toFloat()
        val x = sinPhi * cos(theta)
        val z = sinPhi * sin(theta)
        val normal = Vec3(x, y, z).normalized()
        val pos = center + normal * radius
        addVertex(positions, normals, colors, pos, normal, r, g, b, a)
      }
    }

    val stride = sectors + 1
    for (ring in 0 until rings) {
      for (sector in 0 until sectors) {
        val i0 = baseIdx + ring * stride + sector
        val i1 = i0 + 1
        val i2 = i0 + stride
        val i3 = i2 + 1
        indices.add(i0)
        indices.add(i2)
        indices.add(i1)
        indices.add(i1)
        indices.add(i2)
        indices.add(i3)
      }
    }
  }

  private fun computeTangents(points: List<StrokePoint>): List<Vec3> {
    val n = points.size
    return List(n) { i ->
      val dir =
          when {
            i == 0 -> points[1].position - points[0].position
            i == n - 1 -> points[n - 1].position - points[n - 2].position
            else -> points[i + 1].position - points[i - 1].position
          }
      if (dir.lengthSquared() < 1e-10f) Vec3.FORWARD else dir.normalized()
    }
  }

  private fun computeParallelTransportFrames(tangents: List<Vec3>): List<Pair<Vec3, Vec3>> {
    val frames = ArrayList<Pair<Vec3, Vec3>>(tangents.size)
    val t0 = tangents.first()
    val ref = if (abs(t0.dot(Vec3.UP)) > 0.92f) Vec3.RIGHT else Vec3.UP
    var right = t0.cross(ref).normalized()
    var up = right.cross(t0).normalized()
    frames.add(right to up)

    for (i in 1 until tangents.size) {
      val prevT = tangents[i - 1]
      val currT = tangents[i]
      val axis = prevT.cross(currT)
      val axisLen = axis.length()
      if (axisLen > 1e-5f) {
        val angle = kotlin.math.atan2(axisLen, prevT.dot(currT).coerceIn(-1f, 1f))
        val k = axis / axisLen
        right = rotateAroundAxis(right, k, angle).normalized()
      }
      // Re-orthogonalize
      right = (right - currT * right.dot(currT)).normalized()
      up = currT.cross(right).normalized()
      frames.add(right to up)
    }
    return frames
  }

  private fun rotateAroundAxis(v: Vec3, axis: Vec3, angleRad: Float): Vec3 {
    val cosA = cos(angleRad)
    val sinA = sin(angleRad)
    return v * cosA + axis.cross(v) * sinA + axis * (axis.dot(v) * (1f - cosA))
  }

  private fun addVertex(
      positions: MutableList<Float>,
      normals: MutableList<Float>,
      colors: MutableList<Float>,
      pos: Vec3,
      normal: Vec3,
      r: Float,
      g: Float,
      b: Float,
      a: Float,
  ) {
    positions.add(pos.x)
    positions.add(pos.y)
    positions.add(pos.z)
    normals.add(normal.x)
    normals.add(normal.y)
    normals.add(normal.z)
    colors.add(r)
    colors.add(g)
    colors.add(b)
    colors.add(a)
  }

  private fun addFlatTriangle(
      positions: MutableList<Float>,
      normals: MutableList<Float>,
      colors: MutableList<Float>,
      indices: MutableList<Int>,
      p0: Vec3,
      p1: Vec3,
      p2: Vec3,
      r: Float,
      g: Float,
      b: Float,
      a: Float,
  ) {
    val n = (p1 - p0).cross(p2 - p0).normalized()
    val base = positions.size / 3
    addVertex(positions, normals, colors, p0, n, r, g, b, a)
    addVertex(positions, normals, colors, p1, n, r, g, b, a)
    addVertex(positions, normals, colors, p2, n, r, g, b, a)
    indices.add(base)
    indices.add(base + 1)
    indices.add(base + 2)
  }

  private fun addFlatQuad(
      positions: MutableList<Float>,
      normals: MutableList<Float>,
      colors: MutableList<Float>,
      indices: MutableList<Int>,
      p0: Vec3,
      p1: Vec3,
      p2: Vec3,
      p3: Vec3,
      r: Float,
      g: Float,
      b: Float,
      a: Float,
  ) {
    val n = (p1 - p0).cross(p2 - p0).normalized()
    val base = positions.size / 3
    addVertex(positions, normals, colors, p0, n, r, g, b, a)
    addVertex(positions, normals, colors, p1, n, r, g, b, a)
    addVertex(positions, normals, colors, p2, n, r, g, b, a)
    addVertex(positions, normals, colors, p3, n, r, g, b, a)
    indices.add(base)
    indices.add(base + 1)
    indices.add(base + 2)
    indices.add(base)
    indices.add(base + 2)
    indices.add(base + 3)
  }

  /**
   * Computes shortest distance from a 3D ray to any segment of a stroke for Tap-to-Erase.
   */
  fun rayHitDistance(
      rayOrigin: Vec3,
      rayDir: Vec3,
      stroke: BrushStroke,
      hitToleranceMultiplier: Float = 2.4f,
  ): Float? {
    val hitRadius = max(stroke.radiusMeters * hitToleranceMultiplier, 0.035f)
    var bestT: Float? = null
    for (pt in stroke.points) {
      val toPt = pt.position - rayOrigin
      val t = toPt.dot(rayDir)
      if (t < 0.05f) continue
      val closestOnRay = rayOrigin + rayDir * t
      val dist = closestOnRay.distanceTo(pt.position)
      if (dist <= hitRadius) {
        if (bestT == null || t < bestT) {
          bestT = t
        }
      }
    }
    return bestT
  }

  fun computeBounds(strokes: List<BrushStroke>): Pair<Vec3, Vec3> {
    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var minZ = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    var maxZ = Float.NEGATIVE_INFINITY

    for (stroke in strokes) {
      val pad = stroke.radiusMeters
      for (pt in stroke.points) {
        minX = min(minX, pt.position.x - pad)
        minY = min(minY, pt.position.y - pad)
        minZ = min(minZ, pt.position.z - pad)
        maxX = max(maxX, pt.position.x + pad)
        maxY = max(maxY, pt.position.y + pad)
        maxZ = max(maxZ, pt.position.z + pad)
      }
    }

    if (minX.isInfinite()) {
      return Vec3.ZERO to Vec3.ZERO
    }
    return Vec3(minX, minY, minZ) to Vec3(maxX, maxY, maxZ)
  }
}
