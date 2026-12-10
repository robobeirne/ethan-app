package app.aurora.tv.device

import app.aurora.tv.Brand
import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

/** A Silo server seen on the local network. */
data class FoundServer(val name: String, val url: String)

/**
 * Finds Silo servers on the LAN over mDNS (`_silo._tcp`). Fire OS drops
 * multicast packets unless the app holds a multicast lock, so the lock lives
 * exactly as long as the search.
 */
class Discovery(context: Context) {
    private val nsd = context.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    fun servers(): Flow<List<FoundServer>> = callbackFlow {
        val lock = wifi?.createMulticastLock(Brand.KEY + "-discovery")?.apply { setReferenceCounted(false); acquire() }
        val found = linkedMapOf<String, FoundServer>()
        // Android before 14 resolves one service at a time; queue the rest.
        val pending = ConcurrentLinkedQueue<NsdServiceInfo>()
        val resolving = AtomicBoolean(false)

        fun next() {
            if (!resolving.compareAndSet(false, true)) return
            val info = pending.poll() ?: run { resolving.set(false); return }
            @Suppress("DEPRECATION")
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(s: NsdServiceInfo, code: Int) { resolving.set(false); next() }
                override fun onServiceResolved(s: NsdServiceInfo) {
                    val host = hostOf(s)
                    if (host != null) {
                        val scheme = s.attributes["scheme"]?.let { String(it) } ?: "http"
                        val path = s.attributes["path"]?.let { String(it) }?.trimEnd('/').orEmpty()
                        val url = "$scheme://$host:${s.port}$path"
                        found[s.serviceName] = FoundServer(s.serviceName, url)
                        trySend(found.values.toList())
                    }
                    resolving.set(false); next()
                }
            })
        }

        val listener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(type: String, code: Int) { trySend(emptyList()) }
            override fun onStopDiscoveryFailed(type: String, code: Int) {}
            override fun onDiscoveryStarted(type: String) { trySend(emptyList()) }
            override fun onDiscoveryStopped(type: String) {}
            override fun onServiceFound(s: NsdServiceInfo) { pending += s; next() }
            override fun onServiceLost(s: NsdServiceInfo) {
                if (found.remove(s.serviceName) != null) trySend(found.values.toList())
            }
        }
        nsd.discoverServices(SERVICE, NsdManager.PROTOCOL_DNS_SD, listener)
        awaitClose {
            runCatching { nsd.stopServiceDiscovery(listener) }
            runCatching { lock?.release() }
        }
    }

    private fun hostOf(s: NsdServiceInfo): String? {
        val addr = if (Build.VERSION.SDK_INT >= 34) s.hostAddresses.firstOrNull { it is java.net.Inet4Address } ?: s.hostAddresses.firstOrNull()
        else @Suppress("DEPRECATION") s.host
        val text = addr?.hostAddress ?: return null
        return if (':' in text) "[${text.substringBefore('%')}]" else text
    }

    private companion object { const val SERVICE = "_silo._tcp." }
}
