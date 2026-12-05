package com.jonellcandawan.c100systemfixer

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.StatFs
import android.provider.Settings
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import java.text.SimpleDateFormat
import java.util.Date
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Black = Color(0xFF101010)
private val Panel = Color(0xFF1D1D1D)
private val Yellow = Color(0xFFFFD400)
private val Muted = Color(0xFFB8B8B8)

class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("c100fixer", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var showDisclaimer by remember { mutableStateOf(!prefs.getBoolean("disclaimer_accepted_v2", false)) }
            var page by remember { mutableStateOf("Home") }
            var used by remember { mutableLongStateOf(storageUsed()) }
            var free by remember { mutableLongStateOf(storageFree()) }
            var battery by remember { mutableIntStateOf(batteryPercent()) }
            var network by remember { mutableStateOf(networkStatus()) }
            var result by remember { mutableStateOf("Ready. Run Smart Scan or One-Click Optimization.") }
            var busy by remember { mutableStateOf(false) }
            var activityLabel by remember { mutableStateOf("SYSTEM READY") }
            var devEnabled by remember { mutableStateOf(developerOptionsEnabled()) }
            var devDialog by remember { mutableStateOf<String?>(null) }
            val scope = rememberCoroutineScope()
            val logs = remember {
                mutableStateListOf<String>().apply {
                    prefs.getString("logs", "")?.split("\n")?.filter { it.isNotBlank() }?.let { addAll(it) }
                }
            }
            fun log(status: String, action: String, detail: String) {
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
                logs.add(0, stamp + " | " + status + " | " + action + " | " + detail)
                while (logs.size > 100) logs.removeAt(logs.lastIndex)
                prefs.edit().putString("logs", logs.joinToString("\n")).apply()
            }
            fun refresh() {
                used = storageUsed(); free = storageFree(); battery = batteryPercent(); network = networkStatus()
                result = "Device status refreshed."
            }
            fun runSmartScan() {
                if (busy) return
                scope.launch {
                    busy = true
                    activityLabel = "SCANNING DEVICE"
                    log("RUNNING", "Smart Scan", "Starting device overview scan...")
                    delay(350)
                    log("SUCCESS", "Device", Build.MANUFACTURER + " " + Build.MODEL + " • Android " + Build.VERSION.RELEASE)
                    activityLabel = "CHECKING STORAGE"
                    delay(350)
                    used = storageUsed(); free = storageFree()
                    log("SUCCESS", "Storage", fmt(used) + " used • " + fmt(free) + " free (app data volume)")
                    activityLabel = "CHECKING BATTERY"
                    delay(350)
                    battery = batteryPercent()
                    log("SUCCESS", "Battery", battery.toString() + "%")
                    activityLabel = "CHECKING NETWORK"
                    delay(350)
                    network = networkStatus()
                    log("SUCCESS", "Network", network)
                    result = "Smart Scan completed. See the log below for the overview."
                    log("SUCCESS", "Smart Scan", "All available overview checks completed.")
                    activityLabel = "SCAN COMPLETE"
                    busy = false
                }
            }
            fun runOptimization() {
                if (busy) return
                scope.launch {
                    busy = true
                    activityLabel = "STARTING OPTIMIZATION"
                    log("RUNNING", "One-Click Optimization", "Starting safe cleanup...")
                    delay(450)
                    activityLabel = "CHECKING APP CACHE"
                    log("RUNNING", "Cache Check", "Checking this app's temporary cache...")
                    delay(450)
                    val removed = clearOwnCache()
                    log("SUCCESS", "Cache Cleanup", "Removed " + fmt(removed) + " from this app's temporary cache only.")
                    activityLabel = "REFRESHING STATUS"
                    delay(350)
                    used = storageUsed(); free = storageFree(); battery = batteryPercent(); network = networkStatus()
                    log("SUCCESS", "Status Refresh", "Battery, network and app storage readings refreshed.")
                    result = "Safe optimization completed. Only this app's temporary cache was cleared."
                    log("SUCCESS", "One-Click Optimization", "Process completed.")
                    activityLabel = "OPTIMIZATION COMPLETE"
                    busy = false
                }
            }
            MaterialTheme(colorScheme = darkColorScheme(primary = Yellow, onPrimary = Black, background = Black, surface = Panel, onSurface = Color.White)) {
                if (showDisclaimer) {
                    DisclaimerIntro(
                        onAgree = {
                            prefs.edit().putBoolean("disclaimer_accepted_v2", true).apply()
                            showDisclaimer = false
                        }
                    )
                } else {
                Column(Modifier.fillMaxSize().background(Black).statusBarsPadding()) {
                    Row(Modifier.fillMaxWidth().background(Panel).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("C100", color = Black, fontWeight = FontWeight.Black, modifier = Modifier.background(Yellow).padding(10.dp))
                        Spacer(Modifier.width(12.dp))
                        Column { Text("SYSTEM FIXER", color = Yellow, fontWeight = FontWeight.Black, letterSpacing = 2.sp); Text("REALME C100 4G • 2026", color = Muted, fontSize = 10.sp) }
                    }
                    when (page) {
                        "Home" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("QUICK ACTIONS", color = Yellow, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.8.sp)
                            Button(onClick = { runOptimization() }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(62.dp), colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = Black, disabledContainerColor = Color(0xFF8A7600))) {
                                Text("⚡  ONE-CLICK OPTIMIZATION", fontWeight = FontWeight.Black, fontSize = 15.sp)
                            }
                            OutlinedButton(onClick = { runSmartScan() }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                                Text("SMART SCAN", fontWeight = FontWeight.Bold)
                            }
                            if (busy) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().background(Panel, androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).padding(12.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Yellow, strokeWidth = 2.dp)
                                    Column {
                                        Text(activityLabel, color = Yellow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        Text("Please wait while the checks run...", color = Muted, fontSize = 10.sp)
                                    }
                                }
                            } else {
                                Text(activityLabel, color = Yellow, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            Text("LIVE ACTIVITY LOG", color = Yellow, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.3.sp)
                            Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth().heightIn(min = 110.dp, max = 230.dp).verticalScroll(rememberScrollState()).padding(9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    if (logs.isEmpty()) Text("System ready. Tap Smart Scan or One-Click Optimization.", color = Muted, fontSize = 10.sp)
                                    logs.take(18).forEach { LogLine(it) }
                                }
                            }
                            Text("MORE TOOLS", color = Yellow, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.8.sp)
                            FeatureCard("Other Tools", "Battery, storage, temperature, network and device tools.") { page = "Other Tools" }
                            FeatureCard("Developer Optimization", "Guided Android settings shortcuts.") { page = "Developer Optimization" }
                            FeatureCard("Gaming Guide", "Safe gaming and Mobile Legends tips.") { page = "Gaming Guide" }
                            FeatureCard("App Diagnostics", "Android app and battery management settings.") { page = "App Diagnostics" }
                            Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("C100 SYSTEM FIXER 2026", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                                Text("Developed by Jonell Candawan", color = Yellow, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.4.sp)
                                Text("Disclaimer: Independent app • Not affiliated with realme • Use at your own discretion.", color = Muted, fontSize = 9.sp, lineHeight = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            }
                        }
                        "Diagnostics" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Smart Scan Results", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            InfoCard("Result", result)
                            InfoCard("Device", Build.MANUFACTURER + " " + Build.MODEL + " • Android " + Build.VERSION.RELEASE)
                            InfoCard("Storage", fmt(used) + " used • " + fmt(free) + " free in app data volume only")
                            InfoCard("Battery", battery.toString() + "%")
                            InfoCard("Network", network)
                            InfoCard("System update", "CHECK MANUALLY • Android does not expose a reliable universal update status to ordinary apps.")
                            ActionButton("RUN SCAN AGAIN") { refresh() }
                            ActionButton("OPEN SYSTEM UPDATE SETTINGS") { openSetting("android.settings.SYSTEM_UPDATE_SETTINGS"); log("OPENED", "System Update Settings", "Requested settings screen.") }
                            ActionButton("OPEN STORAGE SETTINGS") { openSetting(Settings.ACTION_INTERNAL_STORAGE_SETTINGS); log("OPENED", "Storage Settings", "Requested settings screen.") }
                        }
                        "One-Click Optimization" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("One-Click Optimization", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            InfoCard("Safe action", "This clears only C100 System Fixer's own temporary cache. It does not delete photos, files or other apps' data.")
                            InfoCard("Android limitation", "Ordinary apps cannot force-stop other apps, clear their private data, boost physical RAM or silently change protected system settings.")
                            AnimatedActionButton("START SAFE OPTIMIZATION", onClick = { runOptimization() })
                            InfoCard("Latest result", result)
                            ActionButton("VIEW OPTIMIZATION LOGS") { page = "Logs" }
                        }
                        "Developer Optimization" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Developer Optimization", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("DEVELOPER OPTIONS STATUS", color = Yellow, fontWeight = FontWeight.ExtraBold)
                                    Text(if (devEnabled) "ENABLED • Settings are available to configure" else "DISABLED • Enable this first to use the options below", color = if (devEnabled) Color(0xFF78D68B) else Color(0xFFFFB74D), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    OutlinedButton(onClick = { devEnabled = developerOptionsEnabled(); log("SUCCESS", "Developer Status", if (devEnabled) "Developer Options enabled." else "Developer Options disabled.") }, modifier = Modifier.fillMaxWidth()) { Text("REFRESH DEVELOPER STATUS") }
                                }
                            }
                            InfoCard("First-time setup", "If disabled, open About Phone and tap Build Number or Version seven times. The exact menu name may vary by realme UI.")
                            ActionButton("OPEN ABOUT PHONE") { openSetting(Settings.ACTION_DEVICE_INFO_SETTINGS); log("OPENED", "About Phone", "Opened device settings.") }
                            Text("PERFORMANCE SETTINGS", color = Yellow, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, letterSpacing = 1.sp)
                            FeatureCard("Animation Scale", "Choose Window, Transition and Animator scale values.") { devEnabled = developerOptionsEnabled(); devDialog = "Animation Scale" }
                            FeatureCard("Background Process Limit", "Choose a process-limit target and review the Android setting.") { devEnabled = developerOptionsEnabled(); devDialog = "Background Process Limit" }
                            FeatureCard("USB Debugging", "Review USB debugging and its security warning.") { devEnabled = developerOptionsEnabled(); devDialog = "USB Debugging" }
                            FeatureCard("Force GPU Rendering", "Check whether the option exists on this Android version.") { devEnabled = developerOptionsEnabled(); devDialog = "Force GPU Rendering" }
                            ActionButton("OPEN DEVELOPER OPTIONS") { devEnabled = developerOptionsEnabled(); if (devEnabled) { openSetting(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS); log("OPENED", "Developer Options", "Opened Android Developer Options.") } else { devDialog = "Enable Developer Options first" } }
                            Text("Android controls protected settings. Choices here guide you to the matching system page; the app will not report a setting as changed unless Android confirms it.", color = Muted, fontSize = 11.sp, lineHeight = 15.sp)
                            if (devDialog != null) {
                                val dialogTitle = devDialog!!
                                val blocked = !devEnabled
                                AlertDialog(
                                    onDismissRequest = { devDialog = null },
                                    title = { Text(if (blocked) "Enable Developer Options first" else dialogTitle, color = Yellow, fontWeight = FontWeight.Bold) },
                                    text = {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (blocked) {
                                                Text("Developer Options is currently OFF. Open About Phone, tap Build Number or Version seven times, then return here and refresh the status.", color = Color.White)
                                            } else when (dialogTitle) {
                                                "Animation Scale" -> {
                                                    Text("Select a target value. Android will open Developer Options so you can apply it to Window, Transition and Animator scales.", color = Color.White)
                                                    listOf("Off (0x)", "0.5x", "1x (default)", "1.5x", "2x", "5x", "10x").forEach { choice ->
                                                        TextButton(onClick = { devDialog = null; log("SELECTED", "Animation Scale", "Selected target $choice; Android setting must be applied manually."); openSetting(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) }, modifier = Modifier.fillMaxWidth()) { Text(choice, color = Yellow) }
                                                    }
                                                }
                                                "Background Process Limit" -> {
                                                    Text("Choose a target. Standard Limit is recommended for everyday use; restricting background apps can delay notifications.", color = Color.White)
                                                    listOf("Standard limit (recommended)", "At most 1 process", "At most 2 processes", "At most 3 processes", "At most 4 processes", "No background processes").forEach { choice ->
                                                        TextButton(onClick = { devDialog = null; log("SELECTED", "Background Process Limit", "Selected target $choice; apply manually in Android Developer Options."); openSetting(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) }, modifier = Modifier.fillMaxWidth()) { Text(choice, color = Yellow) }
                                                    }
                                                }
                                                "USB Debugging" -> {
                                                    Text("USB debugging allows a connected computer to issue developer commands. Enable it only when needed and approve only computers you trust.", color = Color.White)
                                                }
                                                else -> {
                                                    Text("Force GPU rendering may be absent or behave differently on newer Android versions. Check the option in Android Developer Options and leave it at the default if unsure.", color = Color.White)
                                                }
                                            }
                                        }
                                    },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            devDialog = null
                                            if (blocked) {
                                                openSetting(Settings.ACTION_DEVICE_INFO_SETTINGS)
                                                log("OPENED", "About Phone", "Developer Options was disabled; opened About Phone for setup.")
                                            } else {
                                                openSetting(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                                                log("OPENED", dialogTitle, "Opened Android Developer Options. Confirm or change the setting manually.")
                                            }
                                        }) { Text(if (blocked) "OPEN ABOUT PHONE" else "OPEN SETTINGS", color = Yellow) }
                                    },
                                    dismissButton = { TextButton(onClick = { devDialog = null }) { Text("CANCEL", color = Muted) } },
                                    containerColor = Panel
                                )
                            }
                        }
                        "Gaming Guide" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Gaming Guide", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            InfoCard("Before playing", "Close unused apps manually, keep storage free, avoid playing while hot and pause downloads.")
                            InfoCard("Mobile Legends", "Start with Smooth graphics. Lower shadows and effects if frame drops or heat occur.")
                            InfoCard("Network", "Use stable Wi-Fi or mobile data. Network quality affects lag.")
                            InfoCard("Heat", "Stop and let the phone cool if uncomfortably hot. Do not use extreme cooling.")
                            ActionButton("OPEN BATTERY SETTINGS") { openSetting(Intent.ACTION_POWER_USAGE_SUMMARY); log("OPENED", "Battery Usage", "Opened Android battery settings.") }
                        }
                        "App Diagnostics" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("App Diagnostics", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            InfoCard("Privacy", "Android protects other apps' private data. This app cannot inspect or repair their internal files.")
                            ActionButton("OPEN APP MANAGER") { openSetting(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS); log("OPENED", "App Manager", "Opened app settings.") }
                            ActionButton("OPEN BATTERY USAGE") { openSetting(Intent.ACTION_POWER_USAGE_SUMMARY); log("OPENED", "Battery Usage", "Opened battery settings.") }
                            ActionButton("OPEN THIS APP'S INFO") { openSetting(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:" + packageName); log("OPENED", "App Info", "Opened this app's settings.") }
                        }
                        "Other Tools" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Other Tools", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            InfoCard("Battery Monitor", battery.toString() + "% battery")
                            ActionButton("REFRESH DEVICE STATUS") { refresh() }
                            FeatureCard("Storage Analyzer", "Open Android storage settings.") { openSetting(Settings.ACTION_INTERNAL_STORAGE_SETTINGS); log("OPENED", "Storage Analyzer", "Opened storage settings.") }
                            FeatureCard("Temperature Monitor", "Read battery sensor temperature when available.") { page = "Temperature Monitor" }
                            FeatureCard("Internet Status Test", "Check Android's active network status; not a Mbps speed test.") { page = "Internet Status Test" }
                            FeatureCard("App Manager", "Manage apps through Android settings.") { openSetting(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS); log("OPENED", "App Manager", "Opened app settings.") }
                            FeatureCard("Full Device Information", "View model, Android, battery, network and storage readings.") { page = "Full Device Information" }
                            FeatureCard("Hardware Test", "Open built-in settings for manual checks.") { page = "Hardware Test" }
                            FeatureCard("Performance History", "See recorded app actions.") { page = "Logs" }
                            FeatureCard("Report Generator", "Generate and share current diagnostic readings.") { page = "Report Generator" }
                        }
                        "Temperature Monitor" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Temperature Monitor", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            val t = batteryTemperature()
                            InfoCard("Battery temperature", if (t == null) "NOT AVAILABLE" else String.format(Locale.getDefault(), "%.1f °C", t))
                            InfoCard("Note", "This is battery sensor temperature, not CPU temperature.")
                            ActionButton("REFRESH") { log("SUCCESS", "Temperature Check", "Battery sensor checked.") }
                        }
                        "Internet Status Test" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Internet Status Test", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            InfoCard("Connection", network)
                            InfoCard("Note", "This reports Android connectivity, not measured internet speed in Mbps.")
                            ActionButton("CHECK CONNECTION") { network = networkStatus(); log("SUCCESS", "Network Check", network) }
                        }
                        "Full Device Information" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Full Device Information", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            InfoCard("Manufacturer / Model", Build.MANUFACTURER + " / " + Build.MODEL)
                            InfoCard("Android", Build.VERSION.RELEASE + " • API " + Build.VERSION.SDK_INT)
                            InfoCard("Device / Product", Build.DEVICE + " / " + Build.PRODUCT)
                            InfoCard("Battery / Network", battery.toString() + "% • " + network)
                            InfoCard("App storage", fmt(used) + " used • " + fmt(free) + " free")
                            InfoCard("RAM variant", "Not reliably exposed by standard Android APIs. Confirm marketed RAM and extended RAM in phone settings.")
                        }
                        "Hardware Test" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Hardware Test", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            InfoCard("Automated test", "NOT SUPPORTED universally. Android has no standard public API for a full screen, speaker, camera and sensor test.")
                            ActionButton("OPEN DISPLAY SETTINGS") { openSetting(Settings.ACTION_DISPLAY_SETTINGS); log("OPENED", "Display Settings", "Opened display settings.") }
                            ActionButton("OPEN SOUND SETTINGS") { openSetting(Settings.ACTION_SOUND_SETTINGS); log("OPENED", "Sound Settings", "Opened sound settings.") }
                            ActionButton("OPEN CAMERA") { try { startActivity(Intent("android.media.action.IMAGE_CAPTURE")); log("OPENED", "Camera", "Camera app requested.") } catch (_: Exception) { log("FAILED", "Camera", "No camera app found.") } }
                        }
                        "Report Generator" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Diagnostic Report", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            val report = "C100 SYSTEM FIXER 2026\nDevice: " + Build.MANUFACTURER + " " + Build.MODEL + "\nAndroid: " + Build.VERSION.RELEASE + "\nBattery: " + battery + "%\nNetwork: " + network + "\nApp storage used: " + fmt(used) + "\nApp storage free: " + fmt(free) + "\nGenerated: " + Date()
                            InfoCard("Report", report)
                            ActionButton("SHARE REPORT") { try { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report), "Share report")); log("SUCCESS", "Report", "Share sheet opened.") } catch (_: Exception) { log("FAILED", "Report", "Could not open share sheet.") } }
                        }
                        "Logs" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Optimization Logs", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            Text("SUCCESS means a check or app action completed. OPENED means Android settings was requested, not that a system setting changed.", color = Muted, fontSize = 12.sp)
                            if (logs.isEmpty()) InfoCard("No logs yet", "Run Smart Scan or One-Click Optimization to record activity.")
                            logs.forEach { LogLine(it) }
                            if (logs.isNotEmpty()) ActionButton("CLEAR LOGS") { logs.clear(); prefs.edit().remove("logs").apply() }
                        }
                        "Settings" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Settings", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            InfoCard("Version", "1.1 • C100 System Fixer 2026")
                            InfoCard("About Me", "Created to help Realme C100 users diagnose common performance issues through safe and supported tools.\nDeveloped by Jonell Candawan")
                            ActionButton("CONTACT ME ON FACEBOOK") { openUrl("https://www.facebook.com/share/18o1vnbzFd/?mibextid=wwXIfr") }
                            InfoCard("Disclaimer", "C100 System Fixer 2026 is an independent project developed by Jonell Candawan. It is not affiliated with realme. Use is voluntary and at your own discretion. Protected system changes remain under your control.")
                        }
                        else -> Column(Modifier.weight(1f).padding(16.dp)) { Text(page, color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold) }
                    }
                    NavigationBar(containerColor = Panel, modifier = Modifier.navigationBarsPadding()) {
                        listOf("Home", "Other Tools", "Logs").forEach { item ->
                            NavigationBarItem(selected = page == item, onClick = { page = item }, icon = { Text(when(item) { "Home" -> "⌂"; "Other Tools" -> "⚒"; else -> "≡" }) }, label = { Text(item, fontSize = 10.sp) })
                        }
                    }
                }
                }
            }
        }
    }

    private fun developerOptionsEnabled(): Boolean {
        return try {
            Settings.Global.getInt(contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        } catch (_: Exception) { false }
    }
    private fun storageUsed(): Long { val s = StatFs(filesDir.absolutePath); return (s.totalBytes - s.availableBytes).coerceAtLeast(0) }
    private fun storageFree(): Long = StatFs(filesDir.absolutePath).availableBytes
    private fun clearOwnCache(): Long { val before = cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }; cacheDir.listFiles()?.forEach { it.deleteRecursively() }; val after = cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }; return (before - after).coerceAtLeast(0) }
    private fun batteryPercent(): Int {
        val i = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return if (level >= 0 && scale > 0) level * 100 / scale else -1
    }
    private fun batteryTemperature(): Float? {
        val i = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val raw = i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
        return if (raw >= 0) raw / 10f else null
    }
    private fun networkStatus(): String {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val active = cm.activeNetwork ?: return "No active network"
        val caps = cm.getNetworkCapabilities(active) ?: return "Network unavailable"
        val kind = when { caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"; caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"; caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"; else -> "Other network" }
        return kind + if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) " • internet capability reported" else " • internet not confirmed"
    }
    private fun openSetting(action: String, data: String? = null) {
        try { val i = Intent(action); if (data != null) i.data = android.net.Uri.parse(data); startActivity(i) }
        catch (_: Exception) { try { startActivity(Intent(Settings.ACTION_SETTINGS)) } catch (_: Exception) {} }
    }
    private fun openUrl(url: String) { try { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) } catch (_: Exception) {} }
}


