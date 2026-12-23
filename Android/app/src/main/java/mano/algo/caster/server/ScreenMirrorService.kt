package mano.algo.caster.server

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import mano.algo.caster.CrashLog
import mano.algo.caster.MainActivity
import mano.algo.caster.R
import java.io.ByteArrayOutputStream

/**
 * Foreground service (`mediaProjection` type) that captures the phone's screen via [MediaProjection],
 * scales it to <=1280px, encodes throttled JPEG frames (~15 fps), and publishes them to [LiveMirrorServer].
 */
class ScreenMirrorService : Service() {
    companion object {
        private const val ACTION_START = "mano.algo.caster.MIRROR_START"
        private const val ACTION_STOP = "mano.algo.caster.MIRROR_STOP"
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_DATA = "data"
        private const val CHANNEL_ID = "caster_mirror"
        private const val NOTIF_ID = 4202
        private const val MAX_DIM = 2160
        private const val MIN_FRAME_INTERVAL_MS = 66L // ~15 fps
        private const val JPEG_QUALITY = 82

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenMirrorService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            LiveMirrorServer.setScreenActive(false)
            WebRtcMirrorManager.closeAll()
            context.stopService(Intent(context, ScreenMirrorService::class.java))
        }
    }

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mp4VirtualDisplay: VirtualDisplay? = null
    private var mp4Encoder: H264LiveEncoder? = null
    private var imageReader: ImageReader? = null
    private var handlerThread: HandlerThread? = null
    private var handler: Handler? = null
    private var reusableBitmap: Bitmap? = null
    private var reusableCroppedBitmap: Bitmap? = null
    private var reusableCropCanvas: android.graphics.Canvas? = null
    private var lastFrameMs = 0L
    private val jpegOut = ByteArrayOutputStream(65536)

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            CrashLog.note(this@ScreenMirrorService, "Screen mirror stopped by system")
            LiveMirrorServer.setActive(false)
            stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            LiveMirrorServer.setActive(false)
            stopSelf()
            return START_NOT_STICKY
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val data = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_DATA)
        }

        if (resultCode != Activity.RESULT_OK || data == null) {
            LiveMirrorServer.setActive(false)
            stopSelf()
            return START_NOT_STICKY
        }

        ensureChannel()
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIF_ID, notif)
        }

        startCapture(resultCode, data)
        return START_NOT_STICKY
    }

    private fun startCapture(resultCode: Int, data: Intent) {
        teardownCapture()

        val mgr = getSystemService(MediaProjectionManager::class.java)
        val mp = mgr.getMediaProjection(resultCode, data) ?: run {
            LiveMirrorServer.setActive(false)
            stopSelf()
            return
        }
        projection = mp

        val thread = HandlerThread("CasterMirror").apply { start() }
        handlerThread = thread
        val h = Handler(thread.looper)
        handler = h

        mp.registerCallback(projectionCallback, h)

        val (capW, capH, densityDpi, nativeW, nativeH) = computeCaptureSize()
        val reader = ImageReader.newInstance(capW, capH, PixelFormat.RGBA_8888, 2)
        imageReader = reader

        LiveMirrorServer.setScreenActive(true)
        CrashLog.note(this, "Live mirror started (h264=${nativeW}x${nativeH}, mjpeg=${capW}x${capH})")

        reader.setOnImageAvailableListener({ r ->
            val img = try {
                r.acquireLatestImage()
            } catch (_: Exception) {
                null
            } ?: return@setOnImageAvailableListener

            try {
                val now = System.currentTimeMillis()
                val needMjpeg = LiveMirrorServer.hasMjpegClients()
                val needWebRtc = WebRtcMirrorManager.hasClients()
                if (now - lastFrameMs < MIN_FRAME_INTERVAL_MS || !LiveMirrorServer.active.value || (!needMjpeg && !needWebRtc)) {
                    return@setOnImageAvailableListener
                }
                lastFrameMs = now

                val plane = img.planes[0]
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * capW
                val bmpWidth = capW + rowPadding / pixelStride

                var bmp = reusableBitmap
                if (bmp == null || bmp.width != bmpWidth || bmp.height != capH) {
                    bmp?.recycle()
                    bmp = Bitmap.createBitmap(bmpWidth, capH, Bitmap.Config.ARGB_8888)
                    reusableBitmap = bmp
                }
                bmp.copyPixelsFromBuffer(buffer)

                val cropped = if (bmpWidth != capW) {
                    var cBmp = reusableCroppedBitmap
                    if (cBmp == null || cBmp.width != capW || cBmp.height != capH) {
                        cBmp?.recycle()
                        cBmp = Bitmap.createBitmap(capW, capH, Bitmap.Config.ARGB_8888)
                        reusableCroppedBitmap = cBmp
                        reusableCropCanvas = android.graphics.Canvas(cBmp)
                    }
                    reusableCropCanvas!!.drawBitmap(
                        bmp,
                        android.graphics.Rect(0, 0, capW, capH),
                        android.graphics.Rect(0, 0, capW, capH),
                        null,
                    )
                    cBmp
                } else {
                    bmp
                }

                if (needWebRtc) {
                    WebRtcMirrorManager.pushBitmap(cropped)
                }
                if (needMjpeg) {
                    jpegOut.reset()
                    cropped.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, jpegOut)
                    LiveMirrorServer.publishJpeg(jpegOut.toByteArray())
                }
            } catch (e: Exception) {
                CrashLog.note(this, "Mirror frame error: ${e.message}")
            } finally {
                img.close()
            }
        }, h)

        virtualDisplay = mp.createVirtualDisplay(
            "CasterLiveMirror",
            capW,
            capH,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            h,
        )

        // Android 14+ throws if one screen-capture grant creates a second virtual display, so the MP4 stream is
        // only offered below that; newer phones mirror over WebRTC and MJPEG, which share the display above.
        val mp4 = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        LiveMirrorServer.mp4Unavailable = !mp4
        if (mp4) startH264Encoder(mp, nativeW, nativeH, densityDpi, h)
    }

    private fun startH264Encoder(
        mp: MediaProjection,
        width: Int,
        height: Int,
        densityDpi: Int,
        h: Handler,
    ) {
        val encoder = H264LiveEncoder(
            context = this,
            width = width,
            height = height,
            projectionForAudio = mp,
        )
        val inputSurface = encoder.start() ?: return
        mp4Encoder = encoder
        mp4VirtualDisplay = mp.createVirtualDisplay(
            "CasterLiveMirrorH264",
            width,
            height,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            inputSurface,
            null,
            h,
        )
    }

    private data class CaptureSize(
        val mjpegW: Int,
        val mjpegH: Int,
        val densityDpi: Int,
        val nativeW: Int,
        val nativeH: Int,
    )

    private fun computeCaptureSize(): CaptureSize {
        val wm = getSystemService(WindowManager::class.java)
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)
        val rawW = metrics.widthPixels.coerceAtLeast(360)
        val rawH = metrics.heightPixels.coerceAtLeast(640)
        val nativeW = (rawW and 1.inv()).coerceAtLeast(240)
        val nativeH = (rawH and 1.inv()).coerceAtLeast(240)
        val scale = minOf(1f, MAX_DIM.toFloat() / maxOf(rawW, rawH))
        val w = ((rawW * scale).toInt() / 2 * 2).coerceAtLeast(240)
        val h = ((rawH * scale).toInt() / 2 * 2).coerceAtLeast(240)
        return CaptureSize(w, h, metrics.densityDpi, nativeW, nativeH)
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Live Screen Mirror", NotificationManager.IMPORTANCE_LOW),
                )
            }
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ScreenMirrorService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle("Live Mirror is active")
            .setContentText("Streaming your screen to paired browsers")
            .setContentIntent(openIntent)
            .addAction(0, "Stop mirror", stopIntent)
            .setOngoing(true)
            .build()
    }

    private fun teardownCapture() {
        LiveMirrorServer.mp4Unavailable = false
        runCatching { mp4VirtualDisplay?.release() }
        mp4VirtualDisplay = null
        mp4Encoder?.stop()
        mp4Encoder = null
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { projection?.unregisterCallback(projectionCallback) }
        runCatching { projection?.stop() }
        projection = null
        runCatching { handlerThread?.quitSafely() }
        handlerThread = null
        handler = null
        reusableBitmap?.recycle()
        reusableBitmap = null
        reusableCroppedBitmap?.recycle()
        reusableCroppedBitmap = null
        reusableCropCanvas = null
    }

    override fun onDestroy() {
        LiveMirrorServer.setScreenActive(false)
        WebRtcMirrorManager.closeAll()
        teardownCapture()
        super.onDestroy()
    }
}
