package com.basil.grocyscanner.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Whether Basil can reach its server right now, and why not. */
enum class ConnectionState {
    ONLINE,
    // The phone has no network at all
    NO_NETWORK,
    // There is a network, but the server timed out, refused or answered from a proxy that couldn't reach it
    SERVER_UNREACHABLE;

    val isOnline: Boolean get() = this == ONLINE
}

/**
 * Basil's one view of being online. Two sources feed it: Android's network callback (is
 * there a network at all), and every request to the configured server (did it answer).
 * A timeout or connection failure counts as offline, so a weak signal that technically has
 * a network still reads as offline until the server answers again.
 */
object Connectivity {

    private val hasNetwork = MutableStateFlow(true)
    private val serverReachable = MutableStateFlow(true)
    private val _state = MutableStateFlow(ConnectionState.ONLINE)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    // Counts each time the network comes back, so whoever syncs can react to it
    private val _reconnects = MutableStateFlow(0)
    val reconnects: StateFlow<Int> = _reconnects.asStateFlow()

    /** The server whose requests say whether Basil is online; other hosts (a server being tried out) don't. */
    @Volatile
    var serverUrl: String = ""

    val isOnline: Boolean get() = _state.value.isOnline

    private var started = false

    /** Starts listening to Android's network changes. Safe to call more than once. */
    @Synchronized
    fun start(context: Context) {
        if (started) return
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return
        started = true
        hasNetwork.value = manager.activeNetwork?.let { manager.getNetworkCapabilities(it) }?.usable() ?: false
        recompute()
        try {
            manager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) =
                    networkChanged(capabilities.usable())

                override fun onLost(network: Network) = networkChanged(false)

                override fun onUnavailable() = networkChanged(false)
            })
        } catch (e: Exception) {
            // Without the callback, requests alone still tell
            Log.w(TAG, "No network callback: ${e.message}")
        }
    }

    // Not NET_CAPABILITY_VALIDATED: a home Wi-Fi without internet can still reach a server on it
    private fun NetworkCapabilities.usable() = hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)

    private fun networkChanged(available: Boolean) {
        val was = hasNetwork.value
        hasNetwork.value = available
        if (available && !was) {
            // A new network: worth asking the server again rather than trusting the old failure
            serverReachable.value = true
            _reconnects.update { it + 1 }
        }
        recompute()
    }

    /** Whether a request to [url] tells anything about the configured server. */
    fun tracks(url: String): Boolean = serverUrl.isNotBlank() && url.startsWith(serverUrl)

    /** A request to the server got an answer with HTTP [code]. */
    fun answered(url: String, code: Int) {
        if (!tracks(url)) return
        // A reverse proxy (Home Assistant's ingress, nginx, a Cloudflare tunnel) answering for a server that's down
        setReachable(!com.basil.grocyscanner.data.remote.GrocyClientFactory.unreachableCode(code))
    }

    /** A request to the server failed without an answer: timeout, no route, connection refused. */
    fun failed(url: String) {
        if (tracks(url)) setReachable(false)
    }

    private fun setReachable(reachable: Boolean) {
        val was = serverReachable.value
        serverReachable.value = reachable
        recompute()
        if (reachable && !was) _reconnects.update { it + 1 }
    }

    private fun recompute() {
        _state.value = when {
            !hasNetwork.value -> ConnectionState.NO_NETWORK
            !serverReachable.value -> ConnectionState.SERVER_UNREACHABLE
            else -> ConnectionState.ONLINE
        }
    }

    /** For tests: back to online, with no server set. */
    internal fun reset() {
        hasNetwork.value = true
        serverReachable.value = true
        serverUrl = ""
        recompute()
    }

    private const val TAG = "Connectivity"
}
