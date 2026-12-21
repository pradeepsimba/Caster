package mano.algo.caster.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Ultra-low-latency binary UDP input sender matching `pc-remote/src/caster_pc_remote/udp_input.py`.
 * Supports HMAC-SHA256 authenticated packets (`VERSION_AUTH = 0x02`) when an auth key is configured.
 * Falls back cleanly (returns false) if UDP is unavailable or no target host is configured.
 */
object PcUdpInputClient {
    const val DEFAULT_PORT = 45777
    private const val MAGIC: Byte = 0xC5.toByte()
    private const val VERSION: Byte = 0x01
    private const val VERSION_AUTH: Byte = 0x02
    private const val HMAC_TAG_LEN = 8
    private const val MSG_MOVE: Byte = 1
    private const val MSG_CLICK: Byte = 2
    private const val MSG_WHEEL: Byte = 3
    private const val MSG_DOWN: Byte = 4
    private const val MSG_UP: Byte = 5

    @Volatile private var targetHost: String? = null
    @Volatile private var targetPort: Int = DEFAULT_PORT
    @Volatile private var authKeyBytes: ByteArray? = null
    @Volatile private var socket: DatagramSocket? = null

    fun configure(host: String?, port: Int = DEFAULT_PORT, authKey: String? = null) {
        targetHost = host?.trim()?.takeIf { it.isNotEmpty() }
        targetPort = port.coerceIn(1, 65535)
        authKeyBytes = authKey?.trim()?.takeIf { it.isNotEmpty() }?.toByteArray(Charsets.UTF_8)
    }

    fun isConfigured(): Boolean = targetHost != null

    private fun activeVersion(): Byte = if (authKeyBytes != null) VERSION_AUTH else VERSION

    suspend fun sendMove(dx: Int, dy: Int): Boolean = sendPacket(
        ByteBuffer.allocate(7).order(ByteOrder.LITTLE_ENDIAN)
            .put(MAGIC).put(activeVersion()).put(MSG_MOVE)
            .putShort(dx.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
            .putShort(dy.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
            .array(),
    )

    suspend fun sendClick(button: Int): Boolean = sendByteMsg(MSG_CLICK, button)
    suspend fun sendDown(button: Int): Boolean = sendByteMsg(MSG_DOWN, button)
    suspend fun sendUp(button: Int): Boolean = sendByteMsg(MSG_UP, button)

    suspend fun sendWheel(delta: Int): Boolean = sendPacket(
        ByteBuffer.allocate(5).order(ByteOrder.LITTLE_ENDIAN)
            .put(MAGIC).put(activeVersion()).put(MSG_WHEEL)
            .putShort(delta.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
            .array(),
    )

    private suspend fun sendByteMsg(type: Byte, value: Int): Boolean =
        sendPacket(byteArrayOf(MAGIC, activeVersion(), type, value.toByte()))

    internal fun signPacket(payload: ByteArray, key: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        val tag = mac.doFinal(payload)
        return payload + tag.copyOfRange(0, HMAC_TAG_LEN)
    }

    private suspend fun sendPacket(payload: ByteArray): Boolean = withContext(Dispatchers.IO) {
        val host = targetHost ?: return@withContext false
        val wire = authKeyBytes?.let { signPacket(payload, it) } ?: payload
        runCatching {
            val s = socket ?: DatagramSocket().also { socket = it }
            val addr = InetAddress.getByName(host)
            s.send(DatagramPacket(wire, wire.size, addr, targetPort))
            true
        }.getOrDefault(false)
    }

    fun close() {
        runCatching { socket?.close() }
        socket = null
    }
}
