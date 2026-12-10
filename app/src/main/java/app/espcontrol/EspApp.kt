package app.espcontrol

import android.app.Application
import app.espcontrol.data.DeviceStore
import app.espcontrol.hub.DeviceHub

class EspApp : Application() {
    lateinit var hub: DeviceHub
        private set

    override fun onCreate() {
        super.onCreate()
        hub = DeviceHub(this, DeviceStore(this))
        hub.start()
    }
}
