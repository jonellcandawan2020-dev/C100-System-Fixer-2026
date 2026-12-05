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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val Yellow = Color(0xFFFFD400)
private val Dark = Color(0xFF101010)
private val Panel = Color(0xFF1D1D1D)
private val Muted = Color(0xFFB8B8B8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("c100fixer", Context.MODE_PRIVATE)
        setContent {
            var accepted by remember { mutableStateOf(prefs.getBoolean("accepted", false)) }
            var page by remember { mutableStateOf("Home") }
            var used by remember { mutableLongStateOf(storageUsed()) }
            var free by remember { mutableLongStateOf(storageFree()) }
            MaterialTheme(colorScheme = darkColorScheme(primary = Yellow, onPrimary = Dark, background = Dark, surface = Panel, onBackground = Color.White, onSurface = Color.White)) {
                Box(Modifier.fillMaxSize().background(Dark)) {
                    Column(Modifier.fillMaxSize()) {
                        Row(Modifier.fillMaxWidth().background(Panel).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(44.dp).background(Yellow, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                                Text("C100", color = Dark, fontWeight = FontWeight.Black)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("SYSTEM FIXER", color = Yellow, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                                Text("REALME C100 4G • 2026", color = Muted, fontSize = 10.sp)
                            }
                        }
                        when (page) {
                            "Home" -> HomePage(used, free, { used = storageUsed(); free = storageFree(); page = "Diagnostics" }, { page = it })
                            "Diagnostics" -> DiagnosticsPage(used, free, { openSystemUpdate() }, { openStorageSettings() })
                            "Logs" -> InfoPage("Optimization Logs", "No optimization actions have been applied yet. Only verified actions may be marked SUCCESS.")
                            "Settings" -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Settings", color = Yellow, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                InfoCard("App version", "1.0 • C100 System Fixer 2026")
                                InfoCard("About Me", "Created to help Realme C100 users understand common performance issues through safe diagnostics. Developed by Jonell Candawan.")
                                Button(onClick = { accepted = false; prefs.edit().putBoolean("accepted", false).apply() }, colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = Dark)) { Text("VIEW DISCLAIMER") }
                                Text("Facebook: facebook.com/share/18o1vnbzFd", color = Muted, fontSize = 12.sp)
                            }
                            "Other Tools" -> OtherToolsPage()
                            "Developer Optimization" -> InfoPage("Developer Optimization", "Developer Options must be enabled manually. USB debugging is NOT required. Protected settings may not be changeable by ordinary apps.")
                            "Gaming Guide" -> InfoPage("Gaming Guide", "For Mobile Legends: use a stable network, keep the phone cool, close unused apps manually, and choose graphics settings your device can sustain. This app does not modify game files.")
                            "App Diagnostics" -> InfoPage("App Diagnostics", "Review app storage, permissions and battery usage in Android Settings. App-specific diagnosis is limited by Android privacy rules.")
                            else -> InfoPage(page, "This feature provides guidance only where Android exposes the required information.")
                        }
                        Spacer(Modifier.weight(1f))
                        NavigationBar(containerColor = Panel) {
                            listOf("Home", "Diagnostics", "Logs", "Settings").forEach { item ->
                                NavigationBarItem(selected = page == item, onClick = { page = item }, icon = {
                                    Icon(when(item) { "Home" -> Icons.Default.Home; "Diagnostics" -> Icons.Default.FactCheck; "Logs" -> Icons.Default.ReceiptLong; else -> Icons.Default.Settings }, contentDescription = item)
                                }, label = { Text(item, fontSize = 10.sp) })
                            }
                        }
                    }
                    if (!accepted) Disclaimer({ accepted = true; prefs.edit().putBoolean("accepted", true).apply() }, { finish() })
                }
            }
        }
    }

    private fun storageUsed(): Long { val s = StatFs(filesDir.absolutePath); return s.totalBytes - s.availableBytes }
    private fun storageFree(): Long = StatFs(filesDir.absolutePath).availableBytes
    private fun openSystemUpdate() {
        try { startActivity(Intent(Settings.ACTION_SYSTEM_UPDATE_SETTINGS)) }
        catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }
    private fun openStorageSettings() {
        try { startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) }
        catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }
}

