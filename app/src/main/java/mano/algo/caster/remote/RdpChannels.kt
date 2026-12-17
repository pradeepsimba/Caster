package mano.algo.caster.remote

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Virtual channel helpers for RDP Audio (`RDPSND`) and Dynamic Virtual Channels (`DRDYNVC` / `MS-RDPEGFX`).
 */
object RdpChannels {
    const val CHANNEL_RDPSND = "rdpsnd"
    const val CHANNEL_DRDYNVC = "drdynvc"
    const val CHANNEL_CLIPRDR = "cliprdr"

    // RDPSND PDU types
    const val SNDC_WAVE = 0x02
    const val SNDC_WAVECONFIRM = 0x05
    const val SNDC_TRAINING = 0x06
    const val SNDC_FORMATS = 0x07

    // CLIPRDR message types (MS-RDPECLIP)
    const val CB_MONITOR_READY = 0x0001
    const val CB_FORMAT_LIST = 0x0002
    const val CB_FORMAT_LIST_RESPONSE = 0x0003
    const val CB_FORMAT_DATA_REQUEST = 0x0004
    const val CB_FORMAT_DATA_RESPONSE = 0x0005
    const val CB_CLIP_CAPS = 0x0007
    const val CB_RESPONSE_OK = 0x0001
    const val CF_UNICODETEXT = 13
    const val CF_FILEGROUPDESCRIPTORW = 49291 // FileGroupDescriptorW registered format id

    // DRDYNVC command types (upper nibble of byte 0)
    const val DYNVC_CAPS_RSP = 0x50

    // MS-RDPEGFX command IDs
    const val RDPGFX_CMDID_CAPSADVERTISE = 0x0012
    const val RDPGFX_CAPVERSION_10 = 0x000A0000

    data class AudioWave(
        val timestamp: Int,
        val blockNo: Int,
        val pcmData: ByteArray,
    )

    /** Builds `CS_NET` (0xC003) GCC user data block requesting static virtual channels. */
    fun buildCsNet(channelNames: List<String> = listOf(CHANNEL_RDPSND, CHANNEL_DRDYNVC)): ByteArray {
        val totalLen = 8 + channelNames.size * 12
        val buf = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(0xC003.toShort()) // CS_NET
        buf.putShort(totalLen.toShort())
        buf.putInt(channelNames.size)
        for (name in channelNames) {
            val raw = ByteArray(8)
            val bytes = name.toByteArray(Charsets.US_ASCII)
            System.arraycopy(bytes, 0, raw, 0, minOf(bytes.size, 7))
            buf.put(raw)
            buf.putInt(0x80000000.toInt()) // CHANNEL_OPTION_INITIALIZED
        }
        return buf.array()
    }

