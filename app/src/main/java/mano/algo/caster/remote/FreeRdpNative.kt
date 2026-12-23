package mano.algo.caster.remote

import android.graphics.Bitmap

/**
 * JNI bridge to the native FreeRDP 3 client library (`libfreerdp_jni.so`).
 */
object FreeRdpNative {
    const val PTRFLAGS_MOVE = 0x0800
    const val PTRFLAGS_DOWN = 0x8000
    const val PTRFLAGS_BUTTON1 = 0x1000
    const val PTRFLAGS_BUTTON2 = 0x2000
    const val PTRFLAGS_WHEEL = 0x0200


    /** Return values expected by FreeRDP 3's `VerifyCertificateEx` / `VerifyChangedCertificateEx`. */
    const val CERT_REJECT = 0
    const val CERT_ACCEPT_PERMANENT = 1
    const val CERT_ACCEPT_SESSION = 2

    val isLoaded: Boolean = try {
        System.loadLibrary("freerdp_jni")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    }

    interface Callback {
        fun onFrameUpdated(x: Int, y: Int, w: Int, h: Int)
        fun onDesktopResize(width: Int, height: Int)
        fun onVerifyCertificate(
            host: String,
            port: Int,
            commonName: String,
            subject: String,
            issuer: String,
            fingerprint: String,
            isChanged: Boolean,
            oldFingerprint: String,
        ): Int
        fun onClipboardText(text: String)
        fun onDisconnected(errorCode: Int, errorMessage: String)
    }

    external fun nativeSetHomeDir(path: String)

    external fun nativeCreate(callback: Callback): Long

    external fun nativeSetSharedDrive(handle: Long, name: String, path: String)

    external fun nativeConnect(
        handle: Long,
        host: String,
        port: Int,
        user: String,
        pass: String,
        domain: String,
        width: Int,
        height: Int,
    ): Boolean

    external fun nativeRunLoop(handle: Long)

    external fun nativeCopyBitmap(handle: Long, bitmap: Bitmap, forceFull: Boolean): Boolean

    external fun nativeRequestResize(handle: Long, width: Int, height: Int)

    external fun nativeGetLastErrorString(handle: Long): String

    external fun nativeSendPointer(handle: Long, flags: Int, x: Int, y: Int)

    external fun nativeSendKey(handle: Long, scancode: Int, extended: Boolean, release: Boolean)

    external fun nativeSendUnicode(handle: Long, codeUnit: Int, release: Boolean)

    external fun nativeSetClipboardText(handle: Long, text: String): Boolean

    external fun nativeDisconnect(handle: Long)

    external fun nativeDestroy(handle: Long)
}
