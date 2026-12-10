package app.espcontrol.transport

import app.espcontrol.core.RouteKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharedFlow

/** Raw packet received on one transport route. */
class Rx(val route: RouteKind, val bytes: ByteArray, val source: String)

/** Common lifecycle and packet stream contract implemented by BLE and cloud MQTT transports. */
interface Transport {
    val kind: RouteKind
    val incoming: SharedFlow<Rx>
    fun start(scope: CoroutineScope)
    fun stop()
}
