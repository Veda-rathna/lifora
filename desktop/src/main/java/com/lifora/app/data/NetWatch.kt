package com.lifora.app.data

import com.lifora.app.platform.PlatformContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.net.NetworkInterface

/**
 * Whether the computer has a connection: a network that is up and leads somewhere, looked at every few seconds (Java is not told about changes).
 * [backOnline] fires each time the connection returns.
 */
class NetWatch(@Suppress("UNUSED_PARAMETER") context: PlatformContext?) {
    private val _online = MutableStateFlow(true)
    val online: StateFlow<Boolean> = _online.asStateFlow()
    private val _backOnline = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val backOnline: SharedFlow<Unit> = _backOnline.asSharedFlow()
    private var job: Job? = null

    /** For tests and previews. */
    fun set(online: Boolean) { val was = _online.value; _online.value = online; if (online && !was) _backOnline.tryEmit(Unit) }

    private fun connected(): Boolean = runCatching {
        NetworkInterface.getNetworkInterfaces().asSequence().any { n -> n.isUp && !n.isLoopback && n.inetAddresses.asSequence().any { !it.isLinkLocalAddress && !it.isLoopbackAddress } }
    }.getOrDefault(true)

    fun start() {
        if (job != null) return
        job = CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { while (true) { set(connected()); delay(5_000) } }
    }

    fun stop() { job?.cancel(); job = null }
}
