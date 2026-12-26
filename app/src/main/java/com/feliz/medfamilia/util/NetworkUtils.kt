package com.feliz.medfamilia.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object NetworkUtils {

    private const val TAG = "NetworkUtils"

    private val _isConnected = MutableStateFlow(true)
    val isConnected: StateFlow<Boolean> = _isConnected

    private var registered = false

    private fun hasValidInternet(capabilities: NetworkCapabilities?): Boolean =
        capabilities != null &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && (
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            )

    private fun isAnyNetworkConnected(
        connectivityManager: ConnectivityManager,
        excludingNetwork: Network? = null
    ): Boolean {
        val active = connectivityManager.activeNetwork
        if (active != null && active != excludingNetwork &&
            hasValidInternet(connectivityManager.getNetworkCapabilities(active))
        ) {
            return true
        }
        @Suppress("DEPRECATION")
        return connectivityManager.allNetworks.any { net ->
            net != excludingNetwork &&
                hasValidInternet(connectivityManager.getNetworkCapabilities(net))
        }
    }

    fun register(context: Context) {
        val appContext = context.applicationContext
        val connectivityManager =
            appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

        _isConnected.value = isAnyNetworkConnected(connectivityManager)
        Log.d(TAG, "Initial connection state: ${_isConnected.value}")
        if (registered) return
        registered = true

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        runCatching {
            connectivityManager.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    _isConnected.value = hasValidInternet(connectivityManager.getNetworkCapabilities(network)) ||
                        isAnyNetworkConnected(connectivityManager)
                    Log.d(TAG, "Network available: ${_isConnected.value}")
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    _isConnected.value = hasValidInternet(networkCapabilities) ||
                        isAnyNetworkConnected(connectivityManager)
                }

                override fun onLost(network: Network) {
                    _isConnected.value = isAnyNetworkConnected(connectivityManager, excludingNetwork = network)
                    Log.d(TAG, "Network lost: ${_isConnected.value}")
                }
            })
        }.onFailure { err ->
            registered = false
            Log.w(TAG, "Failed to register network callback: ${err.message}")
        }
    }

    fun checkConnection(context: Context): Boolean {
        val connectivityManager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val connected = isAnyNetworkConnected(connectivityManager)
        _isConnected.value = connected
        Log.d(TAG, "checkConnection: $connected")
        return connected
    }
}