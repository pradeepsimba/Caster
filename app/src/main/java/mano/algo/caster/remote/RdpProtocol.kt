package mano.algo.caster.remote

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure-Kotlin RDP (MS-RDPBCGR) binary protocol helpers:
 * TPKT, X.224 Connection Request/Confirm, MCS Connect-Initial/Domain/Channel,
 * Client Info, Demand/Confirm Active, Slow/Fast-Path Bitmap decoding, and Input PDUs.
 */
object RdpProtocol {
    const val PROTOCOL_RDP = 0x00000000
    const val PROTOCOL_SSL = 0x00000001
    const val PROTOCOL_HYBRID = 0x00000002

    const val NEG_TYPE_REQ = 0x01
    const val NEG_TYPE_RSP = 0x02
    const val NEG_TYPE_FAILURE = 0x03

    const val FAILURE_SSL_REQUIRED = 0x00000001
    const val FAILURE_SSL_NOT_ALLOWED = 0x00000002
    const val FAILURE_HYBRID_REQUIRED = 0x00000005

    const val MCS_GLOBAL_CHANNEL = 1003

    // Share Control PDU types
    const val PDU_DEMAND_ACTIVE = 0x0011
    const val PDU_CONFIRM_ACTIVE = 0x0013
    const val PDU_DATA = 0x0017

    // Share Data PDU2 types
    const val PDU2_UPDATE = 0x02
    const val PDU2_CONTROL = 0x14
    const val PDU2_INPUT = 0x1C
    const val PDU2_SYNCHRONIZE = 0x1F
    const val PDU2_FONTLIST = 0x27

    // Update types
    const val UPDATE_BITMAP = 0x0001
    const val UPDATE_SYNCHRONIZE = 0x0003

    // Mouse pointer flags
    const val PTRFLAGS_WHEEL = 0x0200
    const val PTRFLAGS_WHEEL_NEGATIVE = 0x0100
    const val PTRFLAGS_MOVE = 0x0800
    const val PTRFLAGS_DOWN = 0x8000
    const val PTRFLAGS_BUTTON1 = 0x1000
    const val PTRFLAGS_BUTTON2 = 0x2000
    const val PTRFLAGS_BUTTON3 = 0x4000

    // Keyboard flags
    const val KBDFLAGS_EXTENDED = 0x0100
    const val KBDFLAGS_RELEASE = 0x8000

    data class X224NegotiationResult(
        val selectedProtocol: Int,
        val failureCode: Int? = null,
    )

    data class BitmapRect(
        val destLeft: Int,
        val destTop: Int,
        val destRight: Int,
        val destBottom: Int,
        val width: Int,
        val height: Int,
        val bitsPerPixel: Int,
        val compressed: Boolean,
        val data: ByteArray,
    )

    /** Wraps [payload] in a 4-byte TPKT header. */
    fun wrapTpkt(payload: ByteArray): ByteArray {
        val total = payload.size + 4
        val out = ByteArray(total)
        out[0] = 0x03
        out[1] = 0x00
        out[2] = ((total ushr 8) and 0xFF).toByte()
        out[3] = (total and 0xFF).toByte()
        System.arraycopy(payload, 0, out, 4, payload.size)
        return out
    }

    /** Reads one full TPKT or Fast-Path packet from [input]. */
    fun readPacket(input: InputStream): Pair<Boolean, ByteArray> {
        val first = input.read()
        if (first < 0) throw EOFException("Stream closed")
        if (first == 0x03) {
            // TPKT packet
            val header = ByteArray(3)
            readFully(input, header)
            val totalLen = ((header[1].toInt() and 0xFF) shl 8) or (header[2].toInt() and 0xFF)
            if (totalLen < 4) error("Invalid TPKT length: $totalLen")
            val payload = ByteArray(totalLen - 4)
            readFully(input, payload)
            return false to payload
        } else {
            // Fast-Path packet: byte 0 is fpOutputHeader, byte 1 (and optionally 2) is length
            val b1 = input.read()
            if (b1 < 0) throw EOFException("Stream closed")
            val len = if ((b1 and 0x80) != 0) {
                val b2 = input.read()
                if (b2 < 0) throw EOFException("Stream closed")
                (((b1 and 0x7F) shl 8) or b2) - 3
            } else {
                b1 - 2
            }
            if (len < 0) error("Invalid Fast-Path length: $len")
            val payload = ByteArray(len)
            readFully(input, payload)
            // Prepend fpOutputHeader byte so parser can inspect flags
            val full = ByteArray(len + 1)
            full[0] = first.toByte()
            System.arraycopy(payload, 0, full, 1, len)
            return true to full
        }
    }

    private fun readFully(input: InputStream, buf: ByteArray) {
        var off = 0
        while (off < buf.size) {
            val n = input.read(buf, off, buf.size - off)
            if (n < 0) throw EOFException("Unexpected EOF")
            off += n
        }
    }

