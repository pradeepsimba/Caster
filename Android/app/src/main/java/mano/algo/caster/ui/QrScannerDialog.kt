package mano.algo.caster.ui

import androidx.compose.ui.text.style.TextOverflow
import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.provider.Settings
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
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import mano.algo.caster.ui.theme.WebDavCyan
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun QrScannerDialog(
    onResult: (String) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Scan PC QR Code",
    subtitle: String = "Point your camera at the QR code on the Caster desktop app, then approve on your PC.",
) {
    val context = LocalContext.current
    var hasCamera by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var deniedOnce by remember { mutableStateOf(false) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCamera = granted
        if (!granted) deniedOnce = true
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
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (!hasCamera) {
                    val activity = context as? Activity
                    val permanentlyDenied = deniedOnce && activity != null &&
                        !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
                    Text(
                        if (permanentlyDenied) {
                            "Camera permission is blocked. Enable it in app settings to scan QR codes."
                        } else {
                            "Camera access is needed to scan QR codes."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            if (permanentlyDenied) {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:${context.packageName}"),
                                    ),
                                )
                            } else {
                                permLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(if (permanentlyDenied) "Open Settings" else "Allow Camera", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        val decodeHints = mapOf(DecodeHintType.TRY_HARDER to true)
                        val reader = ImageReader.newInstance(640, 480, ImageFormat.YUV_420_888, 2)
                        ir = reader
                        reader.setOnImageAvailableListener({ r ->
                            val img = r.acquireLatestImage() ?: return@setOnImageAvailableListener
                            try {
                                if (delivered.get()) return@setOnImageAvailableListener
                                val plane = img.planes[0]
                                val buf = plane.buffer
                                val rowStride = plane.rowStride
                                val w = img.width
                                val h = img.height
                                val bytes = if (rowStride == w && buf.remaining() >= w * h) {
                                    ByteArray(w * h).also { buf.get(it) }
                                } else {
                                    ByteArray(w * h).also { dst ->
                                        val row = ByteArray(rowStride)
                                        for (y in 0 until h) {
                                            val toRead = if (y == h - 1) minOf(w, buf.remaining()) else minOf(rowStride, buf.remaining())
                                            if (toRead <= 0) break
                                            buf.get(row, 0, toRead)
                                            System.arraycopy(row, 0, dst, y * w, minOf(w, toRead))
                                        }
                                    }
                                }
                                val src = PlanarYUVLuminanceSource(bytes, w, h, 0, 0, w, h, false)
                                val res = runCatching {
                                    qrReader.decode(BinaryBitmap(HybridBinarizer(src)), decodeHints)
                                }.getOrNull()
                                if (res != null && !res.text.isNullOrBlank() && delivered.compareAndSet(false, true)) {
                                    mainHandler.post { onDecoded(res.text) }
                                }
                            } finally {
                                qrReader.reset()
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
