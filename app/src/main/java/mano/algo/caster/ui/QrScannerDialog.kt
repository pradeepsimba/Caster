package mano.algo.caster.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.google.zxing.BinaryBitmap
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import mano.algo.caster.ui.theme.WebDavCyan
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun QrScannerDialog(
    onResult: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var hasCamera by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCamera = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCamera) {
            permLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, WebDavCyan.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "Scan PC QR Code",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Point your camera at the QR code on the Caster desktop app, then approve on your PC.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!hasCamera) {
                    Button(
                        onClick = { permLauncher.launch(Manifest.permission.CAMERA) },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Allow Camera")
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .clip(RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CameraQrPreview(onDecoded = onResult)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Transparent,
                            border = BorderStroke(2.dp, WebDavCyan.copy(alpha = 0.85f)),
                            modifier = Modifier.size(175.dp),
                        ) {}
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
private fun CameraQrPreview(onDecoded: (String) -> Unit) {
    val delivered = remember { AtomicBoolean(false) }
    val mainHandler = remember { Handler(android.os.Looper.getMainLooper()) }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            SurfaceView(ctx).apply {
                holder.addCallback(object : SurfaceHolder.Callback {
                    var cam: CameraDevice? = null
                    var sess: CameraCaptureSession? = null
                    var ir: ImageReader? = null
                    var th: HandlerThread? = null

                    override fun surfaceCreated(holder: SurfaceHolder) {
                        val mgr = ctx.getSystemService(CameraManager::class.java)
                        val camId = mgr.cameraIdList.firstOrNull { id ->
                            mgr.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) ==
                                CameraCharacteristics.LENS_FACING_BACK
                        } ?: mgr.cameraIdList.firstOrNull() ?: return
                        val thread = HandlerThread("QrCamPreview").apply { start() }
                        th = thread
                        val bg = Handler(thread.looper)
                        val qrReader = QRCodeReader()
                        val reader = ImageReader.newInstance(640, 480, ImageFormat.YUV_420_888, 2)
                        ir = reader
                        reader.setOnImageAvailableListener({ r ->
                            val img = r.acquireLatestImage() ?: return@setOnImageAvailableListener
                            try {
                                if (delivered.get()) return@setOnImageAvailableListener
                                val plane = img.planes[0]
                                val buf = plane.buffer
                                val bytes = ByteArray(buf.remaining())
                                buf.get(bytes)
                                val src = PlanarYUVLuminanceSource(
                                    bytes,
                                    plane.rowStride,
                                    img.height,
                                    0,
                                    0,
                                    img.width,
                                    img.height,
                                    false,
                                )
                                val res = runCatching { qrReader.decode(BinaryBitmap(HybridBinarizer(src))) }.getOrNull()
                                if (res != null && delivered.compareAndSet(false, true)) {
                                    mainHandler.post { onDecoded(res.text) }
                                }
                            } finally {
                                img.close()
                            }
                        }, bg)

                        runCatching {
                            mgr.openCamera(
                                camId,
                                object : CameraDevice.StateCallback() {
                                    override fun onOpened(camera: CameraDevice) {
                                        cam = camera
                                        val targets = listOf(holder.surface, reader.surface)
                                        runCatching {
                                            @Suppress("DEPRECATION")
                                            camera.createCaptureSession(
                                                targets,
                                                object : CameraCaptureSession.StateCallback() {
                                                    override fun onConfigured(session: CameraCaptureSession) {
                                                        sess = session
                                                        val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                                            addTarget(holder.surface)
                                                            addTarget(reader.surface)
                                                            set(
                                                                CaptureRequest.CONTROL_AF_MODE,
                                                                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
                                                            )
                                                        }.build()
                                                        runCatching { session.setRepeatingRequest(req, null, bg) }
                                                    }

                                                    override fun onConfigureFailed(session: CameraCaptureSession) {}
                                                },
                                                bg,
                                            )
                                        }
                                    }

                                    override fun onDisconnected(camera: CameraDevice) {
                                        camera.close()
                                    }

                                    override fun onError(camera: CameraDevice, error: Int) {
                                        camera.close()
                                    }
                                },
                                bg,
                            )
                        }
                    }

                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}

                    override fun surfaceDestroyed(holder: SurfaceHolder) {
                        runCatching { sess?.close() }
                        runCatching { cam?.close() }
                        runCatching { ir?.close() }
                        th?.quitSafely()
                    }
                })
            }
        },
    )
}
