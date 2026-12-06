package com.example.data

import com.example.model.BrushStroke
import com.example.model.BrushType
import com.example.model.MaterialFinish
import com.example.model.StrokePoint
import com.example.model.Vec3
import java.util.Locale

object PaintingSerializer {

  fun toJsonString(strokes: List<BrushStroke>): String {
    val sb = StringBuilder(strokes.size * 256)
    sb.append("{\"version\":1,\"strokes\":[")
    strokes.forEachIndexed { idx, stroke ->
      if (idx > 0) sb.append(',')
      sb.append('{')
      sb.append("\"id\":\"").append(escapeJson(stroke.id)).append("\",")
      sb.append("\"colorArgb\":").append(stroke.colorArgb).append(',')
      sb.append(String.format(Locale.US, "\"radiusMeters\":%.6f,", stroke.radiusMeters))
      sb.append("\"brushType\":\"").append(stroke.brushType.name).append("\",")
      sb.append("\"materialFinish\":\"").append(stroke.materialFinish.name).append("\",")
      sb.append("\"points\":[")
      stroke.points.forEachIndexed { pIdx, pt ->
        if (pIdx > 0) sb.append(',')
        sb.append(
            String.format(
                Locale.US,
                "[%.6f,%.6f,%.6f,%.4f]",
                pt.position.x,
                pt.position.y,
                pt.position.z,
                pt.widthMultiplier,
            )
        )
      }
      sb.append("]}")
    }
    sb.append("]}")
    return sb.toString()
  }

  fun fromJsonString(raw: String): List<BrushStroke> {
    val parsed = MiniJsonParser(raw).parseValue() as? Map<*, *> ?: return emptyList()
    val strokesArr = parsed["strokes"] as? List<*> ?: return emptyList()
    val result = ArrayList<BrushStroke>(strokesArr.size)
    strokesArr.forEachIndexed { i, item ->
      val obj = item as? Map<*, *> ?: return@forEachIndexed
      val id = (obj["id"] as? String) ?: "stroke_$i"
      val colorArgb = (obj["colorArgb"] as? Number)?.toInt() ?: 0xFF2EE6D6.toInt()
      val radiusMeters = (obj["radiusMeters"] as? Number)?.toFloat() ?: 0.018f
      val brushType =
          runCatching { BrushType.valueOf(obj["brushType"] as? String ?: "") }
              .getOrDefault(BrushType.TUBE)
      val materialFinish =
          runCatching { MaterialFinish.valueOf(obj["materialFinish"] as? String ?: "") }
              .getOrDefault(MaterialFinish.MATTE)

      val ptsArr = obj["points"] as? List<*> ?: emptyList<Any>()
      val points = ArrayList<StrokePoint>(ptsArr.size)
      for (ptRaw in ptsArr) {
        val arr = ptRaw as? List<*> ?: continue
        if (arr.size < 3) continue
        val x = (arr[0] as? Number)?.toFloat() ?: continue
        val y = (arr[1] as? Number)?.toFloat() ?: continue
        val z = (arr[2] as? Number)?.toFloat() ?: continue
        val w = if (arr.size > 3) (arr[3] as? Number)?.toFloat() ?: 1f else 1f
        points.add(StrokePoint(Vec3(x, y, z), w))
      }
      if (points.isNotEmpty()) {
        result.add(
            BrushStroke(
                id = id,
                points = points,
                colorArgb = colorArgb,
                radiusMeters = radiusMeters,
                brushType = brushType,
                materialFinish = materialFinish,
            )
        )
      }
    }
    return result
  }

  private fun escapeJson(value: String): String =
      buildString(value.length) {
        for (ch in value) {
          when (ch) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> append(ch)
          }
        }
      }

  private class MiniJsonParser(private val src: String) {
    private var pos = 0

    fun parseValue(): Any? {
      skipWhitespace()
      if (pos >= src.length) return null
      return when (src[pos]) {
        '{' -> parseObject()
        '[' -> parseArray()
        '"' -> parseString()
        't', 'f' -> parseBoolean()
        'n' -> {
          pos += 4
          null
        }
        else -> parseNumber()
      }
    }

    private fun parseObject(): Map<String, Any?> {
      pos++ // '{'
      val map = LinkedHashMap<String, Any?>()
      skipWhitespace()
      if (pos < src.length && src[pos] == '}') {
        pos++
        return map
      }
      while (pos < src.length) {
        skipWhitespace()
        val key = parseString()
        skipWhitespace()
        if (pos < src.length && src[pos] == ':') pos++
        val value = parseValue()
        map[key] = value
        skipWhitespace()
        if (pos < src.length && src[pos] == ',') {
          pos++
        } else {
          if (pos < src.length && src[pos] == '}') pos++
          break
        }
      }
      return map
    }

    private fun parseArray(): List<Any?> {
      pos++ // '['
      val list = ArrayList<Any?>()
      skipWhitespace()
      if (pos < src.length && src[pos] == ']') {
        pos++
        return list
      }
      while (pos < src.length) {
        list.add(parseValue())
        skipWhitespace()
        if (pos < src.length && src[pos] == ',') {
          pos++
        } else {
          if (pos < src.length && src[pos] == ']') pos++
          break
        }
      }
      return list
    }

    private fun parseString(): String {
      if (src[pos] == '"') pos++
      val sb = StringBuilder()
      while (pos < src.length) {
        val ch = src[pos++]
        if (ch == '"') break
        if (ch == '\\' && pos < src.length) {
          when (val esc = src[pos++]) {
            'n' -> sb.append('\n')
            'r' -> sb.append('\r')
            't' -> sb.append('\t')
            else -> sb.append(esc)
          }
        } else {
          sb.append(ch)
        }
      }
      return sb.toString()
    }

    private fun parseBoolean(): Boolean {
      return if (src.startsWith("true", pos)) {
        pos += 4
        true
      } else {
        pos += 5
        false
      }
    }

    private fun parseNumber(): Number {
      val start = pos
      while (pos < src.length && (src[pos] in '0'..'9' || src[pos] == '-' || src[pos] == '+' || src[pos] == '.' || src[pos] == 'e' || src[pos] == 'E')) {
        pos++
      }
      val token = src.substring(start, pos)
      return if (token.contains('.') || token.contains('e') || token.contains('E')) {
        token.toDouble()
      } else {
        token.toLong()
      }
    }

    private fun skipWhitespace() {
      while (pos < src.length && src[pos].isWhitespace()) pos++
    }
  }
}
