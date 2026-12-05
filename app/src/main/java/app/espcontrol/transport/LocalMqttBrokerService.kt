package app.espcontrol.transport

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder

class LocalMqttBrokerService : Service() {
    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Local device connection", NotificationManager.IMPORTANCE_LOW))
        }
        val notification = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL).setContentTitle("ESP Control Studio")
                .setContentText("Local Wi-Fi MQTT broker is ready").setSmallIcon(android.R.drawable.stat_notify_sync_noanim).build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this).setContentTitle("ESP Control Studio")
                .setContentText("Local Wi-Fi MQTT broker is ready").setSmallIcon(android.R.drawable.stat_notify_sync_noanim).build()
        }
        startForeground(1883, notification)
        LocalMqttBroker.get(this).start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY
    override fun onDestroy() {
        LocalMqttBroker.get(this).stop()
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object { private const val CHANNEL = "espcontrol_local_mqtt" }
}
