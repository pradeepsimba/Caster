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

    const val SEC_NONE = 1
    const val SEC_VNC_AUTH = 2

    const val ENC_RAW = 0
    const val ENC_COPY_RECT = 1
    const val ENC_ZRLE = 16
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

    fun buildSetEncodings(encodings: IntArray = intArrayOf(ENC_ZRLE, ENC_COPY_RECT, ENC_DESKTOP_SIZE, ENC_RAW)): ByteArray {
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

    /**
     * Decodes a single ZRLE tile payload (RFC 6143 §7.7.6) for 32bpp depth-24 little-endian RGB
     * (3-byte CPIXEL: blue, green, red) into [outPixels] (ARGB_8888).
     * Returns the updated read offset within [data].
     */
    fun decodeZrleTile(data: ByteArray, startOffset: Int, tw: Int, th: Int, outPixels: IntArray): Int {
        var pos = startOffset
        fun readU8(): Int = data[pos++].toInt() and 0xFF
        fun readCpixel(): Int {
            val b = readU8()
            val g = readU8()
            val r = readU8()
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

        val subenc = readU8()
        val palSize = subenc and 0x7F
        val rle = (subenc and 0x80) != 0
        val count = tw * th

        if (palSize == 0 && !rle) {
            // Raw CPIXEL tile
            for (i in 0 until count) outPixels[i] = readCpixel()
            return pos
        }
        if (palSize == 1 && !rle) {
            // Solid color tile
            val c = readCpixel()
            outPixels.fill(c, 0, count)
            return pos
        }
        if (palSize in 2..16 && !rle) {
            // Packed palette tile
            val palette = IntArray(palSize) { readCpixel() }
            val bitsPerPixel = when {
                palSize == 2 -> 1
                palSize <= 4 -> 2
                else -> 4
            }
            val mask = (1 shl bitsPerPixel) - 1
            for (y in 0 until th) {
                var bits = 0
                var bitsLeft = 0
                for (x in 0 until tw) {
                    if (bitsLeft == 0) {
                        bits = readU8()
                        bitsLeft = 8
                    }
                    bitsLeft -= bitsPerPixel
                    val idx = (bits ushr bitsLeft) and mask
                    outPixels[y * tw + x] = if (idx < palSize) palette[idx] else 0xFF000000.toInt()
                }
            }
            return pos
        }
        if (palSize == 0 && rle) {
            // Plain RLE tile
            var i = 0
            while (i < count) {
                val c = readCpixel()
                var runLen = 1
                var lenByte: Int
                do {
                    lenByte = readU8()
                    runLen += lenByte
                } while (lenByte == 255)
                val end = minOf(count, i + runLen)
                while (i < end) outPixels[i++] = c
            }
            return pos
        }
        if (palSize in 2..127 && rle) {
            // Palette RLE tile
            val palette = IntArray(palSize) { readCpixel() }
            var i = 0
            while (i < count) {
                val idxByte = readU8()
                val idx = idxByte and 0x7F
                val c = if (idx < palSize) palette[idx] else 0xFF000000.toInt()
                var runLen = 1
                if ((idxByte and 0x80) != 0) {
                    var lenByte: Int
                    do {
                        lenByte = readU8()
                        runLen += lenByte
                    } while (lenByte == 255)
                }
                val end = minOf(count, i + runLen)
                while (i < end) outPixels[i++] = c
            }
            return pos
        }
        throw IllegalStateException("Unsupported ZRLE subencoding $subenc")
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

}
