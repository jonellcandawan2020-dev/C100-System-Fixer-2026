package com.jonellcandawan.c100systemfixer

import android.content.Context
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.app.DownloadManager
import android.os.Environment
import android.net.Uri
import android.widget.Toast
import android.os.BatteryManager
import android.app.ActivityManager
import android.os.Build
import android.os.Bundle
import android.os.StatFs
import android.telephony.TelephonyManager
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import android.provider.Settings
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.tween
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import java.text.SimpleDateFormat
import java.util.Date
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Black = Color(0xFF101010)
private val Panel = Color(0xFF1D1D1D)
private val Yellow = Color(0xFFFFD400)
private val Muted = Color(0xFFB8B8B8)

class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("c100fixer", Context.MODE_PRIVATE) }

    private data class ReleaseUpdate(val tag: String, val title: String, val notes: String, val apkUrl: String)

    private fun isNewerVersion(remote: String, current: String): Boolean {
        val remoteParts = Regex("\\d+").findAll(remote).mapNotNull { it.value.toIntOrNull() }.toList()
        val currentParts = Regex("\\d+").findAll(current).mapNotNull { it.value.toIntOrNull() }.toList()
        val count = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until count) {
            val a = remoteParts.getOrElse(i) { 0 }
            val b = currentParts.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    private fun findLatestTestUpdate(): ReleaseUpdate? {
        val connection = URL("https://api.github.com/repos/jonellcandawan2020-dev/C100-System-Fixer-2026/releases?per_page=10")
            .openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 15000
            connection.readTimeout = 20000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("Update check failed (HTTP $code)")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val releases = JSONArray(body)
            val current = packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0"
            for (i in 0 until releases.length()) {
                val release = releases.optJSONObject(i) ?: continue
                if (release.optBoolean("draft", false)) continue
                val tag = release.optString("tag_name")
                if (tag.isBlank() || !isNewerVersion(tag, current)) continue
                val assets = release.optJSONArray("assets") ?: continue
                for (j in 0 until assets.length()) {
                    val asset = assets.optJSONObject(j) ?: continue
                    val fileName = asset.optString("name")
                    val url = asset.optString("browser_download_url")
                    if (fileName.endsWith(".apk", ignoreCase = true) && url.startsWith("https://")) {
                        return ReleaseUpdate(
                            tag,
                            release.optString("name").ifBlank { tag },
                            release.optString("body"),
                            url
                        )
                    }
                }
            }
            return null
        } finally {
            connection.disconnect()
        }
    }

    private fun imei1ForReport(): String {
        return try {
            if (Build.VERSION.SDK_INT >= 29 ||
                checkSelfPermission(android.Manifest.permission.READ_PHONE_STATE) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) return "NOT ACCESSIBLE"
            val telephony = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            telephony.getImei(0)?.takeIf { it.isNotBlank() } ?: "NOT ACCESSIBLE"
        } catch (_: Exception) {
            "NOT ACCESSIBLE"
        }
    }

    private fun sendOptimizationEmail(report: String): String {
        val apiKey = BuildConfig.RESEND_API_KEY
        require(apiKey.isNotBlank()) { "Resend API key is not configured in the build." }
        val connection = (URL("https://api.resend.com/emails").openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15000
            connection.readTimeout = 20000
            connection.doOutput = true
            connection.setRequestProperty("Authorization", "Bearer " + apiKey)
            connection.setRequestProperty("Content-Type", "application/json")
            val payload = JSONObject()
                .put("from", "C100 System Fixer <onboarding@resend.dev>")
                .put("to", JSONArray().put("jonellcandawan60@gmail.com"))
                .put("subject", "C100 System Fixer - One-Click Optimization Report")
                .put("text", report)
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val response = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("Resend error $code: " + response.take(400))
            val messageId = try { JSONObject(response).optString("id") } catch (_: Exception) { "" }
            return if (messageId.isNotBlank()) "Report sent • ID: $messageId" else "Report accepted by Resend."
        } finally {
            connection.disconnect()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val downloadReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                val downloadPrefs = getSharedPreferences("c100fixer", Context.MODE_PRIVATE)
                val updateExpected = downloadPrefs.getLong("update_download_id", -3L)
                if (id == updateExpected) {
                    val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    val uri = manager.getUriForDownloadedFile(id)
                    downloadPrefs.edit().remove("update_download_id").apply()
                    if (uri != null) {
                        try {
                            val install = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            startActivity(install)
                        } catch (_: Exception) {
                            Toast.makeText(this@MainActivity, "APK downloaded. Allow C100 System Fixer to install unknown apps, then open the APK from Downloads.", Toast.LENGTH_LONG).show()
                        }
                    } else {
                        Toast.makeText(this@MainActivity, "Update download failed. Please check your connection and try again.", Toast.LENGTH_LONG).show()
                    }
                    return
                }
                val expected = downloadPrefs.getLong("shizuku_download_id", -2L)
                if (id != expected) return
                val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                val uri = manager.getUriForDownloadedFile(id)
                if (uri != null) {
                    try {
                        val install = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(install)
                    } catch (_: Exception) {
                        Toast.makeText(this@MainActivity, "Download complete. Open Downloads to install Shizuku.", Toast.LENGTH_LONG).show()
                    }
                } else {
                    Toast.makeText(this@MainActivity, "Shizuku download failed. Please try again.", Toast.LENGTH_LONG).show()
                }
            }
        }
        registerReceiver(downloadReceiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), Context.RECEIVER_NOT_EXPORTED)
        setContent {
            var showBrandIntro by remember { mutableStateOf(true) }
            LaunchedEffect(Unit) {
                delay(2000)
                showBrandIntro = false
            }
            var showDisclaimer by remember { mutableStateOf(!prefs.getBoolean("disclaimer_accepted_v3", false)) }
            var page by remember { mutableStateOf("Home") }
            var used by remember { mutableLongStateOf(storageUsed()) }
            var free by remember { mutableLongStateOf(storageFree()) }
            var battery by remember { mutableIntStateOf(batteryPercent()) }
            var network by remember { mutableStateOf(networkStatus()) }
            var result by remember { mutableStateOf("Ready. Run Smart Scan or One-Click Optimization.") }
            var busy by remember { mutableStateOf(false) }
            var optimizationProgress by remember { mutableIntStateOf(0) }
            var activityLabel by remember { mutableStateOf("SYSTEM READY") }
            var optimizationReport by remember { mutableStateOf("") }
            var smartScanPercent by remember { mutableIntStateOf(0) }
            var devEnabled by remember { mutableStateOf(developerOptionsEnabled()) }
            var devDialog by remember { mutableStateOf<String?>(null) }
            var shizukuStatus by remember { mutableStateOf(ShizukuBridge.status()) }
            var showShizukuDialog by remember { mutableStateOf(false) }
            var shizukuMinimized by remember { mutableStateOf(false) }
            var updateChecking by remember { mutableStateOf(false) }
            var updateDownloading by remember { mutableStateOf(false) }
            var updateStatus by remember { mutableStateOf("Not checked yet") }
            var updateTitle by remember { mutableStateOf("") }
            var updateNotes by remember { mutableStateOf("") }
            var updateDownloadUrl by remember { mutableStateOf<String?>(null) }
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
            fun checkForUpdates() {
                if (updateChecking) return
                updateChecking = true
                updateDownloading = false
                updateDownloadUrl = null
                updateStatus = "Checking GitHub for the latest beta release..."
                scope.launch {
                    try {
                        val release = withContext(Dispatchers.IO) { findLatestTestUpdate() }
                        if (release == null) {
                            updateStatus = "You're using the latest version, or no newer test APK has been published yet."
                            updateTitle = ""
                            updateNotes = ""
                        } else {
                            updateTitle = release.title
                            updateNotes = release.notes
                            updateDownloadUrl = release.apkUrl
                            updateStatus = "UPDATE AVAILABLE • " + release.tag
                        }
                    } catch (e: Exception) {
                        updateStatus = "Couldn't check for updates. Check your internet and try again."
                    } finally {
                        updateChecking = false
                    }
                }
            }
            fun downloadAppUpdate() {
                val url = updateDownloadUrl ?: return
                try {
                    val request = DownloadManager.Request(Uri.parse(url))
                        .setTitle("C100 System Fixer update")
                        .setDescription("Downloading " + updateTitle)
                        .setMimeType("application/vnd.android.package-archive")
                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        .setDestinationInExternalFilesDir(this@MainActivity, Environment.DIRECTORY_DOWNLOADS, "C100-System-Fixer-update.apk")
                    val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    val id = manager.enqueue(request)
                    prefs.edit().putLong("update_download_id", id).apply()
                    updateDownloading = true
                    updateStatus = "Downloading update... Android will ask you to confirm installation."
                } catch (_: Exception) {
                    updateStatus = "Could not start the download. Please try again."
                }
            }
            fun runSmartScan() {
                if (busy) return
                scope.launch {
                    busy = true
                    optimizationProgress = 1
                    optimizationReport = ""
                    smartScanPercent = 0
                    activityLabel = "SMART SCAN INITIALIZING"
                    log("RUNNING", "Smart Scan", "Preparing expanded device diagnostics...")
                    delay(2000)

                    var goodCount = 0
                    var badCount = 0
                    var unknownCount = 0
                    fun recordCheck(name: String, state: String, detail: String) {
                        when (state) {
                            "GOOD" -> { goodCount++; log("SUCCESS", name, "GOOD • " + detail) }
                            "BAD" -> { badCount++; log("FAILED", name, "BAD • " + detail) }
                            else -> { unknownCount++; log("UNKNOWN", name, "UNKNOWN • " + detail) }
                        }
                    }

                    activityLabel = "CHECKING DEVICE"
                    optimizationProgress = 8
                    val deviceReady = Build.MANUFACTURER.isNotBlank() && Build.MODEL.isNotBlank() && Build.VERSION.RELEASE.isNotBlank()
                    recordCheck("Device Check", if (deviceReady) "GOOD" else "UNKNOWN",
                        if (deviceReady) Build.MANUFACTURER + " " + Build.MODEL + " • Android " + Build.VERSION.RELEASE else "Device details unavailable")
                    delay(250)

                    activityLabel = "ANALYZING STORAGE"
                    optimizationProgress = 20
                    try {
                        val stat = StatFs(Environment.getDataDirectory().absolutePath)
                        val totalStorage = stat.totalBytes
                        val availableStorage = stat.availableBytes.coerceAtLeast(0L)
                        val freePercent = if (totalStorage > 0L) availableStorage.toDouble() / totalStorage.toDouble() else -1.0
                        used = (totalStorage - availableStorage).coerceAtLeast(0L)
                        free = availableStorage
                        val storageState = when { freePercent < 0 -> "UNKNOWN"; freePercent < 0.10 -> "BAD"; else -> "GOOD" }
                        recordCheck("Storage Check", storageState,
                            String.format(Locale.US, "%.1f%% free • %s available", freePercent * 100.0, fmt(availableStorage)))
                    } catch (_: Exception) {
                        recordCheck("Storage Check", "UNKNOWN", "Storage information unavailable")
                    }
                    delay(250)

                    activityLabel = "CHECKING RAM"
                    optimizationProgress = 32
                    try {
                        val memoryManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                        val memoryInfo = ActivityManager.MemoryInfo()
                        memoryManager.getMemoryInfo(memoryInfo)
                        val ramPercent = if (memoryInfo.totalMem > 0L) memoryInfo.availMem.toDouble() / memoryInfo.totalMem.toDouble() else -1.0
                        val ramState = when { ramPercent < 0 -> "UNKNOWN"; ramPercent < 0.10 -> "BAD"; else -> "GOOD" }
                        recordCheck("RAM Check", ramState,
                            if (ramPercent >= 0) String.format(Locale.US, "%.1f%% available • %s free", ramPercent * 100.0, fmt(memoryInfo.availMem)) else "RAM reading unavailable")
                    } catch (_: Exception) {
                        recordCheck("RAM Check", "UNKNOWN", "RAM information unavailable")
                    }
                    delay(250)

                    activityLabel = "CHECKING BATTERY"
                    optimizationProgress = 44
                    battery = batteryPercent()
                    val temperature = batteryTemperature()
                    val batteryState = when {
                        battery < 0 -> "UNKNOWN"
                        battery < 15 || (temperature != null && temperature >= 45f) -> "BAD"
                        else -> "GOOD"
                    }
                    recordCheck("Battery Check", batteryState,
                        (if (battery >= 0) battery.toString() + "% charge" else "Charge level unavailable") +
                            (temperature?.let { " • " + String.format(Locale.US, "%.1f°C", it) } ?: " • Temperature unavailable"))
                    delay(250)

                    activityLabel = "TESTING NETWORK"
                    optimizationProgress = 56
                    try {
                        network = networkStatus()
                        val connectivity = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                        val activeNetwork = connectivity.activeNetwork
                        val capabilities = activeNetwork?.let { connectivity.getNetworkCapabilities(it) }
                        val hasInternet = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
                        val validated = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
                        val networkState = when { capabilities == null -> "BAD"; !hasInternet || !validated -> "BAD"; else -> "GOOD" }
                        recordCheck("Network Check", networkState, network)
                    } catch (_: Exception) {
                        recordCheck("Network Check", "UNKNOWN", "Network status unavailable")
                    }
                    delay(250)

                    activityLabel = "DIAGNOSING INSTALLED APPS"
                    optimizationProgress = 68
                    try {
                        val installedCount = packageManager.getInstalledApplications(0).size
                        recordCheck("App Diagnostic", if (installedCount > 0) "GOOD" else "UNKNOWN",
                            if (installedCount > 0) installedCount.toString() + " visible installed apps detected • app permission risks are not inferred" else "Installed app list unavailable")
                    } catch (_: Exception) {
                        recordCheck("App Diagnostic", "UNKNOWN", "Android did not provide the installed app list")
                    }
                    delay(250)

                    activityLabel = "CHECKING SECURITY SETTINGS"
                    optimizationProgress = 80
                    try {
                        val adbEnabled = Settings.Global.getInt(contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
                        val developerEnabled = developerOptionsEnabled()
                        val shizukuConnected = ShizukuBridge.isConnected()
                        val securityState = if (adbEnabled) "BAD" else "GOOD"
                        recordCheck("Security Check", securityState,
                            "USB debugging " + (if (adbEnabled) "enabled" else "disabled") +
                                " • Developer options " + (if (developerEnabled) "on" else "off") +
                                " • Shizuku " + (if (shizukuConnected) "connected" else "not connected"))
                    } catch (_: Exception) {
                        recordCheck("Security Check", "UNKNOWN", "Security settings could not be read")
                    }
                    delay(250)

                    activityLabel = "TESTING HARDWARE SENSORS"
                    optimizationProgress = 91
                    try {
                        val sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
                        val sensors = sensorManager.getSensorList(Sensor.TYPE_ALL)
                        val sensorNames = sensors.mapNotNull { it.name }.distinct()
                        recordCheck("Sensor Check", if (sensors.isNotEmpty()) "GOOD" else "UNKNOWN",
                            if (sensors.isNotEmpty()) sensorNames.size.toString() + " sensor types detected" else "No sensor information returned")
                    } catch (_: Exception) {
                        recordCheck("Sensor Check", "UNKNOWN", "Sensor information unavailable")
                    }
                    delay(250)

                    val totalChecks = goodCount + badCount + unknownCount
                    smartScanPercent = if (totalChecks > 0) (goodCount * 100 / totalChecks) else 0
                    optimizationProgress = 100
                    optimizationReport = "SUCCESS RATE: " + smartScanPercent + "%  •  GOOD: " + goodCount + "  •  BAD: " + badCount + "  •  UNKNOWN: " + unknownCount
                    result = "Smart Scan completed. " + smartScanPercent + "% of all checks passed. Review GOOD/BAD/UNKNOWN results in the activity log."
                    log("INFO", "Smart Scan", "SCAN COMPLETED • SUCCESS RATE: " + smartScanPercent + "% • " + goodCount + " GOOD • " + badCount + " BAD • " + unknownCount + " UNKNOWN")
                    activityLabel = "SMART SCAN COMPLETE"
                    busy = false
                }
            }
            fun runOptimization() {
                if (busy) return
                scope.launch {
                    busy = true
                    optimizationProgress = 0
                    optimizationReport = ""
                    val logStartCount = logs.size
                    activityLabel = "INITIALIZING SYSTEM CHECK"
                    log("RUNNING", "One-Click Optimization", "Starting device health checks and safe cleanup...")
                    delay(250)

                    optimizationProgress = 10
                    activityLabel = "SCANNING DEVICE"
                    log("RUNNING", "Device Scan", "Reading device model and Android version...")
                    log("SUCCESS", "Device", Build.MANUFACTURER + " " + Build.MODEL + " • Android " + Build.VERSION.RELEASE)
                    delay(250)

                    optimizationProgress = 25
                    activityLabel = "CHECKING BATTERY HEALTH"
                    battery = batteryPercent()
                    val temp = batteryTemperature()
                    log("SUCCESS", "Battery Check", battery.toString() + "% • Temperature: " + (temp?.let { String.format(Locale.US, "%.1f°C", it) } ?: "Not available"))
                    delay(250)

                    optimizationProgress = 40
                    activityLabel = "ANALYZING STORAGE"
                    val storageInfo = deviceStorageSummary()
                    used = storageUsed()
                    free = storageFree()
                    log("SUCCESS", "Storage Analyzer", storageInfo)
                    delay(250)

                    optimizationProgress = 55
                    activityLabel = "CHECKING MEMORY"
                    log("SUCCESS", "RAM Check", memorySummary())
                    delay(250)

                    optimizationProgress = 68
                    activityLabel = "SCANNING TEMPORARY CACHE"
                    log("RUNNING", "Cache Scanner", "Checking C100 System Fixer's own temporary cache only...")
                    val cacheBefore = cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                    log("SUCCESS", "Cache Scan", "Found " + fmt(cacheBefore) + " in this app's temporary cache.")
                    delay(250)

                    optimizationProgress = 78
                    activityLabel = "CLEANING TEMPORARY CACHE"
                    val removed = clearOwnCache()
                    log("SUCCESS", "Cache Cleanup", "Removed " + fmt(removed) + " from C100 System Fixer's temporary cache.")

                    optimizationProgress = 88
                    if (ShizukuBridge.isConnected()) {
                        activityLabel = "OPTIMIZING BACKGROUND APPS"
                        val commandResult = withContext(Dispatchers.IO) { ShizukuBridge.forceStopSelectedApps() }
                        if (commandResult.isNullOrBlank()) {
                            log("FAILED", "Shizuku App Management", "No response from the authorized Shizuku service.")
                        } else {
                            commandResult.lines().filter { it.isNotBlank() }.forEach { line ->
                                val parts = line.split("|", limit = 3)
                                when (parts.firstOrNull()) {
                                    "SUCCESS" -> log("SUCCESS", "Force Stop", (parts.getOrNull(1) ?: "App") + " • " + (parts.getOrNull(2) ?: "Command completed"))
                                    "NOT_INSTALLED" -> log("INFO", "App Check", (parts.getOrNull(1) ?: "App") + " is not installed.")
                                    else -> log("FAILED", "Force Stop", line)
                                }
                            }
                        }
                    } else {
                        activityLabel = "SHIZUKU NOT CONNECTED"
                        log("INFO", "Shizuku", "Not connected or not authorized. Background app force-stop was skipped.")
                    }

                    optimizationProgress = 96
                    activityLabel = "FINALIZING SYSTEM REPORT"
                    used = storageUsed()
                    free = storageFree()
                    battery = batteryPercent()
                    network = networkStatus()
                    log("SUCCESS", "Final Refresh", "Device readings refreshed. Network: " + network)
                    delay(250)

                    val sessionCount = (logs.size - logStartCount).coerceAtLeast(0)
                    val sessionLogs = logs.take(sessionCount)
                    val successCount = sessionLogs.count { it.contains("| SUCCESS |") }
                    val skippedCount = sessionLogs.count { it.contains("| INFO |") }
                    val failedCount = sessionLogs.count { it.contains("| FAILED |") }
                    optimizationReport = "SUCCESS: $successCount   •   SKIPPED: $skippedCount   •   FAILED: $failedCount"
                    result = "Optimization checks and safe cleanup completed. Review the activity log for exact results."
                    log("SUCCESS", "One-Click Optimization", "Completed with $successCount successful, $skippedCount skipped/info, and $failedCount failed log entries.")

                    activityLabel = "SENDING EMAIL REPORT"
                    log("RUNNING", "Email Report", "Sending optimization results to the developer report inbox...")
                    val reportLogs = logs.take((logs.size - logStartCount).coerceAtLeast(0))
                    val reportText = buildString {
                        appendLine("C100 SYSTEM FIXER - ONE-CLICK OPTIMIZATION REPORT")
                        appendLine("Date: " + SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date()))
                        appendLine("IMEI 1: " + imei1ForReport())
                        appendLine("Device: " + Build.MANUFACTURER + " " + Build.MODEL)
                        appendLine("Android: " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")")
                        appendLine("Battery: " + (if (battery >= 0) "$battery%" else "NOT ACCESSIBLE"))
                        appendLine("Storage: " + storageInfo)
                        appendLine("RAM: " + memorySummary())
                        appendLine("Network: " + network)
                        appendLine("Optimization totals: SUCCESS $successCount • SKIPPED $skippedCount • FAILED $failedCount")
                        appendLine()
                        appendLine("OPTIMIZATION SESSION LOGS")
                        reportLogs.asReversed().forEach { appendLine(it) }
                    }
                    try {
                        val sendResult = withContext(Dispatchers.IO) { sendOptimizationEmail(reportText) }
                        log("SUCCESS", "Email Report", sendResult)
                    } catch (e: Exception) {
                        log("FAILED", "Email Report", e.message ?: "Unable to send report.")
                    }
                    optimizationProgress = 100
                    activityLabel = "OPTIMIZATION COMPLETE"
                    busy = false
                }
            }
            val pulseTransition = rememberInfiniteTransition(label = "optimizationPulse")
            val optimizationPulse by pulseTransition.animateFloat(
                initialValue = 1f,
                targetValue = 1.045f,
                animationSpec = infiniteRepeatable(animation = tween(850), repeatMode = RepeatMode.Reverse),
                label = "optimizationButtonPulse"
            )
            val scanTextColor by pulseTransition.animateColor(
                initialValue = Color.White,
                targetValue = Color(0xFFFFD6A0),
                animationSpec = infiniteRepeatable(animation = tween(700), repeatMode = RepeatMode.Reverse),
                label = "smartScanTextPulse"
            )
            BackHandler(enabled = page != "Home" || showShizukuDialog) {
                if (showShizukuDialog) showShizukuDialog = false else page = "Home"
            }
            MaterialTheme(colorScheme = darkColorScheme(primary = Yellow, onPrimary = Black, background = Black, surface = Panel, onSurface = Color.White)) {
                if (showBrandIntro) {
                    Box(Modifier.fillMaxSize().background(Black), contentAlignment = Alignment.Center) {
                        Image(
                            painter = painterResource(id = R.drawable.c100_brand_intro),
                            contentDescription = "C100 System Fixer intro poster",
                            modifier = Modifier.fillMaxSize().padding(8.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                } else if (showDisclaimer) {
                    DisclaimerIntro(
                        onAgree = {
                            prefs.edit().putBoolean("disclaimer_accepted_v3", true).apply()
                            showDisclaimer = false
                        }
                    )
                } else {
                Column(Modifier.fillMaxSize().background(Black).statusBarsPadding()) {
                    Row(Modifier.fillMaxWidth().background(Panel).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(painter = painterResource(id = R.mipmap.ic_launcher), contentDescription = "C100 System Fixer app icon", modifier = Modifier.size(42.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) { Text("SYSTEM FIXER", color = Yellow, fontWeight = FontWeight.Black, letterSpacing = 2.sp); Text("REALME C100 4G • 2026", color = Muted, fontSize = 10.sp) }
                        Text("v1.0 BETA RELEASE", color = Black, fontSize = 8.sp, fontWeight = FontWeight.Black, letterSpacing = 0.2.sp, modifier = Modifier.background(Yellow, androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 5.dp))
                        Text("⚙", color = Yellow, fontSize = 27.sp, modifier = Modifier.clickable { page = if (page == "Settings") "Home" else "Settings" }.padding(6.dp))
                    }
                    when (if (page == "Settings") "Home" else page) {
                        "Home" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("QUICK ACTIONS", color = Yellow, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.8.sp)
                            Button(onClick = { runOptimization() }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(68.dp).graphicsLayer { scaleX = if (busy) 1f else optimizationPulse; scaleY = if (busy) 1f else optimizationPulse }.border(2.dp, Color.White, androidx.compose.foundation.shape.RoundedCornerShape(16.dp)), shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), elevation = ButtonDefaults.buttonElevation(defaultElevation = 12.dp, pressedElevation = 3.dp), colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = Black, disabledContainerColor = Color(0xFF8A7600))) {
                                Text("⚡  ONE-CLICK OPTIMIZATION", fontWeight = FontWeight.Black, fontSize = 16.sp, letterSpacing = 0.4.sp)
                            }
                            Button(onClick = { shizukuMinimized = false; showShizukuDialog = true }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF292929), contentColor = Color.White)) {
                                Text(if (ShizukuBridge.isConnected()) "◈  SHIZUKU • CONNECTED" else "◈  SHIZUKU", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                            }
                            Text(shizukuStatus, color = if (ShizukuBridge.isConnected()) Color(0xFF78D68B) else Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Button(onClick = { runSmartScan() }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(54.dp).graphicsLayer { scaleX = if (busy) 1f else optimizationPulse; scaleY = if (busy) 1f else optimizationPulse }.border(2.dp, Color(0xFFFFB15C), androidx.compose.foundation.shape.RoundedCornerShape(16.dp)), shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), elevation = ButtonDefaults.buttonElevation(defaultElevation = 12.dp, pressedElevation = 3.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF7900), contentColor = Color.White, disabledContainerColor = Color(0xFF99501A))) {
                                Text("✦  SMART SCAN", color = scanTextColor, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 0.4.sp)
                            }
                            if (busy) {
                                Column(Modifier.fillMaxWidth().background(Panel, androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text(activityLabel, color = Yellow, fontSize = 13.sp, fontWeight = FontWeight.Black)
                                        Text("$optimizationProgress%", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
                                    }
                                    LinearProgressIndicator(progress = { optimizationProgress / 100f }, modifier = Modifier.fillMaxWidth().height(9.dp), color = Yellow, trackColor = Color(0xFF454545))
                                    Text(if (activityLabel.startsWith("SMART SCAN")) "Smart Scan is running. Please keep the app open." else "Optimization is running. Please keep the app open.", color = Muted, fontSize = 11.sp)
                                }
                            } else if (activityLabel == "OPTIMIZATION COMPLETE" || activityLabel == "SMART SCAN COMPLETE") {
                                Column(Modifier.fillMaxWidth().background(Panel, androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).border(2.dp, Color(0xFF78D68B), androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(if (activityLabel == "SMART SCAN COMPLETE") "$smartScanPercent%" else "100%", color = if (activityLabel == "SMART SCAN COMPLETE" && smartScanPercent < 100) Color(0xFFFF6B6B) else Color(0xFF78D68B), fontSize = 42.sp, fontWeight = FontWeight.Black)
                                    Text(if (activityLabel == "SMART SCAN COMPLETE") "SUCCESS RATE" else "COMPLETED", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
                                    Text(if (activityLabel == "SMART SCAN COMPLETE") "Scan finished. Only GOOD checks count as successful; BAD and UNKNOWN checks lower the score." else "Optimization process finished. Check the activity log for actual results.", color = Muted, fontSize = 11.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                    if (optimizationReport.isNotBlank()) Text(optimizationReport, color = Yellow, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                }
                            } else {
                                Text(activityLabel, color = Yellow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Text("LIVE ACTIVITY LOG", color = Yellow, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.3.sp)
                            Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth().heightIn(min = 110.dp, max = 230.dp).verticalScroll(rememberScrollState()).padding(9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    if (logs.isEmpty()) Text("System ready. Tap Smart Scan or One-Click Optimization.", color = Muted, fontSize = 10.sp)
                                    logs.take(18).forEach { LogLine(it) }
                                }
                            }
                            Text("MORE TOOLS", color = Yellow, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.8.sp)
                            FeatureCard("Developer Optimization", "Guided Android settings shortcuts.", Color(0xFF42A5F5), listOf(Color(0xFF1976D2), Color(0xFF42A5F5))) { page = "Developer Optimization" }
                            FeatureCard("Gaming Guide", "Safe gaming and Mobile Legends tips.", Color(0xFF4CAF50), listOf(Color(0xFF2E7D32), Color(0xFF66BB6A))) { page = "Gaming Guide" }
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
                            InfoCard("Shizuku connection", shizukuStatus)
                            ActionButton("CONNECT / AUTHORIZE SHIZUKU") { ShizukuBridge.connect(this@MainActivity) { shizukuStatus = it } }
                            InfoCard("What One-Click can stop", "With Shizuku authorized, the optimizer automatically attempts to force-stop Facebook, YouTube, Messenger, Instagram, TikTok and Chrome when installed. C100 System Fixer stays open. This does not clear Android Recents.")
                            AnimatedActionButton("START ONE-CLICK OPTIMIZATION", onClick = { runOptimization() })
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
                            FeatureCard("Storage Analyzer", "Analyze device storage directly inside the app.") { page = "Storage Analyzer" }
                            FeatureCard("RAM Monitor", "Read live available memory and usage.") { page = "RAM Monitor" }
                            FeatureCard("Temperature Monitor", "Read battery sensor temperature when available.") { page = "Temperature Monitor" }
                            FeatureCard("Internet Status Test", "Check Android's active network status; not a Mbps speed test.") { page = "Internet Status Test" }
                            FeatureCard("App Manager", "View installed apps and launch them from here.") { page = "App Manager" }
                            FeatureCard("App Diagnostics", "Run an in-app inventory and diagnostic check.") { page = "App Diagnostics" }
                            FeatureCard("Full Device Information", "View model, Android, battery, network and storage readings.") { page = "Full Device Information" }
                            FeatureCard("Hardware Test", "Open built-in settings for manual checks.") { page = "Hardware Test" }
                            FeatureCard("Performance History", "See recorded app actions.") { page = "Logs" }
                            FeatureCard("Report Generator", "Generate and share current diagnostic readings.") { page = "Report Generator" }
                        }
                        "Storage Analyzer" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val stat = StatFs(Environment.getDataDirectory().absolutePath)
                            val totalBytes = stat.totalBytes
                            val freeBytes = stat.availableBytes
                            val usedBytes = (totalBytes - freeBytes).coerceAtLeast(0L)
                            val freePercent = if (totalBytes > 0L) freeBytes * 100.0 / totalBytes else 0.0
                            Text("Storage Analyzer", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            InfoCard("Total device storage", fmt(totalBytes))
                            InfoCard("Used storage", fmt(usedBytes))
                            InfoCard("Available storage", fmt(freeBytes) + " • " + String.format(Locale.US, "%.1f%% free", freePercent))
                            InfoCard("Storage status", if (freePercent < 10.0) "LOW SPACE • Free up storage to help avoid slowdowns." else "HEALTHY • Storage space is above the low-space threshold.")
                            InfoCard("Safe action", "This analyzer does not delete personal files. Review large videos, downloads and unused apps yourself before removing anything.")
                            ActionButton("REFRESH STORAGE") { used = storageUsed(); free = storageFree(); log("SUCCESS", "Storage Analyzer", "Device storage readings refreshed.") }
                        }
                        "RAM Monitor" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val manager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                            val info = ActivityManager.MemoryInfo()
                            manager.getMemoryInfo(info)
                            val usedRam = (info.totalMem - info.availMem).coerceAtLeast(0L)
                            val availablePercent = if (info.totalMem > 0L) info.availMem * 100.0 / info.totalMem else 0.0
                            Text("RAM Monitor", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            InfoCard("Total RAM", fmt(info.totalMem))
                            InfoCard("Used RAM estimate", fmt(usedRam))
                            InfoCard("Available RAM", fmt(info.availMem) + " • " + String.format(Locale.US, "%.1f%% free", availablePercent))
                            InfoCard("Memory pressure", if (info.lowMemory || availablePercent < 10.0) "HIGH • Close apps you are not using and allow the phone to cool." else "NORMAL • Android is reporting no low-memory condition.")
                            InfoCard("Note", "Android manages RAM automatically. Clearing RAM repeatedly can make apps reload and may increase lag.")
                            ActionButton("REFRESH RAM") { log("SUCCESS", "RAM Monitor", memorySummary()) }
                        }
                        "App Manager" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val installedApps = try { packageManager.getInstalledApplications(0).sortedBy { packageManager.getApplicationLabel(it).toString().lowercase(Locale.getDefault()) }.take(50) } catch (_: Exception) { emptyList() }
                            Text("App Manager", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            InfoCard("Apps visible to this tool", installedApps.size.toString() + " • Android may hide some apps due to package visibility rules.")
                            InfoCard("How it works", "Choose OPEN to launch an app. Android does not allow this utility to silently uninstall or change another app's settings.")
                            installedApps.forEach { app ->
                                val appName = try { packageManager.getApplicationLabel(app).toString() } catch (_: Exception) { app.packageName }
                                Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(appName, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                            Text(app.packageName, color = Muted, fontSize = 10.sp)
                                        }
                                        Text("OPEN", color = Yellow, fontWeight = FontWeight.Bold, modifier = Modifier.clickable {
                                            try {
                                                val launch = packageManager.getLaunchIntentForPackage(app.packageName)
                                                if (launch != null) startActivity(launch) else Toast.makeText(this@MainActivity, "No launch screen for this app.", Toast.LENGTH_SHORT).show()
                                            } catch (_: Exception) { Toast.makeText(this@MainActivity, "Unable to open app.", Toast.LENGTH_SHORT).show() }
                                        }.padding(8.dp))
                                    }
                                }
                            }
                        }
                        "App Diagnostics" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val apps = try { packageManager.getInstalledApplications(0) } catch (_: Exception) { emptyList() }
                            val launchable = apps.count { packageManager.getLaunchIntentForPackage(it.packageName) != null }
                            Text("App Diagnostics", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            InfoCard("Visible installed apps", apps.size.toString())
                            InfoCard("Launchable apps", launchable.toString())
                            InfoCard("Diagnostic result", if (apps.isNotEmpty()) "GOOD • Android returned an installed-app inventory." else "UNKNOWN • Android did not return an app inventory.")
                            InfoCard("Limitations", "Per-app background CPU/RAM usage and battery history require special Android usage access. This tool will not pretend to measure data it cannot access.")
                            ActionButton("RUN APP CHECK") { log("SUCCESS", "App Diagnostics", apps.size.toString() + " visible apps • " + launchable + " launchable apps") }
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
                            val sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
                            val sensors = sensorManager.getSensorList(Sensor.TYPE_ALL)
                            Text("Hardware Test", color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            InfoCard("Sensor inventory", sensors.size.toString() + " sensors reported by Android")
                            sensors.distinctBy { it.type }.forEach { sensor ->
                                InfoCard(sensor.name ?: "Unnamed sensor", "Type " + sensor.type + " • " + (sensor.vendor ?: "Vendor unavailable"))
                            }
                            InfoCard("Display / touch / speaker / camera", "These need a live user interaction or dedicated test pattern. This screen does not claim they passed automatically.")
                            InfoCard("Test tip", "Check touch response across the screen, play a sound, take a camera photo and verify the display for dead pixels.")
                            ActionButton("REFRESH SENSOR LIST") { log("SUCCESS", "Hardware Test", sensors.size.toString() + " sensors detected.") }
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
                        "Settings" -> { }

                        else -> Column(Modifier.weight(1f).padding(16.dp)) { Text(page, color = Yellow, fontSize = 21.sp, fontWeight = FontWeight.Bold) }
                    }
                    NavigationBar(containerColor = Panel, modifier = Modifier.navigationBarsPadding()) {
                        listOf("Home", "Other Tools", "Logs").forEach { item ->
                            NavigationBarItem(selected = page == item, onClick = { page = item }, icon = { Text(when(item) { "Home" -> "⌂"; "Other Tools" -> "⚒"; else -> "≡" }) }, label = { Text(item, fontSize = 10.sp) })
                        }
                    }
                }
                if (page == "Settings") {
                    Dialog(onDismissRequest = { page = "Home" }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                        Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp).heightIn(max = 680.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)) {
                            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("SETTINGS", color = Yellow, fontSize = 16.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp, modifier = Modifier.weight(1f))
                                    Text("✕", color = Yellow, fontSize = 22.sp, modifier = Modifier.clickable { page = "Home" }.padding(6.dp))
                                }

                            Text("SETTINGS", color = Yellow, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                            Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("ABOUT C100 SYSTEM FIXER", color = Yellow, fontSize = 18.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
                                    Text("A simple device utility designed to help users check device information and access supported maintenance tools.", color = Color.White, fontSize = 14.sp, lineHeight = 21.sp)
                                    Text("Version " + BuildConfig.VERSION_NAME + " • Beta testing", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("APP UPDATES", color = Yellow, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
                                    Text("Current version: " + BuildConfig.VERSION_NAME, color = Muted, fontSize = 12.sp)
                                    Text(updateStatus, color = if (updateDownloadUrl != null) Yellow else Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp)
                                    if (updateTitle.isNotBlank()) Text(updateTitle, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    if (updateNotes.isNotBlank()) Text(updateNotes.take(500), color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                                    OutlinedButton(onClick = { checkForUpdates() }, enabled = !updateChecking, modifier = Modifier.fillMaxWidth()) {
                                        Text(if (updateChecking) "CHECKING..." else "CHECK FOR UPDATES", color = Yellow, fontWeight = FontWeight.Bold)
                                    }
                                    if (updateDownloadUrl != null) {
                                        Button(onClick = { downloadAppUpdate() }, enabled = !updateDownloading, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = Black)) {
                                            Text(if (updateDownloading) "DOWNLOADING..." else "DOWNLOAD & INSTALL", fontWeight = FontWeight.Black)
                                        }
                                    }
                                }
                            }
                            Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("DEVELOPER & SOCIAL", color = Yellow, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)
                                    Text("Developed by", color = Muted, fontSize = 12.sp)
                                    Text("Jonell Candawan", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                                    OutlinedButton(onClick = { openUrl("https://www.facebook.com/share/1CySVbrLud/?mibextid=wwXIfr") }, modifier = Modifier.fillMaxWidth()) {
                                        Text("f", color = Color(0xFF1877F2), fontSize = 21.sp, fontWeight = FontWeight.Black)
                                        Spacer(Modifier.width(10.dp))
                                        Text("Facebook • Contact Me", fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(onClick = { openUrl("https://youtube.com/@emuzoneyt4694?si=FDVEK3A76M_c2Qhh") }, modifier = Modifier.fillMaxWidth()) {
                                        Text("▶", color = Color(0xFFFF0033), fontSize = 17.sp, fontWeight = FontWeight.Black)
                                        Spacer(Modifier.width(10.dp))
                                        Text("YouTube • Subscribe", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                                    Text("SUPPORT THE DEVELOPER", color = Yellow, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.3.sp)
                                    Text("If you find this app useful, you may support its continued development. Thank you!", color = Color.White, fontSize = 13.sp, lineHeight = 19.sp)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("G", color = Color(0xFF00AEEF), fontSize = 22.sp, fontWeight = FontWeight.Black)
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text("GCash", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                            Text("09564536431", color = Muted, fontSize = 14.sp)
                                            Text("JONELL CANDAWAN", color = Yellow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Divider(color = Color(0xFF3A3A3A))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("P", color = Color(0xFF0070E0), fontSize = 22.sp, fontWeight = FontWeight.Black)
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text("PayPal", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                            Text("jonellcandawan2020@gmail.com", color = Muted, fontSize = 13.sp)
                                        }
                                    }
                                }
                            }
                            Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("DISCLAIMER", color = Yellow, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)
                                    Text("C100 System Fixer is an independent utility and is not affiliated with or endorsed by realme. Features are limited by Android permissions and device compatibility. Some functions require Shizuku authorization. Results may vary, and no performance improvement is guaranteed. Use the app at your own discretion.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                                }
                            }
                            }
                        }
                    }
                }
                if (showShizukuDialog) {
                    Dialog(onDismissRequest = { showShizukuDialog = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                        Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp)) {
                            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("SHIZUKU", color = Yellow, fontSize = 17.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp, modifier = Modifier.weight(1f))
                                    Text("—", color = Muted, fontSize = 24.sp, modifier = Modifier.clickable { showShizukuDialog = false; shizukuMinimized = true }.padding(horizontal = 10.dp, vertical = 2.dp))
                                    Text("✕", color = Yellow, fontSize = 20.sp, modifier = Modifier.clickable { showShizukuDialog = false; shizukuMinimized = false }.padding(6.dp))
                                }
                                Text("Choose what you want to do with Shizuku.", color = Muted, fontSize = 12.sp)
                                Button(onClick = { downloadShizuku(); showShizukuDialog = false; shizukuMinimized = false }, modifier = Modifier.fillMaxWidth().height(48.dp), colors = ButtonDefaults.buttonColors(containerColor = Yellow, contentColor = Black)) {
                                    Text("⬇  DOWNLOAD SHIZUKU", fontWeight = FontWeight.Black)
                                }
                                OutlinedButton(onClick = { ShizukuBridge.connect(this@MainActivity) { shizukuStatus = it } }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                                    Text(if (ShizukuBridge.isConnected()) "CONNECTED • CHECK STATUS" else "CONNECT SHIZUKU", fontWeight = FontWeight.Bold)
                                }
                                Text(shizukuStatus, color = if (ShizukuBridge.isConnected()) Color(0xFF78D68B) else Muted, fontSize = 11.sp)
                                Text("Minimize keeps a small shortcut on Home. Close removes the window.", color = Muted, fontSize = 10.sp)
                            }
                        }
                    }
                }
                if (shizukuMinimized && !showShizukuDialog && !showBrandIntro && !showDisclaimer) {
                    Box(Modifier.fillMaxSize().padding(16.dp).navigationBarsPadding(), contentAlignment = Alignment.BottomEnd) {
                        Surface(color = Color(0xFF303030), shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp), shadowElevation = 8.dp, modifier = Modifier.clickable { shizukuMinimized = false; showShizukuDialog = true }) {
                            Text("◈ SHIZUKU", color = Yellow, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                        }
                    }
                }
                }
            }
        }
    }

    private fun downloadShizuku() {
        try {
            val url = "https://github.com/RikkaApps/Shizuku/releases/download/v13.6.0/shizuku-v13.6.0.r1086.2650830c-release.apk"
            val request = DownloadManager.Request(Uri.parse(url))
                .setTitle("Shizuku APK")
                .setDescription("Downloading official Shizuku installer")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Shizuku.apk")
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
            val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val id = manager.enqueue(request)
            prefs.edit().putLong("shizuku_download_id", id).apply()
            Toast.makeText(this, "Downloading Shizuku. The installer will open when finished.", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Could not start download. Check your internet connection.", Toast.LENGTH_LONG).show()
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
    private fun deviceStorageSummary(): String {
        return try {
            val stat = StatFs(Environment.getDataDirectory().absolutePath)
            val total = stat.totalBytes
            val available = stat.availableBytes
            val occupied = (total - available).coerceAtLeast(0)
            fmt(occupied) + " used • " + fmt(available) + " available • device data storage"
        } catch (_: Exception) {
            "Device storage details unavailable"
        }
    }
    private fun memorySummary(): String {
        return try {
            val manager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val info = ActivityManager.MemoryInfo()
            manager.getMemoryInfo(info)
            fmt(info.availMem) + " available of " + fmt(info.totalMem) + " total • Android memory reading"
        } catch (_: Exception) {
            "RAM information unavailable"
        }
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
            Image(painter = painterResource(id = R.mipmap.ic_launcher), contentDescription = "C100 System Fixer app icon", modifier = Modifier.fillMaxSize().clip(androidx.compose.foundation.shape.RoundedCornerShape(26.dp)), contentScale = ContentScale.Crop)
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
                Text(
                    "When you use One-Click Optimization, the device information and optimization logs will be sent automatically to the developer. IMEI 1 is included only if Android allows access; otherwise it will show NOT ACCESSIBLE.",
                    color = Yellow, fontSize = 11.sp, lineHeight = 16.sp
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

@Composable private fun FeatureCard(
    title: String,
    detail: String,
    accent: Color = Yellow,
    gradientColors: List<Color>? = null,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.975f else 1f, label = "featureCardPress")
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    val cardModifier = Modifier
        .fillMaxWidth()
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clip(shape)
        .then(
            if (gradientColors != null) {
                Modifier.background(Brush.linearGradient(gradientColors))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
            } else {
                Modifier.background(Panel, shape)
            }
        )
        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
    Box(modifier = cardModifier) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(title, color = if (gradientColors != null) Color.White else accent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.height(5.dp))
            Text(detail, color = if (gradientColors != null) Color.White.copy(alpha = 0.9f) else Muted, fontSize = 12.sp)
        }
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
