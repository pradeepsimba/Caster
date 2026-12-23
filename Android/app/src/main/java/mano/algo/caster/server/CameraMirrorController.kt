package mano.algo.caster.server

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import mano.algo.caster.CrashLog
import java.io.ByteArrayOutputStream

/**
 * Streams live camera frames (back or front) via Android Camera2 into [LiveMirrorServer]
 * as JPEG frames for `/api/live.mjpeg` and `/mirror`.
 */
object CameraMirrorController {
    enum class Lens { BACK, FRONT }

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _lens = MutableStateFlow(Lens.BACK)
    val lens: StateFlow<Lens> = _lens.asStateFlow()

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null
    private var mp4Encoder: H264LiveEncoder? = null
    private var handlerThread: HandlerThread? = null
    private var handler: Handler? = null
    private var lastFrameMs = 0L
    private val jpegOut = ByteArrayOutputStream(65536)

    @SuppressLint("MissingPermission")
    fun start(context: Context, selectedLens: Lens = _lens.value) {
        stop()
        _lens.value = selectedLens
        val app = context.applicationContext
        val mgr = app.getSystemService(CameraManager::class.java) ?: return

        val wantedFacing = if (selectedLens == Lens.FRONT) {
            CameraCharacteristics.LENS_FACING_FRONT
        } else {
            CameraCharacteristics.LENS_FACING_BACK
        }
        val cameraId = mgr.cameraIdList.firstOrNull { id ->
            mgr.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == wantedFacing
        } ?: mgr.cameraIdList.firstOrNull() ?: return

        val thread = HandlerThread("CasterCameraMirror").apply { start() }
        handlerThread = thread
        val h = Handler(thread.looper)
        handler = h

        val (mjpegW, mjpegH) = pickCameraSize(mgr, cameraId, maxW = 1920, maxH = 1080)
        val (h264W, h264H) = pickCameraSize(mgr, cameraId, maxW = 3840, maxH = 2160)
        val reader = ImageReader.newInstance(mjpegW, mjpegH, ImageFormat.YUV_420_888, 2)
        imageReader = reader
        LiveMirrorServer.setActive(true)
        _running.value = true
        val encoder = H264LiveEncoder(app, h264W, h264H, captureMicAudio = true).also { mp4Encoder = it }
        val h264Surface = encoder.start()
        val targets = listOfNotNull(reader.surface, h264Surface)

        reader.setOnImageAvailableListener({ r ->
            val img = try {
                r.acquireLatestImage()
            } catch (_: Exception) {
                null
            } ?: return@setOnImageAvailableListener

            try {
                val now = System.currentTimeMillis()
                if (now - lastFrameMs < 66L || !_running.value || !LiveMirrorServer.hasMjpegClients()) return@setOnImageAvailableListener
                lastFrameMs = now

                val nv21 = yuv420ToNv21(img)
                jpegOut.reset()
                YuvImage(nv21, ImageFormat.NV21, img.width, img.height, null)
                    .compressToJpeg(Rect(0, 0, img.width, img.height), 82, jpegOut)
                LiveMirrorServer.publishJpeg(jpegOut.toByteArray())
            } catch (e: Exception) {
                CrashLog.note(app, "Camera mirror frame error: ${e.message}")
            } finally {
                img.close()
            }
        }, h)

        try {
            mgr.openCamera(
                cameraId,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        if (!_running.value) {
                            runCatching { camera.close() }
                            return
                        }
                        cameraDevice = camera
                        @Suppress("DEPRECATION")
                        camera.createCaptureSession(
                            targets,
                            object : CameraCaptureSession.StateCallback() {
                                override fun onConfigured(session: CameraCaptureSession) {
                                    captureSession = session
                                    val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                        targets.forEach { addTarget(it) }
                                        set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                                    }
                                    runCatching { session.setRepeatingRequest(req.build(), null, h) }
                                }

                                override fun onConfigureFailed(session: CameraCaptureSession) {
                                    CrashLog.note(app, "Camera mirror configure failed")
                                    stop()
                                }
                            },
                            h,
                        )
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        stop()
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        CrashLog.note(app, "Camera mirror error $error")
                        stop()
                    }
                },
                h,
            )
        } catch (e: Exception) {
            CrashLog.note(app, "Camera open failed: ${e.message}")
            stop()
        }
    }

    fun stop() {
        _running.value = false
        mp4Encoder?.stop()
        mp4Encoder = null
        runCatching { captureSession?.close() }
        captureSession = null
        runCatching { cameraDevice?.close() }
        cameraDevice = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { handlerThread?.quitSafely() }
        handlerThread = null
        handler = null
        if (!LiveMirrorServer.screenActive.value) {
            LiveMirrorServer.setActive(false)
        }
    }

    private var nv21Buffer = ByteArray(0)

    private fun yuv420ToNv21(image: android.media.Image): ByteArray {
        val w = image.width
        val h = image.height
        val ySize = w * h
        val needed = ySize + ySize / 2
        val nv21 = if (nv21Buffer.size == needed) nv21Buffer else ByteArray(needed).also { nv21Buffer = it }

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuf = yPlane.buffer
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer

        val yRowStride = yPlane.rowStride
        var pos = 0
        for (row in 0 until h) {
            yBuf.position(row * yRowStride)
            yBuf.get(nv21, pos, w)
            pos += w
        }

        val uvRowStride = vPlane.rowStride
        val uvPixelStride = vPlane.pixelStride
        val halfH = h / 2
        val halfW = w / 2
        for (row in 0 until halfH) {
            for (col in 0 until halfW) {
                val idx = row * uvRowStride + col * uvPixelStride
                nv21[pos++] = vBuf.get(idx)
                nv21[pos++] = uBuf.get(idx)
            }
        }
        return nv21
    }

    private fun pickCameraSize(mgr: CameraManager, cameraId: String, maxW: Int = 1920, maxH: Int = 1080): Pair<Int, Int> {
        val sizes = runCatching {
            mgr.getCameraCharacteristics(cameraId)
                .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                ?.getOutputSizes(ImageFormat.YUV_420_888)
        }.getOrNull() ?: return 1280 to 720
        val best = sizes
            .filter { it.width in 640..maxW && it.height in 480..maxH }
            .maxByOrNull { it.width.toLong() * it.height }
            ?: return 1280 to 720
        return (best.width and 1.inv()) to (best.height and 1.inv())
    }
}
