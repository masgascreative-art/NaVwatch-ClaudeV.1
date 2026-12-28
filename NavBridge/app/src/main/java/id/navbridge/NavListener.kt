package id.navbridge

import android.app.*
import android.content.Context
import android.os.*
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

fun Context.prefs() = getSharedPreferences("cfg", Context.MODE_PRIVATE)

object Bridge {
    private const val CHANNEL = "nav_bridge"
    private var id = 100

    fun send(c: Context, title: String, body: String) {
        val p = c.prefs()
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Navigasi ke jam", NotificationManager.IMPORTANCE_HIGH)
                .apply { enableVibration(true) })
        if (p.getBoolean("repush", false)) { nm.cancel(id); id = if (id > 10000) 100 else id + 1 }
        nm.notify(id, Notification.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setContentTitle(title).setContentText(body)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setOngoing(false)
            .setOnlyAlertOnce(p.getBoolean("alertOnce", false))
            .build())
    }

    fun clear(c: Context) = c.getSystemService(NotificationManager::class.java).cancelAll()
}

class NavListener : NotificationListenerService() {
    private val handler = Handler(Looper.getMainLooper())
    private val stop = Runnable { Bridge.clear(this); reset() }
    private var navKey: String? = null
    private var lastInstruction = ""
    private var lastContent = ""
    private var lastBucket = 0
    private var lastSent = 0L

    private fun reset() { navKey = null; lastInstruction = ""; lastContent = ""; lastBucket = 0; lastSent = 0 }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != "com.google.android.apps.maps") return
        val n = sbn.notification
        val x = n.extras
        fun get(k: String) = x.getCharSequence(k)?.toString().orEmpty()
        val title = get(Notification.EXTRA_TITLE)
        val text = get(Notification.EXTRA_TEXT)
        val sub = get(Notification.EXTRA_SUB_TEXT)
        val big = get(Notification.EXTRA_BIG_TEXT)
        // Hanya navigasi aktif: harus ongoing DAN berkategori navigasi / memuat jarak
        if (!sbn.isOngoing) return
        if (n.category != Notification.CATEGORY_NAVIGATION &&
            !NavParser.distanceRx.containsMatchIn("$title $text")) return

        handler.removeCallbacks(stop)
        navKey = sbn.key
        prefs().edit().putString("raw", "title: $title\ntext: $text\nsub: $sub\nbig: $big").apply()
        if (!prefs().getBoolean("enabled", true)) return

        val nav = NavParser.parse(title, text, sub, big)
        val instruction = "${nav.dir}|${nav.road}"
        val bucket = nav.meters?.let { m -> listOf(500, 200, 100, 50, 10).count { m <= it } } ?: lastBucket
        val tag = if (prefs().getBoolean("arrows", false)) nav.dir.arrow else "[${nav.dir.label}]"
        val head = "$tag ${nav.distance}".trim()
        val body = nav.road.ifBlank { "Ikuti rute" } + if (nav.eta.isNotEmpty()) " (${nav.eta})" else ""
        val content = "$head|$body"
        val now = SystemClock.elapsedRealtime()
        val changed = instruction != lastInstruction
        val crossed = bucket > lastBucket
        val cooled = content != lastContent && now - lastSent >= prefs().getInt("cooldown", 8) * 1000L
        if (changed || crossed || cooled) {
            Bridge.send(this, head, body)
            lastInstruction = instruction; lastContent = content; lastSent = now; lastBucket = bucket
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        // Jeda 3 detik agar pembaruan cancel+post dari Maps tidak dianggap selesai
        if (sbn.key == navKey) handler.postDelayed(stop, 3000)
    }

    override fun onListenerDisconnected() { handler.removeCallbacks(stop); Bridge.clear(this); reset() }
}
