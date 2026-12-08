package com.nitsutech.noisemax.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.nitsutech.noisemax.shared.Constants
import com.nitsutech.noisemax.shared.NoiseMaxJson
import com.nitsutech.noisemax.shared.TvStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URL
import java.util.ArrayDeque

data class DiscoveredTv(
    val serviceName: String,
    val host: String,
    val port: Int,
)

class TvDiscoveryClient(context: Context) {
    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _discoveredTvs = MutableStateFlow<List<DiscoveredTv>>(emptyList())
    val discoveredTvs: StateFlow<List<DiscoveredTv>> = _discoveredTvs.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var subnetScanJob: Job? = null

    private val resolveQueue = ArrayDeque<NsdServiceInfo>()
    private var isResolving = false

    fun startDiscovery() {
        stopDiscovery()
        _discoveredTvs.value = emptyList()
        try {
            multicastLock = wifiManager.createMulticastLock("noisemax_mdns").apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Throwable) {
        }

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                _isScanning.value = true
            }

            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceType.contains("noisemax")) {
                    enqueueResolve(service)
                }
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                // Keep subnet-discovered entries if still reachable; only remove by exact service name when mDNS drops
            }

            override fun onDiscoveryStopped(serviceType: String) {
                if (subnetScanJob?.isActive != true) {
                    _isScanning.value = false
                }
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                if (subnetScanJob?.isActive != true) {
                    _isScanning.value = false
                }
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                if (subnetScanJob?.isActive != true) {
                    _isScanning.value = false
                }
            }
        }
        discoveryListener = listener
        try {
            nsdManager.discoverServices(Constants.MDNS_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: Throwable) {
        }

        startSubnetSweep()
    }

    fun stopDiscovery() {
        subnetScanJob?.cancel()
        subnetScanJob = null
        val listener = discoveryListener
        discoveryListener = null
        if (listener != null) {
            try {
                nsdManager.stopServiceDiscovery(listener)
            } catch (_: Throwable) {
            }
        }
        synchronized(resolveQueue) {
            resolveQueue.clear()
            isResolving = false
        }
        try {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        } catch (_: Throwable) {
        }
        multicastLock = null
        _isScanning.value = false
    }

    private fun startSubnetSweep() {
        subnetScanJob?.cancel()
        subnetScanJob = scope.launch {
            _isScanning.value = true
            try {
                val localIp = resolveLocalIpv4Address() ?: return@launch
                val prefix = localIp.substringBeforeLast('.')
                val semaphore = Semaphore(48)
                coroutineScope {
                    (1..254).map { hostOctet ->
                        async {
                            val candidateIp = "$prefix.$hostOctet"
                            if (candidateIp == localIp) return@async
                            semaphore.withPermit {
                                val tv = probeTvAt(candidateIp, Constants.DEFAULT_PORT)
                                if (tv != null) {
                                    mergeDiscovered(tv)
                                }
                            }
                        }
                    }.awaitAll()
                }
            } finally {
                if (discoveryListener == null) {
                    _isScanning.value = false
                }
            }
        }
    }

    private fun probeTvAt(host: String, port: Int): DiscoveredTv? {
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 650)
            }
        } catch (_: Throwable) {
            return null
        }

        var conn: HttpURLConnection? = null
        return try {
            val url = URL("http://$host:$port/api/status")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 1000
                readTimeout = 1200
            }
            if (conn.responseCode !in 200..299) return null
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val status = NoiseMaxJson.decodeFromString<TvStatus>(body)
            val safeName = "NoiseMax-${status.deviceName.replace(Regex("[^A-Za-z0-9_-]"), "").ifBlank { host }}"
            DiscoveredTv(serviceName = safeName, host = host, port = port)
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    @Synchronized
    private fun mergeDiscovered(item: DiscoveredTv) {
        val current = _discoveredTvs.value
        val existingByHost = current.firstOrNull { it.host == item.host && it.port == item.port }
        if (existingByHost != null) {
            // Prefer mDNS service name if already present, otherwise update
            return
        }
        _discoveredTvs.value = current + item
    }

    private fun resolveLocalIpv4Address(): String? {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                for (addr in intf.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (!ip.startsWith("169.254.")) return ip
                    }
                }
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    private fun enqueueResolve(service: NsdServiceInfo) {
        synchronized(resolveQueue) {
            resolveQueue.addLast(service)
            if (!isResolving) {
                resolveNext()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveNext() {
        val next = synchronized(resolveQueue) {
            if (resolveQueue.isEmpty()) {
                isResolving = false
                return
            }
            isResolving = true
            resolveQueue.removeFirst()
        }
        try {
            nsdManager.resolveService(
                next,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        resolveNext()
                    }

                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        val host = serviceInfo.host?.hostAddress
                        val port = serviceInfo.port
                        if (!host.isNullOrBlank() && port > 0) {
                            val item = DiscoveredTv(serviceInfo.serviceName, host, port)
                            synchronized(this@TvDiscoveryClient) {
                                val updated = _discoveredTvs.value
                                    .filterNot { it.host == host && it.port == port } + item
                                _discoveredTvs.value = updated
                            }
                        }
                        resolveNext()
                    }
                },
            )
        } catch (_: Throwable) {
            resolveNext()
        }
    }
}