@Composable private fun HomePage(used: Long, free: Long, onScan: () -> Unit, navigate: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Device Overview", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        InfoCard("${Build.MANUFACTURER} ${Build.MODEL}", "Android ${Build.VERSION.RELEASE} • API ${Build.VERSION.SDK_INT}\nRAM variant: Android does not reliably expose the marketed 4GB/8GB variant to ordinary apps.")
        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.padding(16.dp)) {
                Text("Internal Storage", color = Yellow, fontWeight = FontWeight.Bold)
                Text("${fmt(used)} used • ${fmt(free)} available")
                LinearProgressIndicator(progress = { (used.toFloat() / (used + free).coerceAtLeast(1)).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), color = Yellow)
                Text("Measured from this app's accessible data volume; may differ from total shared phone storage.", color = Muted, fontSize = 11.sp)
            }
        }
        Button(onClick = onScan, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = Dark)) {
            Icon(Icons.Default.Search, null); Spacer(Modifier.width(8.dp)); Text("SMART SCAN", fontWeight = FontWeight.Bold)
        }
        Feature("One-Click Optimization", "Safe checks and recommendations; no fake RAM boost or automatic file deletion.", Icons.Default.Bolt) { navigate("Diagnostics") }
        Feature("Developer Optimization", "Learn about supported Android developer settings.", Icons.Default.Tune) { navigate("Developer Optimization") }
        Feature("Gaming Guide", "Safe tips for Mobile Legends and everyday use.", Icons.Default.SportsEsports) { navigate("Gaming Guide") }
        Feature("App Diagnostics", "Review app settings and limitations.", Icons.Default.Apps) { navigate("App Diagnostics") }
        Feature("Other Tools", "Battery, storage, temperature and device information.", Icons.Default.Build) { navigate("Other Tools") }
        Text("Developed by Jonell Candawan", color = Muted, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}
@Composable private fun Feature(title: String, detail: String, icon: androidx.compose.ui.graphics.vector.ImageVector, click: () -> Unit) {
    Card(onClick = click, colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Yellow, modifier = Modifier.size(27.dp)); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.Bold); Text(detail, color = Muted, fontSize = 12.sp) }
            Icon(Icons.Default.ChevronRight, null, tint = Yellow)
        }
    }
}
@Composable private fun DiagnosticsPage(used: Long, free: Long, update: () -> Unit, storage: () -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Smart Scan Results", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        InfoCard("Device information • CHECKED", "${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE}")
        InfoCard("Storage • CHECKED", "${fmt(used)} used • ${fmt(free)} available in app data volume")
        InfoCard("System update • CHECK MANUALLY", "Android does not provide ordinary apps a reliable universal update-availability check.")
        OutlinedButton(onClick = update, modifier = Modifier.fillMaxWidth()) { Text("OPEN SYSTEM UPDATE SETTINGS") }
        OutlinedButton(onClick = storage, modifier = Modifier.fillMaxWidth()) { Text("OPEN STORAGE SETTINGS") }
        Text("No system settings or personal files have been changed.", color = Muted, fontSize = 12.sp)
    }
}
@Composable private fun OtherToolsPage() {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Other Tools", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        InfoCard("Battery Monitor • GUIDANCE", "Review battery usage and charging information in Android Settings.")
        InfoCard("Storage Analyzer • GUIDANCE", "Open Android storage settings. This app does not delete files.")
        InfoCard("Temperature Monitor • LIMITED", "Battery temperature is not exposed consistently on all devices.")
        InfoCard("Internet Speed Test • NOT RUN", "No background speed test is performed by this app.")
        InfoCard("Full Device Information", "Model: ${Build.MODEL}\nManufacturer: ${Build.MANUFACTURER}\nAndroid: ${Build.VERSION.RELEASE}")
        InfoCard("Hardware Test • MANUAL", "Use guided manual checks for touch, display, speaker and vibration.")
    }
}
@Composable private fun InfoPage(title: String, body: String) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(title, color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp)); InfoCard(title, body)
    }
}
@Composable private fun InfoCard(title: String, body: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(15.dp)) { Text(title, fontWeight = FontWeight.Bold); Spacer(Modifier.height(5.dp)); Text(body, color = Muted, fontSize = 12.sp) }
    }
}
@Composable private fun Disclaimer(agree: () -> Unit, exit: () -> Unit) {
    var read by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
        Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Column(Modifier.padding(20.dp).heightIn(max = 580.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("DISCLAIMER", color = Yellow, fontWeight = FontWeight.Black, fontSize = 22.sp)
                Text("C100 System Fixer 2026 is an independent project developed by Jonell Candawan. This application is not affiliated with, endorsed by, sponsored by, or officially connected to realme or its subsidiaries. Use is voluntary and at your own discretion. Review settings before applying changes. This app does not guarantee that all performance issues will be resolved. No optimization action is performed without your consent.")
                Text("Developed by Jonell Candawan", color = Muted)
                if (!read) Button(onClick = { read = true }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = Dark)) { Text("I HAVE READ THE DISCLAIMER") }
                else {
                    Button(onClick = agree, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = Dark)) { Text("AGREE & CONTINUE") }
                    OutlinedButton(onClick = exit, modifier = Modifier.fillMaxWidth()) { Text("DISAGREE & EXIT") }
                }
            }
        }
    }
}
private fun fmt(bytes: Long): String = String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
