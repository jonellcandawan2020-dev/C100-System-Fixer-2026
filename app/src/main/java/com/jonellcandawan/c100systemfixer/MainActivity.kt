package com.jonellcandawan.c100systemfixer

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.StatFs
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val Black = Color(0xFF101010)
private val Panel = Color(0xFF1D1D1D)
private val Yellow = Color(0xFFFFD400)
private val Muted = Color(0xFFB8B8B8) // subdued text

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("c100fixer", Context.MODE_PRIVATE)
        setContent {
            var accepted by remember { mutableStateOf(prefs.getBoolean("accepted", false)) }
            var page by remember { mutableStateOf("Home") }
            var used by remember { mutableLongStateOf(storageUsed()) }
            var free by remember { mutableLongStateOf(storageFree()) }
            MaterialTheme(colorScheme = darkColorScheme(primary = Yellow, onPrimary = Black, background = Black, surface = Panel, onSurface = Color.White)) {
                Column(Modifier.fillMaxSize().background(Black)) {
                    Row(Modifier.fillMaxWidth().background(Panel).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("C100", color = Black, fontWeight = FontWeight.Black, modifier = Modifier.background(Yellow).padding(10.dp))
                        Spacer(Modifier.width(12.dp))
                        Column { Text("SYSTEM FIXER", color = Yellow, fontWeight = FontWeight.Black, letterSpacing = 2.sp); Text("REALME C100 4G • 2026", color = Muted, fontSize = 10.sp) }
                    }
                    when (page) {
                        "Home" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Device Overview", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            InfoCard("Device", "${Build.MANUFACTURER} ${Build.MODEL}\nAndroid ${Build.VERSION.RELEASE}")
                            InfoCard("RAM variant", "The marketed 4GB/8GB variant cannot be reliably identified by every Android device API. Check device settings to confirm.")
                            InfoCard("Internal storage", "${fmt(used)} used • ${fmt(free)} available in app data volume")
                            Button(onClick = { used = storageUsed(); free = storageFree(); page = "Diagnostics" }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = Black)) { Text("SMART SCAN") }
                            listOf("One-Click Optimization" to "Safe checks and recommendations only.", "Developer Optimization" to "Protected settings may require manual changes.", "Gaming Guide" to "Safe Mobile Legends performance tips.", "App Diagnostics" to "Review app settings and permissions.", "Other Tools" to "Battery, storage and device guidance.").forEach { (title, desc) ->
                                Card(onClick = { page = title }, colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(16.dp)) { Text(title, color = Yellow, fontWeight = FontWeight.Bold); Text(desc, color = Muted, fontSize = 12.sp) }
                                }
                            }
                            Text("Developed by Jonell Candawan", color = Muted, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
                        }
                        "Diagnostics" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Smart Scan Results", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            InfoCard("Device information", "CHECKED • ${Build.MANUFACTURER} ${Build.MODEL}")
                            InfoCard("Storage", "CHECKED • ${fmt(used)} used • ${fmt(free)} available in app data volume")
                            InfoCard("System update", "CHECK MANUALLY • Android does not expose a reliable universal update status to ordinary apps.")
                            OutlinedButton(onClick = { openSetting("android.settings.SYSTEM_UPDATE_SETTINGS") }, modifier = Modifier.fillMaxWidth()) { Text("OPEN SYSTEM UPDATE SETTINGS") }
                            OutlinedButton(onClick = { openSetting(Settings.ACTION_INTERNAL_STORAGE_SETTINGS) }, modifier = Modifier.fillMaxWidth()) { Text("OPEN STORAGE SETTINGS") }
                            Text("No system settings or personal files have been changed.", color = Muted, fontSize = 12.sp)
                        }
                        else -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(page, color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            InfoCard("Important", when(page) {
                                "One-Click Optimization" -> "This starter version provides safe checks and guidance. It does not claim to boost RAM, kill essential services, or silently change protected settings."
                                "Developer Optimization" -> "Enable Developer Options manually if needed. USB debugging is NOT required. Some settings cannot be changed by ordinary apps."
                                "Gaming Guide" -> "Use a stable network, keep the phone cool, close unused apps manually, and choose graphics settings the device can sustain. No game files are modified."
                                "App Diagnostics" -> "Android limits access to other apps' private data. Review app info, permissions and battery usage in Settings."
                                else -> "Battery and temperature readings vary by device. Storage cleanup is manual only; this app never deletes personal files automatically."
                            })
                        }
                    }
                    NavigationBar(containerColor = Panel) {
                        listOf("Home", "Diagnostics", "Logs", "Settings").forEach { item ->
                            NavigationBarItem(selected = page == item, onClick = { page = item }, icon = { Text(when(item) { "Home" -> "⌂"; "Diagnostics" -> "✓"; "Logs" -> "≡"; else -> "⚙" }) }, label = { Text(item, fontSize = 10.sp) })
                        }
                    }
                }
                if (!accepted) Disclaimer(onAgree = { accepted = true; prefs.edit().putBoolean("accepted", true).apply() }, onExit = { finish() })
            }
        }
    }
    private fun storageUsed(): Long { val s = StatFs(filesDir.absolutePath); return s.totalBytes - s.availableBytes }
    private fun storageFree(): Long = StatFs(filesDir.absolutePath).availableBytes
    private fun openSetting(action: String) { try { startActivity(Intent(action)) } catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
}

@Composable private fun InfoCard(title: String, detail: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) { Text(title, color = Yellow, fontWeight = FontWeight.Bold); Spacer(Modifier.height(4.dp)); Text(detail, color = Color.White, fontSize = 13.sp) }
    }
}
@Composable private fun Disclaimer(onAgree: () -> Unit, onExit: () -> Unit) {
    var read by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
        Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Column(Modifier.padding(20.dp).heightIn(max = 560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("DISCLAIMER", color = Yellow, fontSize = 22.sp, fontWeight = FontWeight.Black)
                Text("C100 System Fixer 2026 is an independent project developed by Jonell Candawan. It is not affiliated with, endorsed by, or officially connected to realme. Use is voluntary and at your own discretion. Review settings before applying changes. This app does not guarantee that all performance issues will be resolved. No optimization action is performed without your consent.", color = Color.White)
                Text("Developed by Jonell Candawan", color = Muted)
                if (!read) Button(onClick = { read = true }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = Black)) { Text("I HAVE READ THE DISCLAIMER") }
                else {
                    Button(onClick = onAgree, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = Black)) { Text("AGREE & CONTINUE") }
                    OutlinedButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) { Text("DISAGREE & EXIT") }
                }
            }
        }
    }
}
private fun fmt(bytes: Long): String = String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
