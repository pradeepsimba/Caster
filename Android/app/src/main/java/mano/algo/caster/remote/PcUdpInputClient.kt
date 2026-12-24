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
    @Volatile private var cachedAddr: InetAddress? = null
    @Volatile private var authKeySpec: SecretKeySpec? = null
    @Volatile private var socket: DatagramSocket? = null
    private val socketLock = Any()
    private val macLock = Any()
    private var cachedMac: Mac? = null
    private var cachedMacKey: SecretKeySpec? = null

    fun configure(host: String?, port: Int = DEFAULT_PORT, authKey: String? = null) {
        val cleanHost = host?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanHost != targetHost) {
            cachedAddr = null
        }
        targetHost = cleanHost
        targetPort = port.coerceIn(1, 65535)
        val keyBytes = authKey?.trim()?.takeIf { it.isNotEmpty() }?.toByteArray(Charsets.UTF_8)
        authKeySpec = keyBytes?.let { SecretKeySpec(it, "HmacSHA256") }
    }

    fun isConfigured(): Boolean = targetHost != null

    private fun activeVersion(): Byte = if (authKeySpec != null) VERSION_AUTH else VERSION

    suspend fun sendMove(dx: Int, dy: Int): Boolean = sendPacket(
        ByteBuffer.allocate(7).order(ByteOrder.LITTLE_ENDIAN)
            .put(MAGIC).put(activeVersion()).put(MSG_MOVE)
            .putShort(dx.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
            .putShort(dy.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
            .array(),
    )

    /** One whole game controller state ([GamepadPacket]); the PC releases every key if they stop coming. */
    suspend fun sendGamepad(seq: Int, state: GamepadState): Boolean =
        sendPacket(GamepadPacket.udpBody(activeVersion(), seq, state))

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

    private fun signWithSpec(payload: ByteArray, spec: SecretKeySpec): ByteArray {
        val tag = synchronized(macLock) {
            val mac = if (cachedMac != null && cachedMacKey == spec) {
                cachedMac!!
            } else {
                Mac.getInstance("HmacSHA256").also {
                    it.init(spec)
                    cachedMac = it
                    cachedMacKey = spec
                }
            }
            mac.doFinal(payload)
        }
        val out = ByteArray(payload.size + HMAC_TAG_LEN)
        System.arraycopy(payload, 0, out, 0, payload.size)
        System.arraycopy(tag, 0, out, payload.size, HMAC_TAG_LEN)
        return out
    }

    private suspend fun sendPacket(payload: ByteArray): Boolean = withContext(Dispatchers.IO) {
        val host = targetHost ?: return@withContext false
        val spec = authKeySpec
        val wire = if (spec != null) signWithSpec(payload, spec) else payload
        runCatching {
            val s = socket ?: synchronized(socketLock) {
                socket ?: DatagramSocket().also { socket = it }
            }
            val addr = cachedAddr ?: InetAddress.getByName(host).also { cachedAddr = it }
            s.send(DatagramPacket(wire, wire.size, addr, targetPort))
            true
        }.getOrDefault(false)
    }

    fun close() {
        synchronized(socketLock) {
            runCatching { socket?.close() }
            socket = null
        }
        cachedAddr = null
    }
}
