package id.navbridge

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.os.*
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private var tick by mutableIntStateOf(0)

    override fun onResume() { super.onResume(); tick++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { Dashboard() } } }
    }

    @Composable
    private fun Dashboard() {
        val p = prefs()
        val access = remember(tick) {
            Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
                ?.contains(packageName) == true
        }
        val canPost = remember(tick) { getSystemService(NotificationManager::class.java).areNotificationsEnabled() }
        val battery = remember(tick) { getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName) }
        var cooldown by remember { mutableFloatStateOf(p.getInt("cooldown", 8).toFloat()) }

        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("NavBridge", style = MaterialTheme.typography.headlineMedium)
            Status("Akses Notifikasi", access) {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
            Status("Izin kirim notifikasi", canPost) {
                if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
                if (!canPost) startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
            Status("Bebas hemat baterai", battery) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
            Toggle("Jembatan aktif", "enabled", true)
            Toggle("Simbol panah Unicode (mati = teks aman)", "arrows", false)
            Toggle("Cancel + push ulang (mati = update)", "repush", false)
            Toggle("Alert sekali saja (only alert once)", "alertOnce", false)
            Text("Cooldown: ${cooldown.toInt()} detik")
            Slider(cooldown, { cooldown = it }, valueRange = 3f..30f,
                onValueChangeFinished = { p.edit().putInt("cooldown", cooldown.toInt()).apply() })
            Button({ Bridge.send(this@MainActivity,
                if (p.getBoolean("arrows", false)) "→ 150 m" else "[KANAN] 150 m",
                "Jl. Soekarno-Hatta (12 mnt)") }) { Text("Tes kirim ke jam") }
            Text("Teks mentah terakhir dari Maps (buka ulang app untuk memperbarui):")
            Text(remember(tick) { p.getString("raw", "-") ?: "-" })
        }
    }

    @Composable
    private fun Status(label: String, ok: Boolean, open: () -> Unit) =
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text((if (ok) "✅ " else "❌ ") + label, Modifier.weight(1f))
            OutlinedButton(open) { Text("Atur") }
        }

    @Composable
    private fun Toggle(label: String, key: String, default: Boolean) {
        var on by remember { mutableStateOf(prefs().getBoolean(key, default)) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f))
            Switch(on, { on = it; prefs().edit().putBoolean(key, it).apply() })
        }
    }
}
