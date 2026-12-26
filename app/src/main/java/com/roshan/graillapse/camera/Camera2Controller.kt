package com.roshan.graillapse.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.camera2.params.RggbChannelVector
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.DngCreator
import android.hardware.camera2.TotalCaptureResult
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

data class CaptureFrameResult(
    val jpegBytes: ByteArray,
    val dngBytes: ByteArray?,
    val timestampNs: Long,
    val actualExposureNs: Long,
    val actualIso: Int,
    val measuredLuma: Float,
    val highClipPct: Float = 0f,
    val lowClipPct: Float = 0f
)

/**
 * Low-level Camera2 controller with:
 * - Strict manual lock (AE_MODE_OFF, AF_MODE_OFF, AWB_LOCK)
 * - Live TextureView preview + real-time YUV_420_888 LumaMeter + 24-bin histogram stream
 * - Actual captured JPEG metering when exposure > 0.5s (for accurate night/astro ramping)
 * - Burst-safe single-shot JPEG (+ optional DNG) capture
 */
class Camera2Controller(private val context: Context) {

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private var bgThread: HandlerThread? = null
    private var bgHandler: Handler? = null

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var previewSurface: Surface? = null
    private var surfaceTexture: SurfaceTexture? = null
    private var jpegReader: ImageReader? = null
    private var yuvReader: ImageReader? = null
    private var rawReader: ImageReader? = null
    private var characteristics: CameraCharacteristics? = null

    private var activeLens: CameraLensInfo? = null
    @Volatile private var currentExposureNs: Long = 10_000_000L
    @Volatile private var currentIso: Int = 100
    @Volatile private var currentFocusDist: Float = 0f
    @Volatile private var awbLocked: Boolean = false
    @Volatile private var wbKelvin: Int = 0
    @Volatile private var aeAutoMode: Boolean = true // Native-camera-style Live AE on launch
    @Volatile private var afAutoMode: Boolean = true // Native-camera-style Continuous AF on launch
    @Volatile private var overrideDisplayRotation: Int? = null

    fun setDisplayRotation(rotation: Int) {
        overrideDisplayRotation = rotation
    }

