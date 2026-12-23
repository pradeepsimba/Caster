package mano.algo.caster.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Lightweight TCP reachability probe for showing online/offline health badges
 * on saved connection profiles.
 */
object ConnectionHealth {
    suspend fun isReachable(host: String, port: Int, timeoutMs: Int = 900): Boolean =
        withContext(Dispatchers.IO) {
            if (host.isBlank() || port !in 1..65535) return@withContext false
            runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host.trim(), port), timeoutMs)
                }
                true
            }.getOrDefault(false)
        }
}
