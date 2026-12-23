package mano.algo.caster.server

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log

/**
 * Advertises the sharing server as a DNS-SD `_http._tcp` service through Android's own [NsdManager], so apps and TVs that
 * browse the network can find the phone. It uses the system's mDNS daemon, so unlike [MdnsResponder] it doesn't compete with
 * the Cast library for port 5353 and is safe on every Android version. (Android's NsdManager does not publish a chosen
 * `<name>.local` host name on older versions, which is why [MdnsResponder] stays for that.)
 */
class NsdAdvertiser(context: Context) {
    private val manager = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private var listener: NsdManager.RegistrationListener? = null

    @Synchronized
    fun start(name: String, port: Int) {
        stop()
        val nsd = manager ?: return
        val info = NsdServiceInfo().apply {
            serviceName = name
            serviceType = "_http._tcp"
            setPort(port)
            setAttribute("app", "caster")
        }
        val l = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) { Log.i(TAG, "Advertised as ${info.serviceName}") }
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) { Log.w(TAG, "NSD registration failed: $errorCode") }
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
        }
        runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, l) }
            .onSuccess { listener = l }
            .onFailure { Log.w(TAG, "NSD unavailable", it) }
    }

    @Synchronized
    fun stop() {
        val l = listener ?: return
        listener = null
        runCatching { manager?.unregisterService(l) }
    }

    private companion object {
        const val TAG = "NsdAdvertiser"
    }
}
