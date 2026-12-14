package mano.algo.caster.remote

import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Pure-Kotlin RFB 3.8 (VNC) protocol codec & DES authentication helper.
 * Kept free of Android classes so it can be unit-tested on the JVM.
 */
object VncProtocol {
    const val CLIENT_VERSION = "RFB 003.008\n"

    const val SEC_INVALID = 0
    const val SEC_NONE = 1
    const val SEC_VNC_AUTH = 2

    const val ENC_RAW = 0
    const val ENC_COPY_RECT = 1
    const val ENC_DESKTOP_SIZE = -223

    const val MSG_FRAMEBUFFER_UPDATE = 0
    const val MSG_SET_COLOUR_MAP = 1
    const val MSG_BELL = 2
    const val MSG_SERVER_CUT_TEXT = 3

    /**
     * VNC DES authentication reverses the bit order of each byte in the 8-byte key
     * before encrypting the 16-byte server challenge with DES/ECB/NoPadding.
     */
    fun encryptVncChallenge(challenge: ByteArray, password: String): ByteArray {
        require(challenge.size == 16) { "VNC challenge must be 16 bytes" }
        val keyBytes = ByteArray(8)
        val pwBytes = password.toByteArray(Charsets.ISO_8859_1)
        for (i in 0 until minOf(8, pwBytes.size)) {
            keyBytes[i] = reverseBits(pwBytes[i])
        }
        val cipher = Cipher.getInstance("DES/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "DES"))
        return cipher.doFinal(challenge)
    }

    internal fun reverseBits(b: Byte): Byte {
        var v = b.toInt() and 0xFF
        var out = 0
        for (i in 0 until 8) {
            out = (out shl 1) or (v and 1)
            v = v ushr 1
        }
        return out.toByte()
    }

    /** SetPixelFormat: 32bpp, depth 24, little-endian, true-color, R=8@0, G=8@8, B=8@16 (matches ARGB_8888 / ABGR). */
    fun buildSetPixelFormat32bpp(): ByteArray {
        val buf = ByteBuffer.allocate(20).order(ByteOrder.BIG_ENDIAN)
        buf.put(0.toByte()) // message-type = 0
        buf.put(0).put(0).put(0) // padding
        buf.put(32.toByte()) // bits-per-pixel
        buf.put(24.toByte()) // depth
        buf.put(0.toByte()) // big-endian-flag = 0 (little-endian)
        buf.put(1.toByte()) // true-colour-flag = 1
        buf.putShort(255.toShort()) // red-max
        buf.putShort(255.toShort()) // green-max
        buf.putShort(255.toShort()) // blue-max
        buf.put(16.toByte()) // red-shift (matches Android ARGB_8888 in little-endian int)
        buf.put(8.toByte()) // green-shift
        buf.put(0.toByte()) // blue-shift
        buf.put(0).put(0).put(0) // padding
        return buf.array()
    }

    fun buildSetEncodings(encodings: IntArray = intArrayOf(ENC_RAW, ENC_COPY_RECT, ENC_DESKTOP_SIZE)): ByteArray {
        val buf = ByteBuffer.allocate(4 + encodings.size * 4).order(ByteOrder.BIG_ENDIAN)
        buf.put(2.toByte()) // message-type = 2
        buf.put(0.toByte())
        buf.putShort(encodings.size.toShort())
        for (e in encodings) buf.putInt(e)
        return buf.array()
    }

    fun buildFramebufferUpdateRequest(incremental: Boolean, x: Int, y: Int, w: Int, h: Int): ByteArray {
        val buf = ByteBuffer.allocate(10).order(ByteOrder.BIG_ENDIAN)
        buf.put(3.toByte()) // message-type = 3
        buf.put(if (incremental) 1.toByte() else 0.toByte())
        buf.putShort(x.toShort())
        buf.putShort(y.toShort())
        buf.putShort(w.toShort())
        buf.putShort(h.toShort())
        return buf.array()
    }

    fun buildKeyEvent(down: Boolean, keysym: Int): ByteArray {
        val buf = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN)
        buf.put(4.toByte())
        buf.put(if (down) 1.toByte() else 0.toByte())
        buf.putShort(0)
        buf.putInt(keysym)
        return buf.array()
    }

    fun buildPointerEvent(buttonMask: Int, x: Int, y: Int): ByteArray {
        val buf = ByteBuffer.allocate(6).order(ByteOrder.BIG_ENDIAN)
        buf.put(5.toByte())
        buf.put(buttonMask.toByte())
        buf.putShort(x.coerceIn(0, 65535).toShort())
        buf.putShort(y.coerceIn(0, 65535).toShort())
        return buf.array()
    }

    fun buildClientCutText(text: String): ByteArray {
        val bytes = text.toByteArray(Charsets.ISO_8859_1)
        val buf = ByteBuffer.allocate(8 + bytes.size).order(ByteOrder.BIG_ENDIAN)
        buf.put(6.toByte())
        buf.put(0).put(0).put(0)
        buf.putInt(bytes.size)
        buf.put(bytes)
        return buf.array()
    }

    /** Maps a Unicode character or special key to X11 keysym. */
    fun charToKeysym(c: Char): Int = when (c) {
        '\n', '\r' -> 0xFF0D
        '\t' -> 0xFF09
        '\b' -> 0xFF08
        else -> c.code and 0xFFFF
    }

    fun readExact(input: InputStream, len: Int): ByteArray {
        val out = ByteArray(len)
        var off = 0
        while (off < len) {
            val n = input.read(out, off, len - off)
            if (n < 0) throw EOFException("Unexpected EOF reading $len bytes")
            off += n
        }
        return out
    }

    fun readInt(dis: DataInputStream): Int = dis.readInt()
    fun readUShort(dis: DataInputStream): Int = dis.readUnsignedShort()
}
