package com.yangyx.AnchorTerm.protocol

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NetworkStatus(
    val isConnected: Boolean = true,
    val transportType: String = "Wi-Fi",
    val switchedNotice: Boolean = false
)

class NetworkMonitor(context: Context) {
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private val _status = MutableStateFlow(currentStatus())
    val status: StateFlow<NetworkStatus> = _status.asStateFlow()

    private var lastTransport: String = _status.value.transportType

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val t = transportOf(network)
            val switched = t != lastTransport && lastTransport != "None"
            lastTransport = t
            _status.value = NetworkStatus(isConnected = true, transportType = t, switchedNotice = switched)
        }

        override fun onLost(network: Network) {
            val next = currentStatus()
            lastTransport = next.transportType
            _status.value = next.copy(switchedNotice = true)
        }
    }

    fun start() {
        runCatching { cm?.registerDefaultNetworkCallback(callback) }
    }

    fun stop() {
        runCatching { cm?.unregisterNetworkCallback(callback) }
    }

    fun acknowledgeSwitch() {
        _status.value = _status.value.copy(switchedNotice = false)
    }

    private fun currentStatus(): NetworkStatus = runCatching {
        val active = cm?.activeNetwork ?: return@runCatching NetworkStatus(false, "None", false)
        NetworkStatus(true, transportOf(active), false)
    }.getOrDefault(NetworkStatus(true, "Network", false))

    private fun transportOf(network: Network): String = runCatching {
        val caps = cm?.getNetworkCapabilities(network) ?: return@runCatching "Unknown"
        when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Network"
        }
    }.getOrDefault("Network")
}