    /** Builds X.224 Connection Request with RDP Negotiation Request (CredSSP/NLA + TLS + Standard RDP). */
    fun buildX224ConnectionRequest(
        username: String,
        requestedProtocols: Int = PROTOCOL_HYBRID or PROTOCOL_SSL or PROTOCOL_RDP,
    ): ByteArray {
        val cookie = if (username.isNotBlank()) "Cookie: mstshash=${username.take(20)}\r\n".toByteArray(Charsets.US_ASCII) else ByteArray(0)
        val negReq = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).apply {
            put(NEG_TYPE_REQ.toByte())
            put(0x00)
            putShort(8)
            putInt(requestedProtocols)
        }.array()

        val x224BodyLen = 6 + cookie.size + negReq.size
        val out = ByteArrayOutputStream()
        out.write(x224BodyLen)
        out.write(0xE0) // CR-TPDU
        out.write(0x00); out.write(0x00) // dstRef
        out.write(0x00); out.write(0x00) // srcRef
        out.write(0x00) // class 0
        out.write(cookie)
        out.write(negReq)
        return wrapTpkt(out.toByteArray())
    }

    /** Parses X.224 Connection Confirm payload (without TPKT header). */
    fun parseX224ConnectionConfirm(payload: ByteArray): X224NegotiationResult {
        if (payload.size < 7 || (payload[1].toInt() and 0xF0) != 0xD0) {
            error("Expected X.224 Connection Confirm")
        }
        if (payload.size >= 15) {
            val negType = payload[7].toInt() and 0xFF
            val flagsOrCode = ByteBuffer.wrap(payload, 11, 4).order(ByteOrder.LITTLE_ENDIAN).int
            return when (negType) {
                NEG_TYPE_RSP -> X224NegotiationResult(selectedProtocol = flagsOrCode)
                NEG_TYPE_FAILURE -> X224NegotiationResult(selectedProtocol = 0, failureCode = flagsOrCode)
                else -> X224NegotiationResult(selectedProtocol = PROTOCOL_RDP)
            }
        }
        return X224NegotiationResult(selectedProtocol = PROTOCOL_RDP)
    }

    /** Builds T.125 MCS Connect-Initial wrapping GCC + CS_CORE + CS_SECURITY + CS_NET. */
    fun buildMcsConnectInitial(width: Int, height: Int, requestedProtocol: Int): ByteArray {
        val csCore = ByteBuffer.allocate(216).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0xC001.toShort()) // CS_CORE
            putShort(216)
            putInt(0x00080004) // RDP 5.0+ version
            putShort(width.toShort())
            putShort(height.toShort())
            putShort(0xCA01.toShort()) // RNS_UD_COLOR_8BPP
            putShort(0xAA03.toShort()) // SASSequence
            putInt(0x0409) // keyboardLayout: US English
            putInt(2600) // clientBuild
            val nameBytes = "Caster".toByteArray(Charsets.UTF_16LE)
            put(nameBytes)
            position(position() + (32 - nameBytes.size))
            putInt(4) // keyboardType
            putInt(0) // keyboardSubType
            putInt(12) // keyboardFunctionKey
            position(position() + 64) // imeFileName
            putShort(0xCA01.toShort()) // postBeta2ColorDepth
            putShort(1) // clientProductId
            putInt(0) // serialNumber
            putShort(16) // highColorDepth (16bpp RGB565)
            putShort(0x0003) // supportedColorDepths (15/16bpp; avoids 32bpp planar RLE)
            putShort(0x0021) // earlyCapabilityFlags (SUPPORT_ERRINFO_PDU | VALID_CONNECTION_TYPE)
            position(position() + 64) // clientDigProductId
            put(0x04) // connectionType = BROADBAND_HIGH: server skips LAN-only eye candy
            put(0) // pad
            putInt(requestedProtocol) // serverSelectedProtocol
        }.array()

        val csSecurity = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0xC002.toShort()) // CS_SECURITY
            putShort(12)
            putInt(0) // encryptionMethods (0 when TLS)
            putInt(0) // extEncryptionMethods
        }.array()

        val gccUserData = csCore + csSecurity
        val gccHeader = byteArrayOf(
            0x00, 0x05, 0x00, 0x14, 0x7C, 0x00, 0x01,
            ((gccUserData.size + 14) ushr 8 or 0x80).toByte(),
            ((gccUserData.size + 14) and 0xFF).toByte(),
            0x00, 0x08, 0x00, 0x10, 0x00, 0x01, 0xC0.toByte(),
            0x00, 0x44, 0x75, 0x63, 0x61,
            ((gccUserData.size ushr 8) or 0x80).toByte(),
            (gccUserData.size and 0xFF).toByte(),
        )
        val userData = gccHeader + gccUserData

        val domainParams = { maxChannels: Int, maxUsers: Int, maxTokens: Int, maxPdu: Int ->
            berSequence(
                0x30,
                berInt(maxChannels) + berInt(maxUsers) + berInt(maxTokens) +
                    berInt(1) + berInt(0) + berInt(1) + berInt(maxPdu) + berInt(2),
            )
        }

        val body = berOctetString(byteArrayOf(0x01)) +
            berOctetString(byteArrayOf(0x01)) +
            berBoolean(true) +
            domainParams(34, 2, 0, 65535) +
            domainParams(1, 1, 1, 1056) +
            domainParams(65535, 64535, 65535, 65535) +
            berOctetString(userData)

        // MCS Connect-Initial tag: Application 101 (0x7F 0x65)
        val mcs = ByteArrayOutputStream().apply {
            write(0x7F)
            write(0x65)
            write(berLength(body.size))
            write(body)
        }.toByteArray()

        return wrapTpkt(x224Data(mcs))
    }

    fun buildMcsErectDomain(): ByteArray = wrapTpkt(x224Data(byteArrayOf(0x04, 0x01, 0x00, 0x01, 0x00)))

    fun buildMcsAttachUser(): ByteArray = wrapTpkt(x224Data(byteArrayOf(0x28)))

    fun parseMcsAttachUserConfirm(x224Payload: ByteArray): Int {
        // X.224 DT header is 3 bytes (02 F0 80), then 0x2E result [userId_hi userId_lo]
        val off = 3
        if (x224Payload.size < off + 4 || (x224Payload[off].toInt() and 0xFF) != 0x2E) {
            error("Expected MCS Attach User Confirm")
        }
        return ((x224Payload[off + 2].toInt() and 0xFF) shl 8) or (x224Payload[off + 3].toInt() and 0xFF) + 1001
    }

    fun buildMcsChannelJoin(userId: Int, channelId: Int): ByteArray {
        val initiator = userId - 1001
        val payload = byteArrayOf(
            0x38,
            ((initiator ushr 8) and 0xFF).toByte(),
            (initiator and 0xFF).toByte(),
            ((channelId ushr 8) and 0xFF).toByte(),
            (channelId and 0xFF).toByte(),
        )
        return wrapTpkt(x224Data(payload))
    }

    fun wrapMcsSendData(userId: Int, channelId: Int, data: ByteArray): ByteArray {
        val initiator = userId - 1001
        val out = ByteArrayOutputStream()
        out.write(0x64) // SendDataRequest
        out.write((initiator ushr 8) and 0xFF)
        out.write(initiator and 0xFF)
        out.write((channelId ushr 8) and 0xFF)
        out.write(channelId and 0xFF)
        out.write(0x70) // dataPriority + segmentation
        if (data.size >= 128) {
            out.write(0x80 or ((data.size ushr 8) and 0x7F))
            out.write(data.size and 0xFF)
        } else {
            out.write(data.size)
        }
        out.write(data)
        return wrapTpkt(x224Data(out.toByteArray()))
    }

    /** Strips X.224 DT (3 bytes) + MCS SendDataIndication header to return the inner RDP PDU. */
    fun unwrapMcsSendData(x224Payload: ByteArray): ByteArray {
        if (x224Payload.size < 10) return ByteArray(0)
        // 3 bytes X.224 DT + 1 byte 0x68 + 2 bytes initiator + 2 bytes channel + 1 byte flags
        var idx = 9
        if (idx >= x224Payload.size) return ByteArray(0)
        val lenByte = x224Payload[idx].toInt() and 0xFF
        idx += if ((lenByte and 0x80) != 0) 2 else 1
        return if (idx <= x224Payload.size) x224Payload.copyOfRange(idx, x224Payload.size) else ByteArray(0)
    }

    fun buildClientInfoPdu(userId: Int, domain: String, username: String, password: String): ByteArray {
        val domBytes = domain.toByteArray(Charsets.UTF_16LE)
        val userBytes = username.toByteArray(Charsets.UTF_16LE)
        val passBytes = password.toByteArray(Charsets.UTF_16LE)

        val extInfoSize = 2 + 2 + 2 + 2 + 2 + 172 + 4 + 4
        val info = ByteBuffer.allocate(
            4 + 4 + 2 + 2 + 2 + 2 + 2 + domBytes.size + 2 + userBytes.size + 2 + passBytes.size + 2 + 2 + 2 + extInfoSize,
        ).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(0) // CodePage
            putInt(0x00000033 or 0x00000008) // INFO_MOUSE | INFO_DISABLECTRLALTDEL | INFO_UNICODE | INFO_MAXIMIZESHELL | INFO_AUTOLOGON
            putShort(domBytes.size.toShort())
            putShort(userBytes.size.toShort())
            putShort(passBytes.size.toShort())
            putShort(0) // cbAlternateShell
            putShort(0) // cbWorkingDir
            put(domBytes); putShort(0)
            put(userBytes); putShort(0)
            put(passBytes); putShort(0)
            putShort(0) // empty shell
            putShort(0) // empty dir
            // TS_EXTENDED_INFO_PACKET: performance flags below turn off desktop animations.
            putShort(0x0002) // AF_INET
            putShort(2); putShort(0) // cbClientAddress, clientAddress
            putShort(2); putShort(0) // cbClientDir, clientDir
            position(position() + 172) // clientTimeZone
            putInt(0) // clientSessionId
            // performanceFlags: no wallpaper, full-window drag, menu/window animations, themes or
            // cursor effects. Those effects make the server stream dozens of intermediate frames
            // for every open/close/fade, which the phone then shows frame by frame.
            putInt(0x01 or 0x02 or 0x04 or 0x08 or 0x20 or 0x40)
        }.array()

        val secHeader = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0040) // SEC_INFO_PKT
            putShort(0)
        }.array()

        return wrapMcsSendData(userId, MCS_GLOBAL_CHANNEL, secHeader + info)
    }

    fun buildConfirmActivePdu(userId: Int, shareId: Int, width: Int, height: Int): ByteArray {
        val generalCap = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(1); putShort(24) // CAPSTYPE_GENERAL
            putShort(1); putShort(3); putShort(0x0200) // Windows NT, RDP 5.0+
            putShort(0) // pad2octetsA
            putShort(0) // generalCompressionTypes
            putShort(0x0401) // extraFlags: FASTPATH_OUTPUT_SUPPORTED | LONG_CREDENTIALS_SUPPORTED
            putShort(0); putShort(0); putShort(0) // updateCap, remoteUnshare, compressionLevel
            put(0); put(0) // refreshRectSupport, suppressOutputSupport
        }.array()

        val bitmapCap = ByteBuffer.allocate(28).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(2); putShort(28)
            putShort(16) // preferredBitsPerPixel
            putShort(1); putShort(1); putShort(1)
            putShort(width.toShort()); putShort(height.toShort())
            putShort(0); putShort(1) // desktopResizeFlag
            putShort(1) // bitmapCompressionFlag
            put(0); put(0); putShort(1); putShort(0)
        }.array()

        val inputCap = ByteBuffer.allocate(88).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(13); putShort(88)
            putShort((0x0001 or 0x0004 or 0x0010).toShort()) // SCANCODES | MOUSEX | UNICODE
            putShort(0)
            putInt(0x0409); putInt(4); putInt(0); putInt(12)
        }.array()

        val orderCap = ByteBuffer.allocate(88).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(3); putShort(88) // CAPSTYPE_ORDER
            position(20) // terminalDescriptor (16 bytes)
            putInt(0) // pad4octetsA
            putShort(1); putShort(20) // desktopSaveXGranularity, YGranularity
            putShort(0); putShort(1); putShort(0) // pad2octetsA, maximumOrderLevel, numberFonts
            putShort(0x000A) // orderFlags (NEGOTIATEORDERSUPPORT | ZEROBOUNDSDELTASSUPPORT)
            // 32-byte orderSupport (all 0 = raw bitmap updates only)
            position(76)
            putInt(480 * 480) // desktopSaveSize
        }.array()

        val bitmapCacheCap = ByteBuffer.allocate(40).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(4); putShort(40) // CAPSTYPE_BITMAPCACHE
        }.array()

        val controlCap = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(5); putShort(12) // CAPSTYPE_CONTROL
            putShort(0); putShort(0); putShort(2); putShort(2)
        }.array()

        val activationCap = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(7); putShort(12) // CAPSTYPE_ACTIVATION
            putShort(0); putShort(0); putShort(0); putShort(0)
        }.array()

        val pointerCap = ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(8); putShort(10) // CAPSTYPE_POINTER
            putShort(1) // colorPointerFlag
            putShort(20) // colorPointerCacheSize
            putShort(20) // pointerCacheSize
        }.array()

        val shareCap = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(9); putShort(8) // CAPSTYPE_SHARE
            putShort(0); putShort(0) // nodeId, pad2octets
        }.array()

        val virtualChannelCap = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(20); putShort(8) // CAPSTYPE_VIRTUALCHANNEL
            putInt(0) // flags
        }.array()

        val multifragmentCap = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(26); putShort(8) // CAPSTYPE_MULTIFRAGMENTUPDATE
            putInt(524288) // MaxRequestSize (512 KB for faster initial screen bursts)
        }.array()

        val caps = generalCap + bitmapCap + orderCap + bitmapCacheCap + controlCap + activationCap +
            pointerCap + shareCap + inputCap + virtualChannelCap + multifragmentCap
        val sourceDesc = "RDP\u0000".toByteArray(Charsets.US_ASCII)
        val body = ByteBuffer.allocate(10 + sourceDesc.size + 4 + caps.size).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(shareId)
            putShort(0x03EA) // originatorId
            putShort(sourceDesc.size.toShort())
            putShort((4 + caps.size).toShort())
            put(sourceDesc)
            putShort(11) // numberCapabilities
            putShort(0)
            put(caps)
        }.array()

        return wrapShareControlPdu(userId, PDU_CONFIRM_ACTIVE, body)
    }

    fun buildSynchronizePdu(userId: Int, shareId: Int): ByteArray {
        val body = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(1) // SYNCMSGTYPE_SYNC
            putShort(userId.toShort())
        }.array()
        return wrapShareDataPdu(userId, shareId, PDU2_SYNCHRONIZE, body)
    }

    fun buildControlPdu(userId: Int, shareId: Int, action: Int): ByteArray {
        val body = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(action.toShort())
            putShort(0)
            putInt(0)
        }.array()
        return wrapShareDataPdu(userId, shareId, PDU2_CONTROL, body)
    }

    fun buildFontListPdu(userId: Int, shareId: Int): ByteArray {
        val body = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0); putShort(0); putShort(0x0003); putShort(50)
        }.array()
        return wrapShareDataPdu(userId, shareId, PDU2_FONTLIST, body)
    }

    fun buildMouseInputPdu(userId: Int, shareId: Int, pointerFlags: Int, x: Int, y: Int): ByteArray {
        val event = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(1) // numEvents
            putShort(0) // pad
            putInt(0) // eventTime
            putShort(0x8001.toShort()) // INPUT_EVENT_MOUSE
            putShort(pointerFlags.toShort())
            putShort(x.toShort())
            putShort(y.toShort())
        }.array()
        return wrapShareDataPdu(userId, shareId, PDU2_INPUT, event)
    }

    fun buildKeyInputPdu(userId: Int, shareId: Int, flags: Int, scancode: Int): ByteArray {
        val event = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(1) // numEvents
            putShort(0) // pad
            putInt(0) // eventTime
            putShort(0x0004) // INPUT_EVENT_SCANCODE
            putShort(flags.toShort())
            putShort(scancode.toShort())
            putShort(0) // pad
        }.array()
        return wrapShareDataPdu(userId, shareId, PDU2_INPUT, event)
    }

    fun buildUnicodeInputPdu(userId: Int, shareId: Int, release: Boolean, codeUnit: Int): ByteArray {
        val flags = if (release) KBDFLAGS_RELEASE else 0
        val event = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(1) // numEvents
            putShort(0) // pad
            putInt(0) // eventTime
            putShort(0x0005) // INPUT_EVENT_UNICODE
            putShort(flags.toShort())
            putShort(codeUnit.toShort())
            putShort(0) // pad
        }.array()
        return wrapShareDataPdu(userId, shareId, PDU2_INPUT, event)
    }

    private fun wrapShareControlPdu(userId: Int, pduType: Int, body: ByteArray): ByteArray {
        val total = 6 + body.size
        val out = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(total.toShort())
            putShort(pduType.toShort())
            putShort(userId.toShort())
            put(body)
        }.array()
        return wrapMcsSendData(userId, MCS_GLOBAL_CHANNEL, out)
    }

    private fun wrapShareDataPdu(userId: Int, shareId: Int, pduType2: Int, body: ByteArray): ByteArray {
        val dataHeader = ByteBuffer.allocate(12 + body.size).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(shareId)
            put(0) // pad
            put(1) // streamId = STREAM_LOW
            putShort((body.size + 4).toShort()) // uncompressedLength includes pduType2..compressedLength
            put(pduType2.toByte())
            put(0) // compressedType
            putShort(0) // compressedLength
            put(body)
        }.array()
        return wrapShareControlPdu(userId, PDU_DATA, dataHeader)
    }

    /** Parses bitmap rectangles from a slow-path `UPDATETYPE_BITMAP` payload (starting at `numberRectangles`). */
    fun parseBitmapRects(payload: ByteArray, offset: Int): List<BitmapRect> {
        if (offset + 2 > payload.size) return emptyList()
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        buf.position(offset)
        val count = buf.short.toInt() and 0xFFFF
        val rects = ArrayList<BitmapRect>(count)
        for (i in 0 until count) {
            if (buf.remaining() < 18) break
            val destLeft = buf.short.toInt() and 0xFFFF
            val destTop = buf.short.toInt() and 0xFFFF
            val destRight = buf.short.toInt() and 0xFFFF
            val destBottom = buf.short.toInt() and 0xFFFF
            val width = buf.short.toInt() and 0xFFFF
            val height = buf.short.toInt() and 0xFFFF
            val bpp = buf.short.toInt() and 0xFFFF
            val flags = buf.short.toInt() and 0xFFFF
            val dataLen = buf.short.toInt() and 0xFFFF
            if (buf.remaining() < dataLen) break
            val data = ByteArray(dataLen)
            buf.get(data)
            val compressed = (flags and 0x0001) != 0
            // If BITMAP_COMPRESSION is set without NO_BITMAP_COMPRESSION_HDR (0x0400), skip 8-byte header
            val finalData = if (compressed && (flags and 0x0400) == 0 && data.size > 8) {
                data.copyOfRange(8, data.size)
            } else {
                data
            }
            rects.add(BitmapRect(destLeft, destTop, destRight, destBottom, width, height, bpp, compressed, finalData))
        }
        return rects
    }

    /** Blits a [BitmapRect] into an ARGB_8888 [framebuffer] of size [fbWidth] x [fbHeight]. */
    fun blitBitmapRect(rect: BitmapRect, framebuffer: IntArray, fbWidth: Int, fbHeight: Int, lock: Any = Any()) {
        if (rect.width <= 0 || rect.height <= 0 || rect.width > 4096 || rect.height > 4096) return
        if (rect.destLeft < 0 || rect.destTop < 0 || rect.destLeft >= fbWidth || rect.destTop >= fbHeight) return
        val pixels: IntArray = if (rect.compressed) {
            decompressRle(rect.data, rect.width, rect.height, rect.bitsPerPixel)
        } else {
            decodeRaw(rect.data, rect.width, rect.height, rect.bitsPerPixel)
        }
        val copyW = minOf(rect.width, fbWidth - rect.destLeft).coerceAtLeast(0)
        val copyH = minOf(rect.height, fbHeight - rect.destTop).coerceAtLeast(0)
        if (copyW <= 0 || copyH <= 0) return
        // Decoding above runs without the lock; only the short row copy blocks the UI thread's read.
        synchronized(lock) {
            for (y in 0 until copyH) {
                val srcRow = y * rect.width
                val dstRow = (rect.destTop + y) * fbWidth + rect.destLeft
                if (srcRow + copyW <= pixels.size && dstRow + copyW <= framebuffer.size) {
                    System.arraycopy(pixels, srcRow, framebuffer, dstRow, copyW)
                }
            }
        }
    }

    private fun decodeRaw(data: ByteArray, width: Int, height: Int, bpp: Int): IntArray {
        val out = IntArray(width * height)
        val bytesPerPixel = (bpp / 8).coerceAtLeast(1)
        // RDP uncompressed bitmaps are bottom-up scanlines.
        for (y in 0 until height) {
            val srcY = height - 1 - y
            for (x in 0 until width) {
                val idx = (srcY * width + x) * bytesPerPixel
                if (idx + bytesPerPixel > data.size) break
                out[y * width + x] = readPixel(data, idx, bpp)
            }
        }
        return out
    }

    // Reusable 64x64 scratch buffers for the single RDP reader thread to avoid GC pauses during animations.
    private val rleRawScratch = IntArray(4096)
    private val rleOutScratch = IntArray(4096)

    private fun decompressRle(data: ByteArray, width: Int, height: Int, bpp: Int): IntArray {
        val total = width * height
        val raw = if (total <= rleRawScratch.size) rleRawScratch.also { it.fill(0, 0, total) } else IntArray(total)
        val bytesPerPixel = (bpp / 8).coerceAtLeast(2)
        val whiteRaw = when (bpp) {
            15 -> 0x7FFF
            16 -> 0xFFFF
            else -> 0xFFFFFF
        }
        var fgPel = whiteRaw
        var insertFgPel = false
        var src = 0
        var dst = 0

        fun readRawPixel(): Int {
            if (src + bytesPerPixel > data.size) return 0
            var v = 0
            for (b in 0 until bytesPerPixel) {
                v = v or ((data[src++].toInt() and 0xFF) shl (b * 8))
            }
            return v
        }

        fun writeBgRun(count: Int) {
            var n = count.coerceAtMost(total - dst)
            if (n <= 0) return
            if (insertFgPel) {
                val above = if (dst >= width) raw[dst - width] else 0
                raw[dst++] = above xor fgPel
                n--
            }
            while (n-- > 0) {
                raw[dst] = if (dst >= width) raw[dst - width] else 0
                dst++
            }
            insertFgPel = true
        }

        fun writeFgRun(count: Int) {
            insertFgPel = false
            var n = count.coerceAtMost(total - dst)
            while (n-- > 0) {
                val above = if (dst >= width) raw[dst - width] else 0
                raw[dst++] = above xor fgPel
            }
        }

        fun writeFgBgImage(bitCount: Int, fixedMask: Int? = null) {
            insertFgPel = false
            var remaining = bitCount.coerceAtMost(total - dst)
            while (remaining > 0) {
                val mask = fixedMask ?: if (src < data.size) data[src++].toInt() and 0xFF else 0
                val bits = remaining.coerceAtMost(8)
                for (bit in 0 until bits) {
                    val above = if (dst >= width) raw[dst - width] else 0
                    raw[dst++] = if ((mask and (1 shl bit)) != 0) above xor fgPel else above
                }
                remaining -= bits
            }
        }

        fun readU16(): Int {
            if (src + 2 > data.size) return 0
            val lo = data[src++].toInt() and 0xFF
            val hi = data[src++].toInt() and 0xFF
            return lo or (hi shl 8)
        }

        while (src < data.size && dst < total) {
            val code = data[src++].toInt() and 0xFF
            when (code) {
                0xF0 -> writeBgRun(readU16()) // MEGA_MEGA_BG_RUN
                0xF1 -> writeFgRun(readU16()) // MEGA_MEGA_FG_RUN
                0xF2 -> writeFgBgImage(readU16()) // MEGA_MEGA_FGBG_IMAGE
                0xF3 -> { // MEGA_MEGA_COLOR_RUN
                    insertFgPel = false
                    val count = readU16().coerceAtMost(total - dst)
                    val px = readRawPixel()
                    repeat(count) { raw[dst++] = px }
                }
                0xF4 -> { // MEGA_MEGA_COLOR_IMAGE
                    insertFgPel = false
                    val count = readU16().coerceAtMost(total - dst)
                    repeat(count) { raw[dst++] = readRawPixel() }
                }
                0xF6 -> { // MEGA_MEGA_SET_FG_RUN
                    val count = readU16()
                    fgPel = readRawPixel()
                    writeFgRun(count)
                }
                0xF7 -> { // MEGA_MEGA_SET_FGBG_IMAGE
                    val count = readU16()
                    fgPel = readRawPixel()
                    writeFgBgImage(count)
                }
                0xF8 -> { // MEGA_MEGA_DITHERED_RUN
                    insertFgPel = false
                    val pairs = readU16()
                    val p1 = readRawPixel()
                    val p2 = readRawPixel()
                    repeat(pairs) {
                        if (dst < total) raw[dst++] = p1
                        if (dst < total) raw[dst++] = p2
                    }
                }
                0xF9 -> writeFgBgImage(8, 0x03) // SPECIAL_FGBG_1
                0xFA -> writeFgBgImage(8, 0x05) // SPECIAL_FGBG_2
                0xFD -> { // WHITE
                    insertFgPel = false
                    raw[dst++] = whiteRaw
                }
                0xFE -> { // BLACK
                    insertFgPel = false
                    raw[dst++] = 0
                }
                else -> when (code and 0xF0) {
                    0xC0 -> { // LITE_SET_FG_FG_RUN
                        val lo = code and 0x0F
                        val count = if (lo == 0 && src < data.size) (data[src++].toInt() and 0xFF) + 16 else lo
                        fgPel = readRawPixel()
                        writeFgRun(count)
                    }
                    0xD0 -> { // LITE_SET_FG_FGBG_IMAGE
                        val lo = code and 0x0F
                        val count = if (lo == 0 && src < data.size) (data[src++].toInt() and 0xFF) + 1 else lo * 8
                        fgPel = readRawPixel()
                        writeFgBgImage(count)
                    }
                    0xE0 -> { // LITE_DITHERED_RUN
                        insertFgPel = false
                        val lo = code and 0x0F
                        val pairs = if (lo == 0 && src < data.size) (data[src++].toInt() and 0xFF) + 16 else lo
                        val p1 = readRawPixel()
                        val p2 = readRawPixel()
                        repeat(pairs) {
                            if (dst < total) raw[dst++] = p1
                            if (dst < total) raw[dst++] = p2
                        }
                    }
                    else -> {
                        val orderId = code ushr 5
                        val lo = code and 0x1F
                        when (orderId) {
                            0 -> { // REGULAR_BG_RUN
                                val count = if (lo == 0 && src < data.size) (data[src++].toInt() and 0xFF) + 32 else lo
                                writeBgRun(count)
                            }
                            1 -> { // REGULAR_FG_RUN
                                val count = if (lo == 0 && src < data.size) (data[src++].toInt() and 0xFF) + 32 else lo
                                writeFgRun(count)
                            }
                            2 -> { // REGULAR_FGBG_IMAGE
                                val count = if (lo == 0 && src < data.size) (data[src++].toInt() and 0xFF) + 1 else lo * 8
                                writeFgBgImage(count)
                            }
                            3 -> { // REGULAR_COLOR_RUN
                                insertFgPel = false
                                val count = (if (lo == 0 && src < data.size) (data[src++].toInt() and 0xFF) + 32 else lo)
                                    .coerceAtMost(total - dst)
                                val px = readRawPixel()
                                repeat(count) { raw[dst++] = px }
                            }
                            4 -> { // REGULAR_COLOR_IMAGE
                                insertFgPel = false
                                val count = (if (lo == 0 && src < data.size) (data[src++].toInt() and 0xFF) + 32 else lo)
                                    .coerceAtMost(total - dst)
                                repeat(count) { raw[dst++] = readRawPixel() }
                            }
                            else -> break
                        }
                    }
                }
            }
        }

        // Flip bottom-up to top-down and convert native pixels to ARGB_8888
        val out = if (total <= rleOutScratch.size) rleOutScratch else IntArray(total)
        for (y in 0 until height) {
            val srcRow = (height - 1 - y) * width
            val dstRow = y * width
            for (x in 0 until width) {
                out[dstRow + x] = rawToArgb(raw[srcRow + x], bpp)
            }
        }
        return out
    }

    private val LUT5 = IntArray(32) { (it shl 3) or (it ushr 2) }
    private val LUT6 = IntArray(64) { (it shl 2) or (it ushr 4) }

    private fun rawToArgb(v: Int, bpp: Int): Int = when (bpp) {
        15 -> (0xFF shl 24) or (LUT5[(v ushr 10) and 0x1F] shl 16) or (LUT5[(v ushr 5) and 0x1F] shl 8) or LUT5[v and 0x1F]
        16 -> (0xFF shl 24) or (LUT5[(v ushr 11) and 0x1F] shl 16) or (LUT6[(v ushr 5) and 0x3F] shl 8) or LUT5[v and 0x1F]
        24, 32 -> (0xFF shl 24) or (v and 0x00FFFFFF).let {
            val b = it and 0xFF
            val g = (it ushr 8) and 0xFF
            val r = (it ushr 16) and 0xFF
            (r shl 16) or (g shl 8) or b
        }
        else -> 0xFF000000.toInt()
    }

    /**
     * Heuristic to detect an I-beam text cursor from a Fast-Path Pointer `andMask` (1bpp).
     * In Windows, `IDC_IBEAM` has a narrow opaque vertical bar (width <= 9px, height >= 12px).
     */
    fun isIBeamAndMask(andMask: ByteArray, width: Int, height: Int): Boolean {
        if (width <= 0 || height < 12) return false
        val rowBytes = ((width + 15) / 16) * 2
        if (andMask.size < rowBytes * height) return false
        var minX = width
        var maxX = -1
        var minY = height
        var maxY = -1
        for (y in 0 until height) {
            val rowOff = y * rowBytes
            for (x in 0 until width) {
                val b = andMask[rowOff + (x ushr 3)].toInt() and 0xFF
                val bit = (b ushr (7 - (x and 7))) and 1
                if (bit == 0) { // opaque pixel in AND mask
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) return false
        val opaqueW = maxX - minX + 1
        val opaqueH = maxY - minY + 1
        return opaqueW in 1..9 && opaqueH >= 12 && opaqueH > opaqueW * 2
    }

    private fun readPixel(data: ByteArray, idx: Int, bpp: Int): Int = when (bpp) {
        15 -> {
            val v = (data[idx].toInt() and 0xFF) or ((data[idx + 1].toInt() and 0xFF) shl 8)
            (0xFF shl 24) or (LUT5[(v ushr 10) and 0x1F] shl 16) or (LUT5[(v ushr 5) and 0x1F] shl 8) or LUT5[v and 0x1F]
        }
        16 -> {
            val v = (data[idx].toInt() and 0xFF) or ((data[idx + 1].toInt() and 0xFF) shl 8)
            (0xFF shl 24) or (LUT5[(v ushr 11) and 0x1F] shl 16) or (LUT6[(v ushr 5) and 0x3F] shl 8) or LUT5[v and 0x1F]
        }
        24, 32 -> {
            val b = data[idx].toInt() and 0xFF
            val g = data[idx + 1].toInt() and 0xFF
            val r = data[idx + 2].toInt() and 0xFF
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        else -> 0xFF000000.toInt()
    }

    private fun x224Data(payload: ByteArray): ByteArray {
        val out = ByteArray(3 + payload.size)
        out[0] = 0x02
        out[1] = 0xF0.toByte()
        out[2] = 0x80.toByte()
        System.arraycopy(payload, 0, out, 3, payload.size)
        return out
    }

    private fun berLength(len: Int): ByteArray = when {
        len < 128 -> byteArrayOf(len.toByte())
        len < 256 -> byteArrayOf(0x81.toByte(), len.toByte())
        else -> byteArrayOf(0x82.toByte(), (len ushr 8).toByte(), (len and 0xFF).toByte())
    }

    private fun berInt(value: Int): ByteArray {
        val bytes = when {
            value in 0..127 -> byteArrayOf(value.toByte())
            value in 128..32767 -> byteArrayOf((value ushr 8).toByte(), (value and 0xFF).toByte())
            else -> byteArrayOf((value ushr 16).toByte(), (value ushr 8).toByte(), (value and 0xFF).toByte())
        }
        return byteArrayOf(0x02, bytes.size.toByte()) + bytes
    }

    private fun berBoolean(v: Boolean): ByteArray = byteArrayOf(0x01, 0x01, if (v) 0xFF.toByte() else 0x00)

    private fun berOctetString(data: ByteArray): ByteArray = byteArrayOf(0x04) + berLength(data.size) + data

    private fun berSequence(tag: Int, data: ByteArray): ByteArray = byteArrayOf(tag.toByte()) + berLength(data.size) + data
}
