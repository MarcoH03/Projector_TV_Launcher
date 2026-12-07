package com.marcoh03.projectorlauncher.cinema

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.util.concurrent.ConcurrentHashMap

data class FoundServer(val url: String, val name: String)

/**
 * Finds Home Cinema servers on the home network:
 *  1. by name, if the server announces itself as "_homecinema._tcp" (see docs/HOME_CINEMA_INTEGRATION.md);
 *  2. otherwise by asking every address of the local network (x.x.x.1–254) on port 8484.
 */
object Discovery {
    const val SERVICE_TYPE = "_homecinema._tcp."

    suspend fun find(context: Context): List<FoundServer> = coroutineScope {
        val byName = async { nsd(context) }
        val byScan = async { scan(context) }
        (byName.await() + byScan.await()).distinctBy { it.url }
    }

    /** Our own IPv4 address and prefix, e.g. 192.168.1.37/24. */
    fun localNetwork(context: Context): Pair<Inet4Address, Int>? {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val lp: LinkProperties = cm.getLinkProperties(cm.activeNetwork) ?: return null
        val la = lp.linkAddresses.firstOrNull { it.address is Inet4Address && !it.address.isLoopbackAddress } ?: return null
        return (la.address as Inet4Address) to la.prefixLength
    }

    private suspend fun scan(context: Context): List<FoundServer> = withContext(Dispatchers.IO) {
        val (addr, _) = localNetwork(context) ?: return@withContext emptyList()
        val b = addr.address
        val prefix = "${b[0].toInt() and 255}.${b[1].toInt() and 255}.${b[2].toInt() and 255}"
        val self = b[3].toInt() and 255
        val gate = Semaphore(48)
        coroutineScope {
            (1..254).filter { it != self }.map { host ->
                async {
                    gate.withPermit {
                        val url = "http://$prefix.$host:${CinemaApi.PORT}"
                        val status = runCatching { CinemaApi(url).status(timeoutMs = 700) }.getOrNull()
                        if (status != null && CinemaApi.isCinemaStatus(status)) FoundServer(url, nameFrom(status, "$prefix.$host")) else null
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }

    /** The computer's name, from the addresses the server lists (http://Marcos-MacBook.local:8484). */
    fun nameFrom(status: org.json.JSONObject, fallback: String): String {
        val list = status.optJSONArray("addresses") ?: return fallback
        for (i in 0 until list.length()) {
            val host = list.optString(i).substringAfter("://").substringBefore(':')
            if (host.endsWith(".local")) return host.removeSuffix(".local").replace('-', ' ')
        }
        return fallback
    }

    private suspend fun nsd(context: Context): List<FoundServer> {
        val nsd = context.getSystemService(NsdManager::class.java) ?: return emptyList()
        val found = ConcurrentHashMap<String, FoundServer>()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                    override fun onServiceResolved(info: NsdServiceInfo) {
                        @Suppress("DEPRECATION")
                        val host = info.host?.hostAddress ?: return
                        val url = "http://$host:${info.port}"
                        found[url] = FoundServer(url, info.serviceName)
                    }
                })
            }
        }
        try {
            nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: Exception) { return emptyList() }
        withTimeoutOrNull(4000) { delay(4000) }
        runCatching { nsd.stopServiceDiscovery(listener) }
        return found.values.toList()
    }
}