    private fun computeJpegOrientation(lens: CameraLensInfo): Int {
        val displayRotation = overrideDisplayRotation ?: runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                context.display?.rotation
            } else null
        }.getOrNull() ?: runCatching {
            @Suppress("DEPRECATION")
            (context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager)
                .defaultDisplay?.rotation
        }.getOrNull() ?: Surface.ROTATION_0
        val displayDegrees = when (displayRotation) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
        return if (lens.facing == CameraCharacteristics.LENS_FACING_FRONT) {
            (lens.sensorOrientation + displayDegrees) % 360
        } else {
            (lens.sensorOrientation - displayDegrees + 360) % 360
        }
    }

    fun setAutoFocus(enabled: Boolean) {
        afAutoMode = enabled
        updatePreviewRequest()
    }

    fun isAutoFocus(): Boolean = afAutoMode

    fun triggerTapToFocus(normX: Float, normY: Float) {
        val session = captureSession ?: return
        val device = cameraDevice ?: return
        val surf = previewSurface ?: return
        val lens = activeLens ?: return
        val chars = characteristics ?: return
        val handler = bgHandler ?: return
        afAutoMode = true
        aeAutoMode = true // Adjust exposure live to the tapped spot like native camera
        _isAutoExposure.value = true

        handler.post {
            runCatching {
                val activeRect = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return@runCatching
                val halfW = (activeRect.width() * 0.10f).toInt().coerceAtLeast(50)
                val halfH = (activeRect.height() * 0.10f).toInt().coerceAtLeast(50)
                val cx = (normX.coerceIn(0.05f, 0.95f) * activeRect.width()).toInt()
                val cy = (normY.coerceIn(0.05f, 0.95f) * activeRect.height()).toInt()
                val left = (cx - halfW).coerceIn(0, activeRect.width() - halfW * 2)
                val top = (cy - halfH).coerceIn(0, activeRect.height() - halfH * 2)
                val meterRect = MeteringRectangle(left, top, halfW * 2, halfH * 2, MeteringRectangle.METERING_WEIGHT_MAX)
                val regionArr = arrayOf(meterRect)

                // Repeating preview keeps spot AE metering locked smoothly on the tapped area
                val repReq = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                    addTarget(surf)
                    yuvReader?.surface?.let { addTarget(it) }
                    applyManualControls(this, lens, isStillCapture = false)
                    set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                    set(CaptureRequest.CONTROL_AE_REGIONS, regionArr)
                    set(CaptureRequest.CONTROL_AF_REGIONS, regionArr)
                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                    set(CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER, CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER_IDLE)
                }
                session.setRepeatingRequest(
                    repReq.build(),
                    object : CameraCaptureSession.CaptureCallback() {
                        override fun onCaptureCompleted(
                            session: CameraCaptureSession,
                            request: CaptureRequest,
                            result: TotalCaptureResult
                        ) {
                            recordLiveAeReading(result)
                        }
                    },
                    handler
                )

                // One-shot AF trigger for instant crisp lock on tapped subject
                val afTriggerReq = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                    addTarget(surf)
                    yuvReader?.surface?.let { addTarget(it) }
                    applyManualControls(this, lens, isStillCapture = false)
                    set(CaptureRequest.CONTROL_AE_REGIONS, regionArr)
                    set(CaptureRequest.CONTROL_AF_REGIONS, regionArr)
                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_AUTO)
                    set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_START)
                }
                session.capture(afTriggerReq.build(), null, handler)
            }.onFailure { e ->
                Log.w("GrailCam2", "Tap-to-focus + spot AE failed: ${e.message}")
            }
        }
    }

    private val _liveExposureNs = MutableStateFlow(0L)
    val liveExposureNs: StateFlow<Long> = _liveExposureNs.asStateFlow()
    private val _liveIso = MutableStateFlow(0)
    val liveIso: StateFlow<Int> = _liveIso.asStateFlow()
    private val _isAutoExposure = MutableStateFlow(true)
    val isAutoExposureFlow: StateFlow<Boolean> = _isAutoExposure.asStateFlow()

    private val latestAeExpNs = AtomicLong(0L)
    private val latestAeIso = AtomicInteger(0)
    private val lastAeUiEmitMs = AtomicLong(0L)
    private val latestLiveWbGains = AtomicReference<RggbChannelVector?>(null)
    @Volatile private var lockedLiveWbGains: RggbChannelVector? = null
    private val _isWbLocked = MutableStateFlow(false)
    val isWbLockedFlow: StateFlow<Boolean> = _isWbLocked.asStateFlow()
    private val _wbKelvinFlow = MutableStateFlow(0)
    val wbKelvinFlow: StateFlow<Int> = _wbKelvinFlow.asStateFlow()

    private fun recordLiveAeReading(result: TotalCaptureResult) {
        val exp = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: 0L
        val iso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: 0
        if (exp > 0L) latestAeExpNs.set(exp)
        if (iso > 0) latestAeIso.set(iso)

        result.get(CaptureResult.COLOR_CORRECTION_GAINS)?.let { gains ->
            if (gains.red > 0f && gains.greenEven > 0f && gains.blue > 0f) {
                latestLiveWbGains.set(gains)
            }
        }

        if (exp <= 0L && iso <= 0) return

        val now = android.os.SystemClock.elapsedRealtime()
        val prev = lastAeUiEmitMs.get()
        if (now - prev >= 110L && lastAeUiEmitMs.compareAndSet(prev, now)) {
            if (exp > 0L) _liveExposureNs.value = exp
            if (iso > 0) _liveIso.value = iso
        }
    }

    fun readLatestLiveAe(): Pair<Long, Int>? {
        val exp = latestAeExpNs.get()
        val iso = latestAeIso.get()
        return if (exp > 0L && iso > 0) exp to iso else null
    }

    /**
     * Bumpless Auto -> Manual handoff:
     * Seeds BOTH currentExposureNs and currentIso directly from latest valid AE TotalCaptureResult,
     * strictly clamped to sensor limits (and optional ASTRO max cap), before switching to CONTROL_AE_MODE_OFF.
     * Returns null if cold start has not yet produced a valid AE reading (keeps AE active).
     */
    fun handoffAutoToManual(astroMaxCapNs: Long? = null): Pair<Long, Int>? {
        val lens = activeLens ?: return null
        val (rawExp, rawIso) = readLatestLiveAe() ?: return null
        val maxExp = minOf(lens.maxExposureNs, astroMaxCapNs ?: Long.MAX_VALUE).coerceAtLeast(lens.minExposureNs)
        val clampedExp = rawExp.coerceIn(lens.minExposureNs, maxExp)
        val clampedIso = rawIso.coerceIn(lens.minIso, lens.maxIso)

        currentExposureNs = clampedExp
        currentIso = clampedIso
        aeAutoMode = false
        _isAutoExposure.value = false
        _liveExposureNs.value = clampedExp
        _liveIso.value = clampedIso
        updatePreviewRequest()
        return clampedExp to clampedIso
    }

    /**
     * Bumpless 1-tap White Balance Lock:
     * Captures the active AWB RggbChannelVector from TotalCaptureResult and locks
     * CONTROL_AWB_MODE_OFF + COLOR_CORRECTION_MODE_TRANSFORM_MATRIX with zero color jump.
     */
    fun lockLiveWhiteBalance(): Boolean {
        val liveGains = lockedLiveWbGains ?: latestLiveWbGains.get() ?: return false
        lockedLiveWbGains = liveGains
        awbLocked = true
        wbKelvin = 0
        _wbKelvinFlow.value = 0
        _isWbLocked.value = true
        updatePreviewRequest()
        return true
    }

    fun unlockAutoWhiteBalance() {
        lockedLiveWbGains = null
        awbLocked = false
        wbKelvin = 0
        _wbKelvinFlow.value = 0
        _isWbLocked.value = false
        updatePreviewRequest()
    }

    fun setWhiteBalanceKelvin(kelvin: Int) {
        if (kelvin in 2500..8500) {
            wbKelvin = kelvin
            lockedLiveWbGains = null
            awbLocked = true
            _wbKelvinFlow.value = kelvin
            _isWbLocked.value = true
        } else {
            wbKelvin = 0
            lockedLiveWbGains = null
            awbLocked = false
            _wbKelvinFlow.value = 0
            _isWbLocked.value = false
        }
        updatePreviewRequest()
    }

    private fun kelvinToRggb(kelvin: Int): RggbChannelVector {
        val temp = kelvin.coerceIn(2500, 8500) / 100.0
        val r: Double
        val g: Double
        val b: Double
        if (temp <= 66.0) {
            r = 255.0
            g = 99.4708025861 * kotlin.math.ln(temp) - 161.1195681661
            b = if (temp <= 19.0) 0.0 else 138.5177312231 * kotlin.math.ln(temp - 10.0) - 305.0447927307
        } else {
            r = 329.698727446 * Math.pow(temp - 60.0, -0.1332047592)
            g = 288.1221695283 * Math.pow(temp - 60.0, -0.0755148492)
            b = 255.0
        }
        val rc = r.coerceIn(10.0, 255.0)
        val gc = g.coerceIn(10.0, 255.0)
        val bc = b.coerceIn(10.0, 255.0)
        // Normalize relative to green so luminance stays stable while color temperature shifts
        val rGain = (gc / rc * 1.6).coerceIn(0.8, 3.2).toFloat()
        val bGain = (gc / bc * 1.6).coerceIn(0.8, 3.2).toFloat()
        return RggbChannelVector(rGain, 1.0f, 1.0f, bGain)
    }

    fun setAutoExposure(enabled: Boolean) {
        aeAutoMode = enabled
        _isAutoExposure.value = enabled
        updatePreviewRequest()
    }

    fun isAutoExposure(): Boolean = aeAutoMode
    private val previewUpdateQueued = AtomicBoolean(false)
    private val _actualFocusDiopters = MutableStateFlow(0f)
    val actualFocusDiopters: StateFlow<Float> = _actualFocusDiopters.asStateFlow()
    private val _lastFocusError = MutableStateFlow<String?>(null)
    val lastFocusError: StateFlow<String?> = _lastFocusError.asStateFlow()
    private var jpegQuality: Int = 95
    private var meterZone: MeterZone = MeterZone.SKY

    private val _liveLuma = MutableStateFlow(0f)
    val liveLuma: StateFlow<Float> = _liveLuma.asStateFlow()

    private val _liveHistogram = MutableStateFlow(IntArray(24))
    val liveHistogram: StateFlow<IntArray> = _liveHistogram.asStateFlow()

    private val _liveRgbHistogram = MutableStateFlow<RgbHistogramData?>(null)
    val liveRgbHistogram: StateFlow<RgbHistogramData?> = _liveRgbHistogram.asStateFlow()
    @Volatile private var rgbHistogramEnabled: Boolean = false

    fun setRgbHistogramEnabled(enabled: Boolean) {
        rgbHistogramEnabled = enabled
        if (!enabled) _liveRgbHistogram.value = null
    }

    private val _isOpen = MutableStateFlow(false)
    val isOpen: StateFlow<Boolean> = _isOpen.asStateFlow()

    private val lastMeterTimestampNs = AtomicReference(0L)
    private val pendingCapture = AtomicReference<PendingShot?>(null)

    private data class PendingShot(
        val deferred: CompletableDeferred<CaptureFrameResult>,
        val requestedExpNs: Long,
        val requestedIso: Int,
        val lumaSnapshot: Float,
        var jpegBytes: ByteArray? = null,
        var dngBytes: ByteArray? = null,
        var result: TotalCaptureResult? = null,
        val expectRaw: Boolean
    )

    fun setMeterZone(zone: MeterZone) {
        meterZone = zone
    }

    private fun ensureThread() {
        val current = bgThread
        if (current == null) {
            val thread = HandlerThread("GrailLapseCamera2").apply { start() }
            bgThread = thread
            bgHandler = Handler(thread.looper)
        }
    }

    @SuppressLint("MissingPermission")
    fun openCamera(
        lens: CameraLensInfo,
        texture: SurfaceTexture,
        exposureNs: Long,
        iso: Int,
        focusDiopters: Float,
        lockAwb: Boolean,
        enableRaw: Boolean,
        onError: (String) -> Unit = {}
    ) {
        closeCamera()
        ensureThread()

        activeLens = lens
        surfaceTexture = texture
        latestAeExpNs.set(0L)
        latestAeIso.set(0)
        lastAeUiEmitMs.set(0L)
        latestLiveWbGains.set(null)
        lockedLiveWbGains = null
        _isWbLocked.value = lockAwb || wbKelvin in 2500..8500
        _wbKelvinFlow.value = wbKelvin
        _liveExposureNs.value = 0L
        _liveIso.value = 0
        currentExposureNs = exposureNs.coerceIn(lens.minExposureNs, lens.maxExposureNs)
        currentIso = iso.coerceIn(lens.minIso, lens.maxIso)
        currentFocusDist = focusDiopters.coerceIn(0f, lens.minFocusDistanceDiopters)
        awbLocked = lockAwb

        runCatching {
            characteristics = cameraManager.getCameraCharacteristics(lens.cameraId)
            cameraManager.openCamera(
                lens.cameraId,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        cameraDevice = camera
                        _isOpen.value = true
                        createSession(lens, texture, enableRaw, onError)
                    }

                    override fun onDisconnected(camera: CameraDevice) = closeCamera()

                    override fun onError(camera: CameraDevice, error: Int) {
                        onError("Camera2 error code: $error")
                        closeCamera()
                    }
                },
                bgHandler
            )
        }.onFailure { err ->
            onError(err.message ?: "Unable to open camera")
        }
    }

    private fun createSession(
        lens: CameraLensInfo,
        texture: SurfaceTexture,
        enableRaw: Boolean,
        onError: (String) -> Unit
    ) {
        val device = cameraDevice ?: return
        texture.setDefaultBufferSize(lens.previewSize.width, lens.previewSize.height)
        previewSurface = Surface(texture)

        yuvReader = ImageReader.newInstance(
            lens.previewSize.width / 2,
            lens.previewSize.height / 2,
            ImageFormat.YUV_420_888,
            2
        ).apply {
            setOnImageAvailableListener({ reader ->
                val img = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    val now = System.nanoTime()
                    if (now - lastMeterTimestampNs.get() > 195_000_000L) {
                        lastMeterTimestampNs.set(now)
                        val reading = LumaMeter.measureTrimmedMeanY(img, sampleStep = 6, zone = meterZone)
                        if (kotlin.math.abs(reading.trimmedMeanY - _liveLuma.value) >= 1.5f) {
                            _liveLuma.value = reading.trimmedMeanY
                        }
                        if (!reading.bins24.contentEquals(_liveHistogram.value)) {
                            _liveHistogram.value = reading.bins24
                        }
                        if (rgbHistogramEnabled) {
                            LumaMeter.measureRgbHistogram(img, sampleStep = 8)?.let { rgbHist ->
                                _liveRgbHistogram.value = rgbHist
                            }
                        }
                    }
                } finally {
                    img.close()
                }
            }, bgHandler)
        }

        jpegReader = ImageReader.newInstance(
            lens.maxJpegSize.width,
            lens.maxJpegSize.height,
            ImageFormat.JPEG,
            2
        ).apply {
            setOnImageAvailableListener({ reader ->
                val img = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    val buffer = img.planes[0].buffer
                    val bytes = ByteArray(buffer.remaining())
                    buffer.get(bytes)
                    val shot = pendingCapture.get()
                    if (shot != null) {
                        shot.jpegBytes = bytes
                        tryCompleteShot(shot)
                    }
                } finally {
                    img.close()
                }
            }, bgHandler)
        }

        val localPreview = previewSurface ?: return
        val localYuv = yuvReader ?: return
        val localJpeg = jpegReader ?: return
        val outputs = mutableListOf(localPreview, localYuv.surface, localJpeg.surface)

        if (enableRaw && lens.supportsRaw) {
            val streamMap = characteristics?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val rawSize = streamMap?.getOutputSizes(ImageFormat.RAW_SENSOR)
                ?.maxByOrNull { it.width.toLong() * it.height.toLong() }
            if (rawSize != null) {
                val createdRaw = ImageReader.newInstance(rawSize.width, rawSize.height, ImageFormat.RAW_SENSOR, 2).apply {
                    setOnImageAvailableListener({ reader ->
                        val img = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                        try {
                            val shot = pendingCapture.get()
                            val res = shot?.result
                            val chars = characteristics
                            if (shot != null && res != null && chars != null) {
                                val baos = ByteArrayOutputStream()
                                DngCreator(chars, res).use { creator -> creator.writeImage(baos, img) }
                                shot.dngBytes = baos.toByteArray()
                                tryCompleteShot(shot)
                            }
                        } catch (_: Throwable) {
                            pendingCapture.get()?.let { tryCompleteShot(it, forceNoRaw = true) }
                        } finally {
                            img.close()
                        }
                    }, bgHandler)
                }
                rawReader = createdRaw
                outputs.add(createdRaw.surface)
            }
        }

        runCatching {
            @Suppress("DEPRECATION")
            device.createCaptureSession(
                outputs,
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        captureSession = session
                        updatePreviewRequest()
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        onError("Camera2 session configuration failed.")
                    }
                },
                bgHandler
            )
        }.onFailure { err ->
            onError(err.message ?: "Failed to create capture session")
        }
    }

    fun getActiveLens(): CameraLensInfo? = activeLens
    fun getCurrentExposureNs(): Long = currentExposureNs
    fun getCurrentIso(): Int = currentIso
    fun getCurrentFocusDiopters(): Float = currentFocusDist

    fun prepareForProCamCapture(
        exposureNs: Long,
        iso: Int,
        focusDiopters: Float? = null,
        wbKelvinOverride: Int? = null,
        lockAwb: Boolean = true
    ) {
        val lens = activeLens ?: return
        aeAutoMode = false
        _isAutoExposure.value = false
        afAutoMode = false
        awbLocked = lockAwb
        if (wbKelvinOverride != null) {
            wbKelvin = if (wbKelvinOverride in 2500..8500) wbKelvinOverride else 0
            lockedLiveWbGains = null
            _wbKelvinFlow.value = wbKelvin
        }
        _isWbLocked.value = lockAwb || wbKelvin in 2500..8500
        currentExposureNs = exposureNs.coerceIn(lens.minExposureNs, lens.maxExposureNs)
        currentIso = iso.coerceIn(lens.minIso, lens.maxIso)
        if (focusDiopters != null) {
            val maxD = if (lens.minFocusDistanceDiopters > 0f) lens.minFocusDistanceDiopters else 10.0f
            currentFocusDist = focusDiopters.coerceIn(0f, maxD)
        }
        updatePreviewRequest()
    }

    fun resumeAutoPreview() {
        aeAutoMode = true
        _isAutoExposure.value = true
        afAutoMode = true
        awbLocked = false
        wbKelvin = 0
        lockedLiveWbGains = null
        _wbKelvinFlow.value = 0
        _isWbLocked.value = false
        updatePreviewRequest()
    }

    fun stopRepeatingPreview() {
        val handler = bgHandler ?: return
        handler.post {
            runCatching { captureSession?.stopRepeating() }
        }
    }

    fun updateManualParams(
        exposureNs: Long,
        iso: Int,
        focusDiopters: Float? = null,
        lockAwb: Boolean? = null
    ) {
        val lens = activeLens ?: return
        currentExposureNs = exposureNs.coerceIn(lens.minExposureNs, lens.maxExposureNs)
        currentIso = iso.coerceIn(lens.minIso, lens.maxIso)
        if (focusDiopters != null) {
            val maxD = if (lens.minFocusDistanceDiopters > 0f) lens.minFocusDistanceDiopters else 10.0f
            currentFocusDist = focusDiopters.coerceIn(0f, maxD)
        }
        if (lockAwb != null) awbLocked = lockAwb
        updatePreviewRequest()
    }

    private fun updatePreviewRequest() {
        val handler = bgHandler ?: return
        if (!previewUpdateQueued.compareAndSet(false, true)) return
        handler.post {
            previewUpdateQueued.set(false)
            val device = cameraDevice ?: return@post
            val session = captureSession ?: return@post
            val prevSurface = previewSurface ?: return@post
            val yuvSurface = yuvReader?.surface ?: return@post
            val lens = activeLens ?: return@post

            runCatching {
                val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                    addTarget(prevSurface)
                    addTarget(yuvSurface)
                    applyManualControls(this, lens, isStillCapture = false)
                }
                session.setRepeatingRequest(
                    builder.build(),
                    object : CameraCaptureSession.CaptureCallback() {
                        override fun onCaptureCompleted(
                            session: CameraCaptureSession,
                            request: CaptureRequest,
                            result: TotalCaptureResult
                        ) {
                            result.get(CaptureResult.LENS_FOCUS_DISTANCE)?.let { hwDist ->
                                _actualFocusDiopters.value = hwDist
                            }
                            recordLiveAeReading(result)
                        }
                    },
                    handler
                )
                _lastFocusError.value = null
            }.onFailure { err ->
                Log.e("GrailLapseMF", "setRepeatingRequest failed: ${err.message}", err)
                _lastFocusError.value = err.message ?: err.javaClass.simpleName
            }
        }
    }

    suspend fun captureSingleFrame(
        exposureNs: Long,
        iso: Int,
        captureRaw: Boolean,
        refreshPreview: Boolean = true
    ): CaptureFrameResult {
        val device = cameraDevice ?: error("Camera not open")
        val session = captureSession ?: error("Capture session not ready")
        val jpegSurface = jpegReader?.surface ?: error("JPEG surface unavailable")
        val lens = activeLens ?: error("No active lens")

        currentExposureNs = exposureNs.coerceIn(lens.minExposureNs, lens.maxExposureNs)
        currentIso = iso.coerceIn(lens.minIso, lens.maxIso)

        if (!refreshPreview && currentExposureNs >= 1_000_000_000L) {
            runCatching { session.stopRepeating() }
        }

        val expectRaw = captureRaw && rawReader != null && lens.supportsRaw
        val deferred = CompletableDeferred<CaptureFrameResult>()
        val shot = PendingShot(
            deferred = deferred,
            requestedExpNs = currentExposureNs,
            requestedIso = currentIso,
            lumaSnapshot = _liveLuma.value,
            expectRaw = expectRaw
        )
        pendingCapture.set(shot)

        val req = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
            addTarget(jpegSurface)
            if (expectRaw) rawReader?.surface?.let { addTarget(it) }
            applyManualControls(this, lens, isStillCapture = true)
            set(CaptureRequest.JPEG_QUALITY, jpegQuality.toByte())
            set(CaptureRequest.JPEG_ORIENTATION, computeJpegOrientation(lens))
        }.build()

        runCatching {
            session.capture(
                req,
                object : CameraCaptureSession.CaptureCallback() {
                    override fun onCaptureCompleted(
                        session: CameraCaptureSession,
                        request: CaptureRequest,
                        result: TotalCaptureResult
                    ) {
                        shot.result = result
                        tryCompleteShot(shot)
                    }

                    override fun onCaptureFailed(
                        session: CameraCaptureSession,
                        request: CaptureRequest,
                        failure: CaptureFailure
                    ) {
                        pendingCapture.compareAndSet(shot, null)
                        if (!deferred.isCompleted) {
                            deferred.completeExceptionally(
                                IllegalStateException("Frame capture failed (reason=${failure.reason})")
                            )
                        }
                    }
                },
                bgHandler
            )
        }.onFailure { err ->
            pendingCapture.compareAndSet(shot, null)
            deferred.completeExceptionally(err)
        }

        if (refreshPreview) {
            updatePreviewRequest()
        }
        return deferred.await()
    }

    private fun tryCompleteShot(shot: PendingShot, forceNoRaw: Boolean = false) {
        val jpeg = shot.jpegBytes ?: return
        val res = shot.result ?: return
        if (shot.expectRaw && !forceNoRaw && shot.dngBytes == null) return

        if (pendingCapture.compareAndSet(shot, null)) {
            val actualExp = res.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: shot.requestedExpNs
            val actualIso = res.get(CaptureResult.SENSOR_SENSITIVITY) ?: shot.requestedIso
            val ts = res.get(CaptureResult.SENSOR_TIMESTAMP) ?: System.nanoTime()

            // Always meter the REAL captured JPEG (fast ~4ms at 1/8 scale) so luma + Zebra highClipPct
            // + shadow lowClipPct always reflect the exact saved frame, never a capped preview.
            val reading = LumaMeter.measureFromJpegBytes(jpeg, zone = meterZone)
            val accurateLuma = if (reading.trimmedMeanY > 0.5f) {
                _liveLuma.value = reading.trimmedMeanY
                _liveHistogram.value = reading.bins24
                reading.trimmedMeanY
            } else {
                shot.lumaSnapshot
            }

            shot.deferred.complete(
                CaptureFrameResult(
                    jpegBytes = jpeg,
                    dngBytes = shot.dngBytes,
                    timestampNs = ts,
                    actualExposureNs = actualExp,
                    actualIso = actualIso,
                    measuredLuma = accurateLuma,
                    highClipPct = reading.highClipPct,
                    lowClipPct = reading.lowClipPct
                )
            )
        }
    }

    private fun applyManualControls(
        builder: CaptureRequest.Builder,
        lens: CameraLensInfo,
        isStillCapture: Boolean
    ) {
        if (lens.supportsManualSensor && (!aeAutoMode || isStillCapture)) {
            builder.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            val clampedExp = currentExposureNs.coerceIn(lens.minExposureNs, lens.maxExposureNs)
            val clampedIso = currentIso.coerceIn(lens.minIso, lens.maxIso)
            val expToUse = if (!isStillCapture && clampedExp > 250_000_000L) {
                250_000_000L.coerceIn(lens.minExposureNs, lens.maxExposureNs)
            } else {
                clampedExp
            }
            val frameDuration = if (!isStillCapture) {
                maxOf(expToUse + 2_000_000L, 33_333_333L)
            } else {
                maxOf(expToUse + 5_000_000L, 33_333_333L)
            }
            builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, expToUse)
            builder.set(CaptureRequest.SENSOR_SENSITIVITY, clampedIso)
            builder.set(CaptureRequest.SENSOR_FRAME_DURATION, frameDuration)
        } else {
            builder.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
        }

        if (afAutoMode) {
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_IDLE)
        } else {
            val maxFocus = if (lens.minFocusDistanceDiopters > 0f) lens.minFocusDistanceDiopters else 10.0f
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_IDLE)
            builder.set(
                CaptureRequest.LENS_FOCUS_DISTANCE,
                currentFocusDist.coerceIn(0f, maxFocus)
            )
        }

        val chars = characteristics
        val customWbGains = when {
            wbKelvin in 2500..8500 -> kelvinToRggb(wbKelvin)
            lockedLiveWbGains != null -> lockedLiveWbGains
            else -> null
        }
        if (customWbGains != null) {
            builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
            builder.set(CaptureRequest.COLOR_CORRECTION_MODE, CaptureRequest.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX)
            builder.set(CaptureRequest.COLOR_CORRECTION_GAINS, customWbGains)
        } else {
            // Keep AWB unlocked in live preview so it converges immediately to indoor/sky light
            // instead of freezing the raw uncalibrated green tint from frame 0.
            builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
            builder.set(CaptureRequest.CONTROL_AWB_LOCK, if (isStillCapture || !aeAutoMode) awbLocked else false)
            builder.set(
                CaptureRequest.COLOR_CORRECTION_MODE,
                if (supportsKeyMode(chars, CameraCharacteristics.COLOR_CORRECTION_AVAILABLE_ABERRATION_MODES, CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY)) {
                    CaptureRequest.COLOR_CORRECTION_MODE_HIGH_QUALITY
                } else {
                    CaptureRequest.COLOR_CORRECTION_MODE_FAST
                }
            )
        }

        // Native-camera-grade ISP pipeline: crisp edges, rich tonemap, clean shadows, neutral lens shading
        builder.set(
            CaptureRequest.CONTROL_AE_ANTIBANDING_MODE,
            if (supportsKeyMode(chars, CameraCharacteristics.CONTROL_AE_AVAILABLE_ANTIBANDING_MODES, CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO)) {
                CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO
            } else {
                CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_50HZ
            }
        )
        // Use FAST ISP pipeline on timelapse still captures so HAL never triggers
        // multi-frame / dark-frame stalls (which made 3.5s shutters take 14-15s on Dimensity).
        val preferFastIsp = isStillCapture
        builder.set(
            CaptureRequest.EDGE_MODE,
            pickBestMode(
                chars,
                CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES,
                if (preferFastIsp) CaptureRequest.EDGE_MODE_FAST else CaptureRequest.EDGE_MODE_HIGH_QUALITY,
                CaptureRequest.EDGE_MODE_FAST
            )
        )
        builder.set(
            CaptureRequest.NOISE_REDUCTION_MODE,
            pickBestMode(
                chars,
                CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES,
                if (preferFastIsp) CaptureRequest.NOISE_REDUCTION_MODE_FAST else CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY,
                CaptureRequest.NOISE_REDUCTION_MODE_FAST
            )
        )
        builder.set(
            CaptureRequest.TONEMAP_MODE,
            pickBestMode(
                chars,
                CameraCharacteristics.TONEMAP_AVAILABLE_TONE_MAP_MODES,
                if (preferFastIsp) CaptureRequest.TONEMAP_MODE_FAST else CaptureRequest.TONEMAP_MODE_HIGH_QUALITY,
                CaptureRequest.TONEMAP_MODE_FAST
            )
        )
        builder.set(
            CaptureRequest.SHADING_MODE,
            pickBestMode(
                chars,
                CameraCharacteristics.SHADING_AVAILABLE_MODES,
                if (preferFastIsp) CaptureRequest.SHADING_MODE_FAST else CaptureRequest.SHADING_MODE_HIGH_QUALITY,
                CaptureRequest.SHADING_MODE_FAST
            )
        )
        builder.set(
            CaptureRequest.HOT_PIXEL_MODE,
            pickBestMode(
                chars,
                CameraCharacteristics.HOT_PIXEL_AVAILABLE_HOT_PIXEL_MODES,
                if (preferFastIsp) CaptureRequest.HOT_PIXEL_MODE_FAST else CaptureRequest.HOT_PIXEL_MODE_HIGH_QUALITY,
                CaptureRequest.HOT_PIXEL_MODE_FAST
            )
        )
        builder.set(
            CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE,
            pickBestMode(
                chars,
                CameraCharacteristics.COLOR_CORRECTION_AVAILABLE_ABERRATION_MODES,
                if (preferFastIsp) CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_FAST else CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY,
                CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_FAST
            )
        )
    }

    private fun supportsKeyMode(
        chars: CameraCharacteristics?,
        key: CameraCharacteristics.Key<IntArray>,
        desired: Int
    ): Boolean {
        val modes = chars?.get(key) ?: return false
        return modes.contains(desired)
    }

    private fun pickBestMode(
        chars: CameraCharacteristics?,
        key: CameraCharacteristics.Key<IntArray>,
        preferred: Int,
        fallback: Int
    ): Int {
        val modes = chars?.get(key) ?: return fallback
        return if (modes.contains(preferred)) preferred else fallback
    }

    fun closeCamera() {
        pendingCapture.getAndSet(null)?.let {
            if (!it.deferred.isCompleted) it.deferred.cancel()
        }
        runCatching { captureSession?.close() }
        captureSession = null
        runCatching { cameraDevice?.close() }
        cameraDevice = null
        runCatching { previewSurface?.release() }
        previewSurface = null
        runCatching { jpegReader?.close() }
        jpegReader = null
        runCatching { yuvReader?.close() }
        yuvReader = null
        runCatching { rawReader?.close() }
        rawReader = null
        _isOpen.value = false
    }

    fun release() {
        closeCamera()
        bgThread?.quitSafely()
        bgThread = null
        bgHandler = null
    }
}
