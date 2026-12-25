package com.goxel.bozkurtpil

import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

/** Tam mod: durum çubuğunun üstüne çizer. Hiçbir erişilebilirlik olayı dinlemez. */
class ErisimServisi : AccessibilityService() {
    private var sahne: Sahne? = null

    override fun onServiceConnected() {
        calisiyor = true
        stopService(Intent(this, KatmanServisi::class.java))
        sahne?.bitir()
        sahne = Sahne(this, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY).also { it.baslat() }
    }

    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); sahne?.yapilandirma() }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onUnbind(i: Intent?): Boolean { kapat(); return super.onUnbind(i) }
    override fun onDestroy() { kapat(); super.onDestroy() }
    private fun kapat() { calisiyor = false; sahne?.bitir(); sahne = null }

    companion object { @Volatile var calisiyor = false; private set }
}

/** Basit mod: "diğer uygulamaların üzerinde göster" izniyle, durum çubuğunun altında kalan katmana çizer. */
class KatmanServisi : Service() {
    private var sahne: Sahne? = null
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("sus", "Kolye açık", NotificationManager.IMPORTANCE_MIN))
        val b = Notification.Builder(this, "sus").setSmallIcon(R.drawable.kurt).setContentTitle("Bozkurt Pil açık").setOngoing(true)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, AnaEkran::class.java), PendingIntent.FLAG_IMMUTABLE)).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, b, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(1, b)
        if (ErisimServisi.calisiyor || !Settings.canDrawOverlays(this) || !Ayar(this).katman) { stopSelf(); return START_NOT_STICKY }
        if (sahne == null) sahne = Sahne(this, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY).also { it.baslat() }
        calisiyor = true
        return START_STICKY
    }

    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); sahne?.yapilandirma() }
    override fun onDestroy() { calisiyor = false; sahne?.bitir(); sahne = null; super.onDestroy() }

    companion object {
        @Volatile var calisiyor = false; private set
        fun baslat(c: Context) {
            if (ErisimServisi.calisiyor || !Ayar(c).katman || !Settings.canDrawOverlays(c)) return
            runCatching { c.startForegroundService(Intent(c, KatmanServisi::class.java)) }.onFailure { Log.w("BozkurtPil", "Servis baslatilamadi", it) }
        }
    }
}

class AcilisAlici : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = KatmanServisi.baslat(c)
}
