@file:OptIn(ExperimentalForeignApi::class)

package com.lifora.app.data

import com.lifora.app.platform.PlatformContext
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.Network.nw_path_get_status
import platform.Network.nw_path_monitor_cancel
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_monitor_t
import platform.Network.nw_path_status_unsatisfied
import platform.darwin.dispatch_get_main_queue

/** Whether the iPhone has a connection; it says so itself when that changes. [backOnline] fires each time the connection returns. */
class NetWatch(@Suppress("UNUSED_PARAMETER") context: PlatformContext?) {
    private val _online = MutableStateFlow(true)
    val online: StateFlow<Boolean> = _online.asStateFlow()
    private val _backOnline = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val backOnline: SharedFlow<Unit> = _backOnline.asSharedFlow()
    private var monitor: nw_path_monitor_t = null

    /** For tests and previews. */
    fun set(online: Boolean) { val was = _online.value; _online.value = online; if (online && !was) _backOnline.tryEmit(Unit) }

    fun start() {
        if (monitor != null) return
        monitor = nw_path_monitor_create().also { m ->
            nw_path_monitor_set_queue(m, dispatch_get_main_queue())
            nw_path_monitor_set_update_handler(m) { p -> set(nw_path_get_status(p) != nw_path_status_unsatisfied) }
            nw_path_monitor_start(m)
        }
    }

    fun stop() { monitor?.let { nw_path_monitor_cancel(it) }; monitor = null }
}
