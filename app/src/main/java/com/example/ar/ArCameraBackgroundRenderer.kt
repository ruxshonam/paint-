package com.example.ar

import android.opengl.GLES11Ext
import android.opengl.GLES20
import com.google.ar.core.Coordinates2d
import com.google.ar.core.Frame
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

class ArCameraBackgroundRenderer {
  var textureId: Int = -1
    private set

  private var program: Int = 0
  private var posAttr: Int = -1
  private var texAttr: Int = -1

  private val quadCoords: FloatBuffer =
      ByteBuffer.allocateDirect(QUAD_COORDS.size * 4)
          .order(ByteOrder.nativeOrder())
          .asFloatBuffer()
          .apply {
            put(QUAD_COORDS)
            position(0)
          }

  private val quadTexCoords: FloatBuffer =
      ByteBuffer.allocateDirect(QUAD_COORDS.size * 4)
          .order(ByteOrder.nativeOrder())
          .asFloatBuffer()

  fun createOnGlThread() {
    val textures = IntArray(1)
    GLES20.glGenTextures(1, textures, 0)
    textureId = textures[0]
    GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
    GLES20.glTexParameteri(
        GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
        GLES20.GL_TEXTURE_WRAP_S,
        GLES20.GL_CLAMP_TO_EDGE,
    )
    GLES20.glTexParameteri(
        GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
        GLES20.GL_TEXTURE_WRAP_T,
        GLES20.GL_CLAMP_TO_EDGE,
    )
    GLES20.glTexParameteri(
        GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
        GLES20.GL_TEXTURE_MIN_FILTER,
        GLES20.GL_LINEAR,
    )
    GLES20.glTexParameteri(
        GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
        GLES20.GL_TEXTURE_MAG_FILTER,
        GLES20.GL_LINEAR,
    )

    program = ShaderProgram.createProgram(VERTEX_SHADER, FRAGMENT_SHADER)
    posAttr = GLES20.glGetAttribLocation(program, "a_Position")
    texAttr = GLES20.glGetAttribLocation(program, "a_TexCoord")
  }

  fun draw(frame: Frame) {
    if (frame.hasDisplayGeometryChanged()) {
      frame.transformCoordinates2d(
          Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES,
          quadCoords,
          Coordinates2d.TEXTURE_NORMALIZED,
          quadTexCoords,
      )
    }
    if (frame.timestamp == 0L) return

    quadCoords.position(0)
    quadTexCoords.position(0)

    GLES20.glDisable(GLES20.GL_DEPTH_TEST)
    GLES20.glDepthMask(false)

    GLES20.glUseProgram(program)
    GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)

    GLES20.glVertexAttribPointer(posAttr, 2, GLES20.GL_FLOAT, false, 0, quadCoords)
    GLES20.glVertexAttribPointer(texAttr, 2, GLES20.GL_FLOAT, false, 0, quadTexCoords)
    GLES20.glEnableVertexAttribArray(posAttr)
    GLES20.glEnableVertexAttribArray(texAttr)

    GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

    GLES20.glDisableVertexAttribArray(posAttr)
    GLES20.glDisableVertexAttribArray(texAttr)
    GLES20.glDepthMask(true)
    GLES20.glEnable(GLES20.GL_DEPTH_TEST)
  }

  companion object {
    private val QUAD_COORDS = floatArrayOf(-1f, -1f, -1f, +1f, +1f, -1f, +1f, +1f)

    private const val VERTEX_SHADER =
        """
        attribute vec4 a_Position;
        attribute vec2 a_TexCoord;
        varying vec2 v_TexCoord;
        void main() {
          gl_Position = a_Position;
          v_TexCoord = a_TexCoord;
        }
        """

    private const val FRAGMENT_SHADER =
        """
        #extension GL_OES_EGL_image_external : require
        precision mediump float;
        varying vec2 v_TexCoord;
        uniform samplerExternalOES sTexture;
        void main() {
          gl_FragColor = texture2D(sTexture, v_TexCoord);
        }
        """
  }
}
