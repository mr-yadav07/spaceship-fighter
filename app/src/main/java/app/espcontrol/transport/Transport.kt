package app.espcontrol.transport

import app.espcontrol.core.RouteKind

/** A raw packet received on one route. [source] identifies the BLE address or MQTT device ID. */
class Rx(val route: RouteKind, val bytes: ByteArray, val source: String)
