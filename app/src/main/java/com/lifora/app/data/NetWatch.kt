package com.lifora.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether the phone has a connection (the browser's navigator.onLine and "online" / "offline" events).
 * [start] while the app is on screen, [stop] when it leaves. [backOnline] fires each time the connection returns.
 */
class NetWatch(context: Context?) {
    private val cm = context?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val _online = MutableStateFlow(true)
    val online: StateFlow<Boolean> = _online.asStateFlow()
    private val _backOnline = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val backOnline: SharedFlow<Unit> = _backOnline.asSharedFlow()
    private var callback: ConnectivityManager.NetworkCallback? = null

    private fun hasInternet(): Boolean {
        val c = cm ?: return true
        val caps = runCatching { c.getNetworkCapabilities(c.activeNetwork) }.getOrNull() ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** For tests and previews. */
    fun set(online: Boolean) { val was = _online.value; _online.value = online; if (online && !was) _backOnline.tryEmit(Unit) }

    fun start() {
        val c = cm ?: return
        if (callback != null) return
        _online.value = hasInternet()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { set(true) }
            override fun onLost(network: Network) { set(hasInternet()) }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                set(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
            }
        }
        callback = cb
        runCatching { c.registerDefaultNetworkCallback(cb) }
    }

    fun stop() {
        val cb = callback ?: return
        callback = null
        runCatching { cm?.unregisterNetworkCallback(cb) }
    }
}