    /** Wraps a virtual channel payload with the 8-byte Channel PDU Header (CHANNEL_FLAG_FIRST | CHANNEL_FLAG_LAST). */
    fun wrapChannelPdu(userId: Int, channelId: Int, payload: ByteArray): ByteArray {
        val hdr = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(payload.size)
            putInt(0x00000003) // CHANNEL_FLAG_FIRST | CHANNEL_FLAG_LAST
        }.array()
        return RdpProtocol.wrapMcsSendData(userId, channelId, hdr + payload)
    }

    /** Extracts MCS channel ID from an X.224 + MCS SendDataIndication packet, or -1 if invalid. */
    fun extractMcsChannelId(mcsPayload: ByteArray): Int {
        if (mcsPayload.size < 8) return -1
        if ((mcsPayload[3].toInt() and 0xFF) != 0x68) return -1
        return ((mcsPayload[6].toInt() and 0xFF) shl 8) or (mcsPayload[7].toInt() and 0xFF)
    }

    /** Parses `SNDC_FORMATS` or `SNDC_WAVE` / `SNDC_TRAINING` from an RDPSND channel payload (after 8-byte channel header). */
    fun buildRdpsndFormatsReply(): ByteArray {
        // Advertise 16-bit PCM 44100 Hz stereo (wFormatTag = 1)
        val out = ByteArrayOutputStream()
        out.write(SNDC_FORMATS)
        out.write(0)
        // BodySize (2 bytes LE): 20 header + 18 format = 38
        out.write(38); out.write(0)
        val body = ByteBuffer.allocate(38).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(0x00000001) // TSSNDCAPS_ALIVE
            putInt(0xFFFFFFFF.toInt()) // dwVolume
            putInt(0) // dwPitch
            putShort(0) // wDGramPort
            putShort(1) // wNumberOfFormats
            put(0) // cLastBlockConfirmed
            putShort(6) // wVersion
            put(0) // bPad
            // AUDIO_FORMAT (18 bytes)
            putShort(1) // WAVE_FORMAT_PCM
            putShort(2) // nChannels
            putInt(44100) // nSamplesPerSec
            putInt(44100 * 4) // nAvgBytesPerSec
            putShort(4) // nBlockAlign
            putShort(16) // wBitsPerSample
            putShort(0) // cbSize
        }.array()
        out.write(body)
        return out.toByteArray()
    }

    fun buildRdpsndConfirm(timestamp: Int, blockNo: Int): ByteArray {
        val buf = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(SNDC_WAVECONFIRM.toByte())
        buf.put(0)
        buf.putShort(4)
        buf.putShort(timestamp.toShort())
        buf.put(blockNo.toByte())
        buf.put(0)
        return buf.array()
    }

    fun buildRdpsndTrainingReply(trainingBody: ByteArray): ByteArray {
        val ts = if (trainingBody.size >= 6) {
            ByteBuffer.wrap(trainingBody, 4, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
        } else 0
        val buf = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(SNDC_TRAINING.toByte())
        buf.put(0)
        buf.putShort(4)
        buf.putShort(ts.toShort())
        buf.putShort(0) // wPackSize = 0
        return buf.array()
    }

    fun buildCliprdrCaps(): ByteArray {
        val buf = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(CB_CLIP_CAPS.toShort())
        buf.putShort(0)
        buf.putInt(16) // dataLen
        buf.putShort(1) // cCapabilitiesSets
        buf.putShort(0) // pad
        buf.putShort(1) // capabilitySetType = CB_CAPSTYPE_GENERAL
        buf.putShort(12) // lengthCapability
        buf.putInt(2) // version = CB_CAPS_VERSION_2
        buf.putInt(0x00000002) // generalFlags = CB_USE_LONG_FORMAT_NAMES
        return buf.array()
    }

    fun buildCliprdrFormatList(includeFileDrop: Boolean = false): ByteArray {
        val entries = buildList {
            add(CF_UNICODETEXT to ByteArray(0))
            if (includeFileDrop) {
                add(CF_FILEGROUPDESCRIPTORW to "FileGroupDescriptorW\u0000".toByteArray(Charsets.UTF_16LE))
            }
        }
        val payloadLen = entries.sumOf { 4 + it.second.size + 2 }
        val buf = ByteBuffer.allocate(8 + payloadLen).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(CB_FORMAT_LIST.toShort())
        buf.putShort(0)
        buf.putInt(payloadLen)
        for ((fmtId, nameBytes) in entries) {
            buf.putInt(fmtId)
            if (nameBytes.isNotEmpty()) buf.put(nameBytes)
            buf.putShort(0) // null terminator
        }
        return buf.array()
    }

    fun buildCliprdrFormatListResponse(ok: Boolean = true): ByteArray {
        val buf = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(CB_FORMAT_LIST_RESPONSE.toShort())
        buf.putShort((if (ok) CB_RESPONSE_OK else 0x0002).toShort())
        buf.putInt(0)
        return buf.array()
    }

    fun buildCliprdrDataRequest(formatId: Int = CF_UNICODETEXT): ByteArray {
        val buf = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(CB_FORMAT_DATA_REQUEST.toShort())
        buf.putShort(0)
        buf.putInt(4)
        buf.putInt(formatId)
        return buf.array()
    }

    fun buildCliprdrTextDataResponse(text: String): ByteArray {
        val utf16 = (text.replace("\n", "\r\n") + "\u0000").toByteArray(Charsets.UTF_16LE)
        val buf = ByteBuffer.allocate(8 + utf16.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(CB_FORMAT_DATA_RESPONSE.toShort())
        buf.putShort(CB_RESPONSE_OK.toShort())
        buf.putInt(utf16.size)
        buf.put(utf16)
        return buf.array()
    }

    fun parseCliprdrHeader(channelBody: ByteArray): Triple<Int, Int, Int>? {
        if (channelBody.size < 8) return null
        val bb = ByteBuffer.wrap(channelBody).order(ByteOrder.LITTLE_ENDIAN)
        return Triple(bb.short.toInt() and 0xFFFF, bb.short.toInt() and 0xFFFF, bb.int)
    }

    fun parseCliprdrUnicodeText(channelBody: ByteArray): String? {
        val hdr = parseCliprdrHeader(channelBody) ?: return null
        if (hdr.first != CB_FORMAT_DATA_RESPONSE || (hdr.second and CB_RESPONSE_OK) == 0) return null
        val dataLen = minOf(hdr.third, channelBody.size - 8).coerceAtLeast(0)
        if (dataLen < 2) return ""
        val raw = String(channelBody, 8, dataLen, Charsets.UTF_16LE)
        return raw.trimEnd('\u0000').replace("\r\n", "\n")
    }

    fun parseRdpsndWave(channelBody: ByteArray): AudioWave? {
        if (channelBody.size < 16) return null
        val msgType = channelBody[0].toInt() and 0xFF
        if (msgType != SNDC_WAVE) return null
        val bb = ByteBuffer.wrap(channelBody).order(ByteOrder.LITTLE_ENDIAN)
        val ts = bb.getShort(4).toInt() and 0xFFFF
        val blockNo = channelBody[8].toInt() and 0xFF
        val pcm = channelBody.copyOfRange(16, channelBody.size)
        return AudioWave(ts, blockNo, pcm)
    }

    /** Builds DRDYNVC Capabilities Response (version 2). */
    fun buildDrdynvcCapsResponse(): ByteArray = byteArrayOf(
        DYNVC_CAPS_RSP.toByte(),
        0x00,
        0x02, 0x00, // Version 2
    )

    /** Builds `RDPGFX_CAPS_ADVERTISE_PDU` advertising `RDPGFX_CAPVERSION_10` (H.264 AVC420 capable). */
    fun buildRdpegfxCapsAdvertise(): ByteArray {
        val buf = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(RDPGFX_CMDID_CAPSADVERTISE.toShort()) // cmdId
        buf.putShort(0) // flags
        buf.putInt(24) // pduLength
        buf.putShort(1) // capsSetCount
        buf.putShort(0) // pad
        buf.putInt(RDPGFX_CAPVERSION_10) // version
        buf.putInt(4) // capsDataLength
        buf.putInt(0) // flags (AVC420 enabled)
        return buf.array()
    }
}

/**
 * Plays decoded 44.1 kHz stereo 16-bit PCM audio frames received on the RDP `rdpsnd` channel.
 */
class RdpAudioPlayer {
    private var track: AudioTrack? = null

    fun playPcm(pcm: ByteArray) {
        if (pcm.isEmpty()) return
        val t = ensureTrack() ?: return
        runCatching { t.write(pcm, 0, pcm.size) }
    }

    @Synchronized
    private fun ensureTrack(): AudioTrack? {
        track?.let { return it }
        val minBuf = AudioTrack.getMinBufferSize(44100, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) return null
        return runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(44100)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build(),
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
                .also {
                    it.play()
                    track = it
                }
        }.getOrNull()
    }

    fun release() {
        val t = track
        track = null
        runCatching { t?.stop() }
        runCatching { t?.release() }
    }
}
