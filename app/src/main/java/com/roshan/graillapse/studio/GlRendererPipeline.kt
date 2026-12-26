package com.roshan.graillapse.studio

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.opengl.GLUtils
import android.view.Surface
import com.roshan.graillapse.engine.AspectPreset
import com.roshan.graillapse.engine.ExportSettings
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.pow

/**
 * OpenGL ES 3.0 offscreen EGL pipeline bound directly to a MediaCodec input Surface (v5.5.0).
 * Features:
 * - Software ND-Filter (gamma-linearized energy-preserving frame-blending motion blur)
 * - 2-pass Holy Grail Deflicker + exposure trim gain
 * - Tripod Wind-Shake Micro-Stabilizer UV compensation with automatic safety crop margin
 * - Contrast, warmth / WB, subtle sharpen, vignette
 * - Aspect crop (16:9 / 9:16 / Original) + smooth Ken Burns zoom
 */
class GlRendererPipeline(
    private val inputSurface: Surface?,
    private val outputWidth: Int,
    private val outputHeight: Int
) {
    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    private var gradeProgram: Int = 0
    private var blendProgram: Int = 0

    private var quadVbo: Int = 0
    private var quadVao: Int = 0

    private var texCurrent: Int = 0
    private var texTrailA: Int = 0
    private var texTrailB: Int = 0
    private var texLut3d: Int = 0
    private var hasLut3d: Boolean = false
    private var fboTrailA: Int = 0
    private var fboTrailB: Int = 0
    private var useAAsPrev: Boolean = true
    private var hasTrailSeed: Boolean = false

    private val vertexData = floatArrayOf(
        // x, y, u, v
        -1f, -1f, 0f, 1f,
         1f, -1f, 1f, 1f,
        -1f,  1f, 0f, 0f,
         1f,  1f, 1f, 0f
    )

    init {
        initEgl()
        initGlResources()
    }

    private fun initEgl() {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(eglDisplay != EGL14.EGL_NO_DISPLAY) { "Unable to get EGL14 display" }

        val version = IntArray(2)
        check(EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) { "Unable to init EGL14" }

        val attribList = if (inputSurface != null) {
            intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
                EGLExt.EGL_RECORDABLE_ANDROID, 1,
                EGL14.EGL_NONE
            )
        } else {
            intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE
            )
        }

        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        check(
            EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, 1, numConfigs, 0) &&
                numConfigs[0] > 0 && configs[0] != null
        ) { "Unable to find RGB8888 GLES3 EGLConfig" }

        val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
        eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
        check(eglContext != EGL14.EGL_NO_CONTEXT) { "Failed to create EGL3 context" }

        eglSurface = if (inputSurface != null) {
            EGL14.eglCreateWindowSurface(eglDisplay, configs[0], inputSurface, intArrayOf(EGL14.EGL_NONE), 0)
        } else {
            val pbAttribs = intArrayOf(
                EGL14.EGL_WIDTH, outputWidth,
                EGL14.EGL_HEIGHT, outputHeight,
                EGL14.EGL_NONE
            )
            EGL14.eglCreatePbufferSurface(eglDisplay, configs[0], pbAttribs, 0)
        }
        check(eglSurface != EGL14.EGL_NO_SURFACE) { "Failed to create EGL surface" }

        check(EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) { "eglMakeCurrent failed" }
    }

    private fun initGlResources() {
        val vboBuffer: FloatBuffer = ByteBuffer.allocateDirect(vertexData.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(vertexData)
                position(0)
            }

        val vaoArr = IntArray(1)
        val vboArr = IntArray(1)
        GLES30.glGenVertexArrays(1, vaoArr, 0)
        GLES30.glGenBuffers(1, vboArr, 0)
        quadVao = vaoArr[0]
        quadVbo = vboArr[0]

        GLES30.glBindVertexArray(quadVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertexData.size * 4, vboBuffer, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, 8)
        GLES30.glBindVertexArray(0)

        blendProgram = createProgram(VERTEX_SHADER, BLEND_FRAGMENT_SHADER)
        gradeProgram = createProgram(VERTEX_SHADER, GRADE_FRAGMENT_SHADER)

        texCurrent = createTexture(outputWidth, outputHeight, allocate = false)
        texTrailA = createTexture(outputWidth, outputHeight, allocate = true)
        texTrailB = createTexture(outputWidth, outputHeight, allocate = true)
        texLut3d = createLut3dPlaceholder()
        fboTrailA = createFbo(texTrailA)
        fboTrailB = createFbo(texTrailB)
    }

    fun loadLut(lutData: CubeLutData?) {
        if (lutData == null || lutData.size < 2) {
            hasLut3d = false
            return
        }
        lutData.rgbaBytes.position(0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, texLut3d)
        GLES30.glTexImage3D(
            GLES30.GL_TEXTURE_3D,
            0,
            GLES30.GL_RGBA,
            lutData.size,
            lutData.size,
            lutData.size,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            lutData.rgbaBytes
        )
        hasLut3d = true
    }

    private fun createLut3dPlaceholder(): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, id)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_R, GLES30.GL_CLAMP_TO_EDGE)
        val identity = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder()).apply {
            put(0.toByte()); put(0.toByte()); put(0.toByte()); put(0xFF.toByte()); position(0)
        }
        GLES30.glTexImage3D(
            GLES30.GL_TEXTURE_3D, 0, GLES30.GL_RGBA, 1, 1, 1, 0,
            GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, identity
        )
        return id
    }

    fun renderFrame(
        bitmap: Bitmap,
        deflickerEv: Float,
        settings: ExportSettings,
        normalizedProgress: Float,
        presentationTimeNs: Long,
        stabOffsetX: Float = 0f,
        stabOffsetY: Float = 0f,
        trailWeightOverride: Float? = null
    ) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texCurrent)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)

        val srcAspect = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat()
        val dstAspect = outputWidth.toFloat() / outputHeight.coerceAtLeast(1).toFloat()

        // Step 1: Software ND-Filter / motion-blur accumulation pass into ping-pong FBO
        val prevTex = if (useAAsPrev) texTrailA else texTrailB
        val targetFbo = if (useAAsPrev) fboTrailB else fboTrailA
        val targetTex = if (useAAsPrev) texTrailB else texTrailA

        val requestedTrail = trailWeightOverride ?: settings.motionBlurTrail
        val trailWeight = if (!hasTrailSeed) 0f else requestedTrail.coerceIn(0f, 0.92f)
        hasTrailSeed = true

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, targetFbo)
        GLES30.glViewport(0, 0, outputWidth, outputHeight)
        GLES30.glUseProgram(blendProgram)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texCurrent)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(blendProgram, "uCurrent"), 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, prevTex)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(blendProgram, "uPrevious"), 1)

        GLES30.glUniform1f(GLES30.glGetUniformLocation(blendProgram, "uTrailWeight"), trailWeight)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(blendProgram, "uStarTrailMode"), if (settings.starTrailLightenBlend) 1 else 0)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(blendProgram, "uLinearNdBlur"), if (settings.softwareNdLinearBlend) 1 else 0)

        GLES30.glBindVertexArray(quadVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        // Step 2: Color grade, deflicker gain, wind-shake stabilization, sharpen, vignette, 3D LUT, aspect crop
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, outputWidth, outputHeight)
        GLES30.glUseProgram(gradeProgram)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, targetTex)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(gradeProgram, "uTex"), 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, texLut3d)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(gradeProgram, "uLut"), 2)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(gradeProgram, "uUseLut"), if (hasLut3d && settings.lutStrength > 0.01f) 1 else 0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(gradeProgram, "uLutStrength"), settings.lutStrength.coerceIn(0f, 1f))

        val totalGain = 2.0.pow((deflickerEv + settings.exposureTrimEv).toDouble()).toFloat()
        val cropScaleX: Float
        val cropScaleY: Float
        if (settings.aspectPreset == AspectPreset.ORIGINAL) {
            cropScaleX = 1f
            cropScaleY = 1f
        } else if (srcAspect > dstAspect) {
            cropScaleX = dstAspect / srcAspect
            cropScaleY = 1f
        } else {
            cropScaleX = 1f
            cropScaleY = srcAspect / dstAspect
        }

        val stabMarginZoom = if (settings.stabilizeWindShake) 1.07f else 1.0f
        val kbZoom = (1f + (settings.kenBurnsZoom.coerceIn(0f, 0.2f) * normalizedProgress)) * stabMarginZoom

        GLES30.glUniform1f(GLES30.glGetUniformLocation(gradeProgram, "uGain"), totalGain)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(gradeProgram, "uContrast"), settings.contrast.coerceIn(0.6f, 1.6f))
        GLES30.glUniform1f(GLES30.glGetUniformLocation(gradeProgram, "uWarmth"), settings.warmth.coerceIn(-0.4f, 0.4f))
        GLES30.glUniform1f(GLES30.glGetUniformLocation(gradeProgram, "uSharpen"), settings.sharpen.coerceIn(0f, 0.8f))
        GLES30.glUniform1f(GLES30.glGetUniformLocation(gradeProgram, "uVignette"), settings.vignette.coerceIn(0f, 0.7f))
        GLES30.glUniform2f(GLES30.glGetUniformLocation(gradeProgram, "uTexel"), 1f / outputWidth, 1f / outputHeight)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(gradeProgram, "uUvScale"), cropScaleX / kbZoom, cropScaleY / kbZoom)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(gradeProgram, "uStabOffset"), stabOffsetX, stabOffsetY)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glBindVertexArray(0)

        if (inputSurface != null) {
            EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, presentationTimeNs)
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)
        } else {
            GLES30.glFinish()
        }

        useAAsPrev = !useAAsPrev
    }

    private var proxyReadbackBuf: ByteBuffer? = null
    private var proxyRgbaBytes: ByteArray? = null
    private var proxyPixels: IntArray? = null
    @Volatile private var released: Boolean = false

    fun renderProxyBitmap(
        bitmap: Bitmap,
        deflickerEv: Float,
        settings: ExportSettings,
        normalizedProgress: Float,
        stabOffsetX: Float = 0f,
        stabOffsetY: Float = 0f,
        resetTrail: Boolean = false
    ): Bitmap {
        check(!released && eglDisplay != EGL14.EGL_NO_DISPLAY) { "GlRendererPipeline already released" }
        if (resetTrail) hasTrailSeed = false
        renderFrame(
            bitmap = bitmap,
            deflickerEv = deflickerEv,
            settings = settings,
            normalizedProgress = normalizedProgress,
            presentationTimeNs = 0L,
            stabOffsetX = stabOffsetX,
            stabOffsetY = stabOffsetY
        )
        val byteCount = outputWidth * outputHeight * 4
        val buf = proxyReadbackBuf?.takeIf { it.capacity() == byteCount }
            ?: ByteBuffer.allocateDirect(byteCount).order(ByteOrder.nativeOrder()).also { proxyReadbackBuf = it }
        buf.clear()
        GLES30.glReadPixels(0, 0, outputWidth, outputHeight, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf)
        buf.rewind()

        val rgba = proxyRgbaBytes?.takeIf { it.size == byteCount }
            ?: ByteArray(byteCount).also { proxyRgbaBytes = it }
        buf.get(rgba)

        val pxCount = outputWidth * outputHeight
        val outPixels = proxyPixels?.takeIf { it.size == pxCount }
            ?: IntArray(pxCount).also { proxyPixels = it }
        for (y in 0 until outputHeight) {
            val srcRow = (outputHeight - 1 - y) * outputWidth
            val dstRow = y * outputWidth
            for (x in 0 until outputWidth) {
                val bi = (srcRow + x) * 4
                val r = rgba[bi].toInt() and 0xFF
                val g = rgba[bi + 1].toInt() and 0xFF
                val b = rgba[bi + 2].toInt() and 0xFF
                outPixels[dstRow + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        val out8888 = Bitmap.createBitmap(outPixels, outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
        return try {
            out8888.copy(Bitmap.Config.RGB_565, false)
        } finally {
            out8888.recycle()
        }
    }

    /**
     * Releases GL and EGL resources in strict google/grafika order (Apache 2.0):
     * 1. Make context current (if still valid) to delete textures/FBOs/VBOs/programs.
     * 2. Detach surface & context (EGL_NO_SURFACE / EGL_NO_CONTEXT).
     * 3. Destroy EGLSurface, EGLContext, releaseThread, and terminate EGLDisplay.
     */
    fun release() {
        if (released) return
        released = true
        runCatching {
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                if (eglSurface != EGL14.EGL_NO_SURFACE && eglContext != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
                    val texList = intArrayOf(texCurrent, texTrailA, texTrailB, texLut3d).filter { it != 0 }.toIntArray()
                    if (texList.isNotEmpty()) GLES30.glDeleteTextures(texList.size, texList, 0)
                    val fboList = intArrayOf(fboTrailA, fboTrailB).filter { it != 0 }.toIntArray()
                    if (fboList.isNotEmpty()) GLES30.glDeleteFramebuffers(fboList.size, fboList, 0)
                    if (quadVbo != 0) GLES30.glDeleteBuffers(1, intArrayOf(quadVbo), 0)
                    if (quadVao != 0) GLES30.glDeleteVertexArrays(1, intArrayOf(quadVao), 0)
                    if (blendProgram != 0) GLES30.glDeleteProgram(blendProgram)
                    if (gradeProgram != 0) GLES30.glDeleteProgram(gradeProgram)
                }

                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, eglSurface)
                if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
                EGL14.eglReleaseThread()
                EGL14.eglTerminate(eglDisplay)
            }
        }
        texCurrent = 0
        texTrailA = 0
        texTrailB = 0
        texLut3d = 0
        fboTrailA = 0
        fboTrailB = 0
        quadVbo = 0
        quadVao = 0
        blendProgram = 0
        gradeProgram = 0
        proxyReadbackBuf = null
        proxyRgbaBytes = null
        proxyPixels = null
        eglDisplay = EGL14.EGL_NO_DISPLAY
        eglContext = EGL14.EGL_NO_CONTEXT
        eglSurface = EGL14.EGL_NO_SURFACE
    }

    private fun createTexture(w: Int, h: Int, allocate: Boolean): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        if (allocate) {
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D,
                0,
                GLES30.GL_RGBA,
                w,
                h,
                0,
                GLES30.GL_RGBA,
                GLES30.GL_UNSIGNED_BYTE,
                null
            )
        }
        return id
    }

    private fun createFbo(texId: Int): Int {
        val ids = IntArray(1)
        GLES30.glGenFramebuffers(1, ids, 0)
        val fbo = ids[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER,
            GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D,
            texId,
            0
        )
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        return fbo
    }

    private fun createProgram(vsCode: String, fsCode: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsCode)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsCode)
        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vs)
        GLES30.glAttachShader(program, fs)
        GLES30.glLinkProgram(program)
        val status = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, status, 0)
        check(status[0] != 0) { "GL link error: ${GLES30.glGetProgramInfoLog(program)}" }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return program
    }

    private fun compileShader(type: Int, code: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, code)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        check(status[0] != 0) { "GL compile error: ${GLES30.glGetShaderInfoLog(shader)}" }
        return shader
    }

    companion object {
        private const val VERTEX_SHADER = """#version 300 es
            layout(location = 0) in vec2 aPos;
            layout(location = 1) in vec2 aUv;
            out vec2 vUv;
            void main() {
                vUv = aUv;
                gl_Position = vec4(aPos, 0.0, 1.0);
            }
        """

        private const val BLEND_FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            in vec2 vUv;
            uniform sampler2D uCurrent;
            uniform sampler2D uPrevious;
            uniform float uTrailWeight;
            uniform int uStarTrailMode;
            uniform int uLinearNdBlur;
            out vec4 fragColor;
            void main() {
                vec3 cur = texture(uCurrent, vUv).rgb;
                vec3 prev = texture(uPrevious, vec2(vUv.x, 1.0 - vUv.y)).rgb;
                vec3 blended;
                if (uStarTrailMode == 1) {
                    blended = max(cur, prev * max(uTrailWeight, 0.88));
                } else if (uLinearNdBlur == 1 && uTrailWeight > 0.01) {
                    // Software ND-Filter: gamma-linearized energy-preserving shutter blur
                    vec3 curLin = cur * cur;
                    vec3 prevLin = prev * prev;
                    blended = sqrt(clamp(mix(curLin, prevLin, uTrailWeight), 0.0, 1.0));
                } else {
                    blended = mix(cur, prev, uTrailWeight);
                }
                fragColor = vec4(blended, 1.0);
            }
        """

        private const val GRADE_FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            precision mediump sampler3D;
            in vec2 vUv;
            uniform sampler2D uTex;
            uniform sampler3D uLut;
            uniform int uUseLut;
            uniform float uLutStrength;
            uniform float uGain;
            uniform float uContrast;
            uniform float uWarmth;
            uniform float uSharpen;
            uniform float uVignette;
            uniform vec2 uTexel;
            uniform vec2 uUvScale;
            uniform vec2 uStabOffset;
            out vec4 fragColor;
            void main() {
                vec2 centered = (vUv - 0.5) * uUvScale + 0.5 + uStabOffset;
                vec2 uv = clamp(vec2(centered.x, 1.0 - centered.y), vec2(0.001), vec2(0.999));
                vec3 c = texture(uTex, uv).rgb;

                if (uSharpen > 0.01) {
                    vec3 n = texture(uTex, uv + vec2(0.0, uTexel.y)).rgb;
                    vec3 s = texture(uTex, uv - vec2(0.0, uTexel.y)).rgb;
                    vec3 e = texture(uTex, uv + vec2(uTexel.x, 0.0)).rgb;
                    vec3 w = texture(uTex, uv - vec2(uTexel.x, 0.0)).rgb;
                    vec3 blur = (n + s + e + w) * 0.25;
                    c = c + (c - blur) * uSharpen;
                }

                c *= uGain;
                c = (c - 0.5) * uContrast + 0.5;
                c.r += uWarmth * 0.14;
                c.b -= uWarmth * 0.14;
                c = clamp(c, 0.0, 1.0);

                if (uUseLut == 1) {
                    vec3 lutColor = texture(uLut, c).rgb;
                    c = mix(c, lutColor, uLutStrength);
                }

                if (uVignette > 0.01) {
                    float dist = distance(vUv, vec2(0.5, 0.5));
                    float vig = smoothstep(0.38, 0.90, dist);
                    c *= (1.0 - vig * uVignette);
                }

                fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
            }
        """
    }
}
