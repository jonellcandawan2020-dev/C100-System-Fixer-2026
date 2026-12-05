package com.jonellcandawan.c100systemfixer

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.StatFs
import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
                    if (shizukuAuthorized()) {
                        activityLabel = "CLOSING SELECTED BACKGROUND APPS"
                        val closed = withContext(Dispatchers.IO) { forceStopSelectedApps() }
                        if (closed.isNotEmpty()) closed.forEach { log("SUCCESS", "App Closed", it + " was sent a force-stop request through Shizuku.") }
                        else log("INFO", "App Closing", "No supported target apps were found or Android did not confirm a stop.")
                    } else {
                        log("INFO", "App Closing Skipped", "Shizuku is not connected and authorized. Safe cache cleanup still completed.")
                    }
                    activityLabel = "REFRESHING STATUS"
                    delay(350)
                    used = storageUsed(); free = storageFree(); battery = batteryPercent(); network = networkStatus()
                    log("SUCCESS", "Status Refresh", "Battery, network and app storage readings refreshed.")
                    result = if (shizukuAuthorized()) "Optimization completed. Selected supported apps were sent force-stop requests; check the log." else "Safe cleanup completed. Connect Shizuku to enable optional app closing."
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
                            FeatureCard("Developer Optimization", "Guided Android settings shortcuts.", Color(0xFF42A5F5)) { page = "Developer Optimization" }
                            FeatureCard("Gaming Guide", "Safe gaming and Mobile Legends tips.", Color(0xFF4CAF50)) { page = "Gaming Guide" }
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
                            InfoCard("Safe action", "This clears only C100 System Fixer's own temporary cache. Optional app closing requires Shizuku and its permission.")
                            InfoCard("Shizuku status", if (shizukuAuthorized()) "CONNECTED • permission granted" else "NOT READY • install/start Shizuku and grant C100 System Fixer permission")
                            ActionButton("SET UP / CONNECT SHIZUKU") {
                                try {
                                    if (!Shizuku.pingBinder()) openUrl("https://shizuku.rikka.app/download/")
                                    else if (Shizuku.isPreV11()) log("FAILED", "Shizuku", "This Shizuku server version is too old.")
                                    else if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) Shizuku.requestPermission(1001)
                                    else log("SUCCESS", "Shizuku", "Permission is already granted.")
                                } catch (_: Exception) { openUrl("https://shizuku.rikka.app/download/") }
                            }
                            InfoCard("Android limitation", "Ordinary apps cannot force-stop other apps, clear their private data, boost physical RAM or silently change protected system settings.")
                            AnimatedActionButton("START SAFE OPTIMIZATION", onClick = { runOptimization() })
                            InfoCard("Latest result", result)
                            ActionButton("VIEW OPTIMIZATION LOGS") { page = "Logs" }
                        }
                        "Developer Optimization" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Developer Optimization", color = Yellow, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 0.3.sp)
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
                                val animationDetail = dialogTitle.startsWith("Animation Scale|")
                                val processDetail = dialogTitle.startsWith("Background Process Limit|")
                                val chosenValue = dialogTitle.substringAfter("|", "")
                                AlertDialog(
                                    onDismissRequest = { devDialog = null },
                                    title = {
                                        Text(
                                            when {
                                                blocked -> "Enable Developer Options"
                                                animationDetail -> "Animation Scale • $chosenValue"
                                                processDetail -> "Background Limit • $chosenValue"
                                                else -> dialogTitle
                                            },
                                            color = Yellow, fontWeight = FontWeight.Black,
                                            fontSize = 20.sp, letterSpacing = 0.2.sp
                                        )
                                    },
                                    text = {
                                        Column(
                                            Modifier.fillMaxWidth().heightIn(max = 430.dp).verticalScroll(rememberScrollState()),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            if (blocked) {
                                                Text("Developer Options is currently OFF.", color = Color(0xFFFFB74D), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                                Text("1. Open About Phone.\n2. Find Build Number or Version.\n3. Tap it seven times.\n4. Enter your screen lock if asked.\n5. Return here and refresh the status.", color = Color.White, fontSize = 14.sp, lineHeight = 21.sp)
                                            } else when {
                                                dialogTitle == "Animation Scale" -> {
                                                    Text("Choose an animation speed. The green label marks the recommended everyday setting.", color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
                                                    listOf("Off (0x)", "0.5x", "1x (Default)", "1.5x", "2x", "5x", "10x").forEach { choice ->
                                                        val recommended = choice == "0.5x"
                                                        Card(
                                                            colors = CardDefaults.cardColors(containerColor = if (recommended) Color(0xFF183322) else Panel),
                                                            modifier = Modifier.fillMaxWidth().clickable { devDialog = "Animation Scale|$choice" }
                                                        ) {
                                                            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                                                Text(choice, color = if (recommended) Color(0xFF8BE6A0) else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                                                if (recommended) Text("RECOMMENDED", color = Color(0xFF8BE6A0), fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
                                                                else Text("VIEW GUIDE  ›", color = Yellow, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                            }
                                                        }
                                                    }
                                                    Text("The same recommendation applies to Window, Transition and Animator Duration scales.", color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                                                }
                                                animationDetail -> {
                                                    val recommended = chosenValue == "0.5x"
                                                    if (recommended) Text("RECOMMENDED • A quicker feel while keeping animations visible.", color = Color(0xFF8BE6A0), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                                                    else Text("This changes how quickly Android displays interface animations. It does not increase the phone's actual processing power.", color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
                                                    Text("HOW TO APPLY", color = Yellow, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                                                    Text("1. Tap OPEN SETTINGS below.\n2. Find Window animation scale.\n3. Choose $chosenValue.\n4. Repeat for Transition animation scale and Animator duration scale.", color = Color.White, fontSize = 14.sp, lineHeight = 21.sp)
                                                    Text("Tip: 0.5x is a good balance for everyday use. Off removes animations; higher values make them slower.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                                                }
                                                dialogTitle == "Background Process Limit" -> {
                                                    Text("This controls how many background processes Android keeps. Standard is best for most users.", color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
                                                    listOf("Standard limit", "At most 1 process", "At most 2 processes", "At most 3 processes", "At most 4 processes", "No background processes").forEach { choice ->
                                                        val recommended = choice == "Standard limit"
                                                        Card(
                                                            colors = CardDefaults.cardColors(containerColor = if (recommended) Color(0xFF183322) else Panel),
                                                            modifier = Modifier.fillMaxWidth().clickable { devDialog = "Background Process Limit|$choice" }
                                                        ) {
                                                            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                                                Text(choice, color = if (recommended) Color(0xFF8BE6A0) else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                                                if (recommended) Text("RECOMMENDED", color = Color(0xFF8BE6A0), fontSize = 9.sp, fontWeight = FontWeight.Black)
                                                                else Text("VIEW GUIDE  ›", color = Yellow, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                            }
                                                        }
                                                    }
                                                }
                                                processDetail -> {
                                                    val recommended = chosenValue == "Standard limit"
                                                    if (recommended) Text("RECOMMENDED • Keeps normal background behavior and helps notifications work as expected.", color = Color(0xFF8BE6A0), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                    else Text("WARNING • Limiting background processes can close apps more often, interrupt background tasks and delay notifications.", color = Color(0xFFFFB74D), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                    Text("HOW TO APPLY", color = Yellow, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                                                    Text("1. Tap OPEN SETTINGS below.\n2. Find Background process limit.\n3. Select $chosenValue.\n4. Return to normal use and check whether your apps and notifications behave as expected.", color = Color.White, fontSize = 14.sp, lineHeight = 21.sp)
                                                }
                                                dialogTitle == "USB Debugging" -> {
                                                    Text("USB debugging lets a connected computer communicate with your phone using Android developer tools. Keep it OFF unless you have a specific trusted task.", color = Color.White, fontSize = 14.sp, lineHeight = 21.sp)
                                                    Text("SECURITY TIP", color = Color(0xFFFFB74D), fontWeight = FontWeight.Black, fontSize = 12.sp)
                                                    Text("Only authorize computers you trust. Never approve an unknown computer's debugging request.", color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
                                                    Text("TUTORIAL: Open Developer Options → USB debugging. Turn it on only when needed, read the confirmation prompt, and turn it off again after use.", color = Color.White, fontSize = 13.sp, lineHeight = 20.sp)
                                                }
                                                else -> {
                                                    Text("Force GPU rendering asks Android to use the GPU for 2D drawing in apps that do not normally use it. It is not a guaranteed performance or gaming boost.", color = Color.White, fontSize = 14.sp, lineHeight = 21.sp)
                                                    Text("RECOMMENDATION", color = Color(0xFF8BE6A0), fontWeight = FontWeight.Black, fontSize = 12.sp)
                                                    Text("Leave this OFF / at its default unless you are testing a specific app. It may increase power use or cause visual issues in some apps, and the option may be missing on newer Android versions.", color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
                                                    Text("TUTORIAL: Open Developer Options → find Force GPU rendering (if available) → review the default state before changing anything.", color = Color.White, fontSize = 13.sp, lineHeight = 20.sp)
                                                }
                                            }
                                        }
                                    },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            if (blocked) {
                                                devDialog = null
                                                openSetting(Settings.ACTION_DEVICE_INFO_SETTINGS)
                                                log("OPENED", "About Phone", "Developer Options was disabled; opened About Phone for setup.")
                                            } else {
                                                val action = when {
                                                    animationDetail -> "Animation Scale • $chosenValue"
                                                    processDetail -> "Background Process Limit • $chosenValue"
                                                    else -> dialogTitle
                                                }
                                                devDialog = null
                                                openSetting(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                                                log("OPENED", action, "Opened Android Developer Options. Follow the in-app tutorial and apply the setting manually.")
                                            }
                                        }) { Text(if (blocked) "OPEN ABOUT PHONE" else "OPEN SETTINGS", color = Yellow, fontWeight = FontWeight.Black) }
                                    },
                                    dismissButton = { TextButton(onClick = { devDialog = null }) { Text("CLOSE", color = Muted) } },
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
                            FeatureCard("App Diagnostics", "Android app and battery management settings.") { page = "App Diagnostics" }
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

    private fun shizukuAuthorized(): Boolean {
        return try {
            Shizuku.pingBinder() && !Shizuku.isPreV11() &&
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) { false }
    }

    @Suppress("DEPRECATION")
    private fun forceStopSelectedApps(): List<String> {
        val targets = listOf(
            "com.facebook.katana" to "Facebook",
            "com.google.android.youtube" to "YouTube",
            "com.android.chrome" to "Chrome",
            "com.facebook.orca" to "Messenger",
            "com.instagram.android" to "Instagram",
            "com.zhiliaoapp.musically" to "TikTok"
        )
        val stopped = mutableListOf<String>()
        for ((pkg, label) in targets) {
            try {
                packageManager.getPackageInfo(pkg, 0)
                val process = Shizuku.newProcess(arrayOf("sh", "-c", "am force-stop $pkg"), null, null)
                val exitCode = process.waitFor()
                if (exitCode == 0) stopped.add(label)
            } catch (_: Exception) { }
        }
        return stopped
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

@Composable private fun FeatureCard(title: String, detail: String, accent: Color = Yellow, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.975f else 1f, label = "featureCardPress")
    Card(modifier = Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }.clickable(interactionSource = interaction, indication = null, onClick = onClick), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(16.dp)) { Text(title, color = accent, fontWeight = FontWeight.Bold); Spacer(Modifier.height(4.dp)); Text(detail, color = Muted, fontSize = 12.sp) }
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
