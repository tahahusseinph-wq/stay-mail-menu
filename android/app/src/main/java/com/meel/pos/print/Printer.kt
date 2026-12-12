package com.meel.pos.print

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

/** Network thermal printers (RAW / port 9100), on the same Wi-Fi network as the phone. */
object Printer {
    const val PORT = 9100

    /** Returns the first IPv4 subnet prefix (like 192.168.1) of the Wi-Fi or LAN interface. */
    fun localPrefix(): String? {
        val ifaces = NetworkInterface.getNetworkInterfaces()?.toList() ?: return null
        val ordered = ifaces.sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }
        for (ni in ordered) {
            if (!ni.isUp || ni.isLoopback) continue
            for (addr in ni.inetAddresses) {
                if (addr is Inet4Address && !addr.isLoopbackAddress) {
                    return addr.hostAddress?.substringBeforeLast('.')
                }
            }
        }
        return null
    }

    /** Scans the local /24 network for devices with port 9100 open. */
    suspend fun scan(): List<String> = withContext(Dispatchers.IO) {
        val prefix = localPrefix() ?: return@withContext emptyList()
        val limit = Semaphore(64)
        coroutineScope {
            (1..254).map { n ->
                async {
                    limit.withPermit {
                        val ip = "$prefix.$n"
                        if (isOpen(ip)) ip else null
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }

    private fun isOpen(ip: String): Boolean = try {
        Socket().use { s ->
            s.connect(InetSocketAddress(ip, PORT), 350)
            true
        }
    } catch (e: Exception) {
        false
    }

    suspend fun send(ip: String, data: ByteArray) = withContext(Dispatchers.IO) {
        Socket().use { s ->
            s.connect(InetSocketAddress(ip, PORT), 4000)
            s.soTimeout = 8000
            s.getOutputStream().apply {
                write(data)
                flush()
            }
            // give the printer a moment to take the data before the socket closes
            Thread.sleep(300)
        }
    }
}