@Composable private fun DisclaimerIntro(onAgree: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Black).statusBarsPadding().navigationBarsPadding().padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier.size(104.dp).background(Yellow, androidx.compose.foundation.shape.RoundedCornerShape(26.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text("C100", color = Black, fontSize = 30.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
        }
        Spacer(Modifier.height(22.dp))
        Text("SYSTEM FIXER", color = Yellow, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
        Text("REALME C100 4G • 2026", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(28.dp))
        Card(
            colors = CardDefaults.cardColors(containerColor = Panel),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("IMPORTANT DISCLAIMER", color = Yellow, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "C100 System Fixer 2026 is an independent utility app developed by Jonell Candawan. It is not affiliated with, endorsed by, or an official app of realme.",
                    color = Color.White, fontSize = 13.sp, lineHeight = 19.sp
                )
                Text(
                    "Tools work only within Android's supported permissions. Some actions open system settings and must be completed manually. Results may vary by device and software version.",
                    color = Muted, fontSize = 12.sp, lineHeight = 18.sp
                )
                Text(
                    "Use this app at your own discretion. It does not guarantee performance improvements and is not a replacement for official device support.",
                    color = Muted, fontSize = 12.sp, lineHeight = 18.sp
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = onAgree,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = Black)
        ) {
            Text("I AGREE • CONTINUE", fontSize = 15.sp, fontWeight = FontWeight.Black, letterSpacing = 0.6.sp)
        }
        Spacer(Modifier.height(18.dp))
        Text("Developed by Jonell Candawan", color = Yellow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable private fun FeatureCard(title: String, detail: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.975f else 1f, label = "featureCardPress")
    Card(modifier = Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }.clickable(interactionSource = interaction, indication = null, onClick = onClick), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(16.dp)) { Text(title, color = Yellow, fontWeight = FontWeight.Bold); Spacer(Modifier.height(4.dp)); Text(detail, color = Muted, fontSize = 12.sp) }
    }
}
@Composable private fun ActionButton(label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, label = "actionButtonPress")
    OutlinedButton(onClick = onClick, interactionSource = interaction, modifier = Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }) { Text(label) }
}
@Composable private fun AnimatedActionButton(label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, label = "primaryButtonPress")
    Button(onClick = onClick, interactionSource = interaction, modifier = Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }, colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = Black)) { Text(label) }
}
@Composable private fun InfoCard(title: String, detail: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) { Text(title, color = Yellow, fontWeight = FontWeight.Bold); Spacer(Modifier.height(4.dp)); Text(detail, color = Color.White, fontSize = 13.sp) }
    }
}
private fun fmt(bytes: Long): String = String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))

@Composable private fun LogLine(entry: String) {
    val status = when {
        entry.contains("| SUCCESS |") -> "SUCCESS"
        entry.contains("| FAILED |") -> "FAILED"
        entry.contains("| RUNNING |") -> "RUNNING"
        else -> "INFO"
    }
    val tint = when (status) {
        "SUCCESS" -> Color(0xFF78D68B)
        "FAILED" -> Color(0xFFFF6B6B)
        "RUNNING" -> Yellow
        else -> Muted
    }
    Text(entry, color = tint, fontSize = 10.sp, lineHeight = 14.sp, fontWeight = if (status == "SUCCESS" || status == "FAILED" || status == "RUNNING") FontWeight.SemiBold else FontWeight.Normal)
}
