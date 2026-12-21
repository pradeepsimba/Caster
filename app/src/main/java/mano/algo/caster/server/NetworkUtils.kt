package mano.algo.caster.server

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import java.net.Inet4Address
import java.net.NetworkInterface

object NetworkUtils {

    /** Resolved local IPv4 address, whether it sits on a phone hotspot, and the underlying [Network] if known. */
    data class LanInfo(
        val address: Inet4Address,
        val isHotspot: Boolean,
        val network: Network?,
    )

    // (Not "p2p": a Wi-Fi Direct group of Smart View or Quick Share would be taken for the home network.)
    private val LAN_INTERFACE_PREFIXES = listOf("wlan", "swlan", "ap", "eth")

    /**
     * Resolves the phone's IPv4 address, hotspot status, and [Network] in a single pass.
     * Cellular addresses are deliberately ignored: a TV on the home network can never reach them.
     *
     * Blocking but fast (no network I/O); call from a background dispatcher anyway.
     */
    fun resolveLanInfo(context: Context): LanInfo? {
        lanNetworkAddress(context)?.let { (address, local, network) ->
            return LanInfo(address, local, network)
        }
        return fromNetworkInterfaces()?.let { LanInfo(it, isHotspot = true, network = null) }
    }

    /**
     * Resolves the phone's IPv4 address on the local network (Wi-Fi, Ethernet, or its own hotspot).
     * Cellular addresses are deliberately ignored: a TV on the home network can never reach them.
     *
     * Blocking but fast (no network I/O); call from a background dispatcher anyway.
     */
    fun resolveLocalIpv4(context: Context): Inet4Address? =
        fromConnectivityManager(context) ?: fromNetworkInterfaces()

    /**
     * True when the address belongs to the phone's own hotspot. Android 16 registers it as a Wi-Fi network
     * flagged LOCAL_NETWORK; older versions register nothing, so only the interface fallback finds it.
     * A hotspot's chip drops name-lookup (mDNS) packets while the screen is off, so the IP address is the
     * one to rely on there.
     */
    fun isHotspot(context: Context): Boolean {
        val found = lanNetworkAddress(context) ?: return fromNetworkInterfaces() != null
        return found.second
    }

    private fun fromConnectivityManager(context: Context): Inet4Address? = lanNetworkAddress(context)?.first

    /** The home network itself (not only its address), for connections that must go out through it. Null on a phone's own hotspot. */
    fun lanNetwork(context: Context): Network? = lanNetworkAddress(context)?.third

    /** The first LAN IPv4 address and whether it sits on a hotspot (local-only) network. */
    private fun lanNetworkAddress(context: Context): Triple<Inet4Address, Boolean, Network>? {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        @Suppress("DEPRECATION")
        val networks = cm.allNetworks
        for (network in networks) {
            val caps = cm.getNetworkCapabilities(network) ?: continue
            // A VPN that runs over Wi-Fi reports Wi-Fi too, but its address isn't one a TV on the Wi-Fi can reach.
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) continue
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            ) continue
            val address = cm.getLinkProperties(network)?.linkAddresses.orEmpty()
                .map { it.address }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress } ?: continue
            val local = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_LOCAL_NETWORK)
            return Triple(address, local, network)
        }
        return null
    }

    enum class WifiBand { GHZ_2_4, GHZ_5_PLUS, ETHERNET, UNKNOWN }

    /**
     * Detects whether the active LAN transport is 5 GHz+ Wi-Fi, Ethernet, or 2.4 GHz / hotspot.
     * Hotspot (SoftAP) bands are not exposed to non-system apps on Android, so hotspots default to
     * [UNKNOWN] (treated conservatively like 2.4 GHz).
     */
    fun detectWifiBand(context: Context): WifiBand {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        if (cm != null) {
            @Suppress("DEPRECATION")
            for (network in cm.allNetworks) {
                val caps = cm.getNetworkCapabilities(network) ?: continue
                if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) continue
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return WifiBand.ETHERNET
                if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue
                val local = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_LOCAL_NETWORK)
                if (local) return WifiBand.UNKNOWN
                val freq = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    (caps.transportInfo as? WifiInfo)?.frequency ?: -1
                } else -1
                if (freq > 0) return bandFromFrequency(freq)
            }
        }
        if (isHotspot(context)) return WifiBand.UNKNOWN
        @Suppress("DEPRECATION")
        val freq = context.applicationContext.getSystemService(WifiManager::class.java)
            ?.connectionInfo?.frequency ?: -1
        return if (freq > 0) bandFromFrequency(freq) else WifiBand.UNKNOWN
    }

    /** True when the LAN is 5 GHz / 6 GHz Wi-Fi or Ethernet (safe for high-bitrate 4K streams). */
    fun isHighBandwidthLan(context: Context): Boolean = when (detectWifiBand(context)) {
        WifiBand.GHZ_5_PLUS, WifiBand.ETHERNET -> true
        WifiBand.GHZ_2_4, WifiBand.UNKNOWN -> false
    }

    private fun bandFromFrequency(freqMhz: Int): WifiBand = when {
        freqMhz >= 4900 -> WifiBand.GHZ_5_PLUS
        freqMhz in 2400..2500 -> WifiBand.GHZ_2_4
        else -> WifiBand.UNKNOWN
    }

    /** Fallback that also covers the phone acting as a Wi-Fi hotspot (no "network" is registered then). */
    private fun fromNetworkInterfaces(): Inet4Address? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .filter { nif -> LAN_INTERFACE_PREFIXES.any { nif.name.startsWith(it, ignoreCase = true) } }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
    }.getOrNull()
}
