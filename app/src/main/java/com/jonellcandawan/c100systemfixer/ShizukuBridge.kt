package com.jonellcandawan.c100systemfixer

import android.app.Activity
import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import rikka.shizuku.Shizuku

object ShizukuBridge {
    private const val REQUEST_CODE = 7102
    private val mainHandler = Handler(Looper.getMainLooper())
    private var optimizer: IOptimizerService? = null
    private var pendingActivity: Activity? = null
    private var statusCallback: ((String) -> Unit)? = null

    private val targets = arrayOf(
        "com.facebook.katana",
        "com.google.android.youtube",
        "com.facebook.orca",
        "com.instagram.android",
        "com.zhiliaoapp.musically",
        "com.android.chrome"
    )

    private fun publish(message: String) {
        mainHandler.post { statusCallback?.invoke(message) }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            optimizer = IOptimizerService.Stub.asInterface(binder)
            publish(if (optimizer != null) "CONNECTED • Shizuku authorized and ready" else "FAILED • Could not attach optimizer service")
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            optimizer = null
            publish("DISCONNECTED • Shizuku service stopped")
        }
    }

    private val permissionListener = object : Shizuku.OnRequestPermissionResultListener {
        override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
            if (requestCode != REQUEST_CODE) return
            Shizuku.removeRequestPermissionResultListener(this)
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                publish("Permission granted • Connecting optimizer...")
                bindService()
            } else {
                publish("PERMISSION DENIED • Allow C100 System Fixer in Shizuku")
            }
        }
    }

    fun status(): String = if (optimizer != null) "CONNECTED • Shizuku authorized and ready" else "NOT CONNECTED • Tap Connect Shizuku"

    fun isConnected(): Boolean = optimizer != null

    fun connect(activity: Activity, callback: (String) -> Unit) {
        statusCallback = callback
        pendingActivity = activity
        if (!Shizuku.pingBinder()) {
            publish("SHIZUKU NOT RUNNING • Open Shizuku and start its service first")
            return
        }
        try {
            if (Shizuku.isPreV11()) {
                publish("UNSUPPORTED • Please update Shizuku to a current version")
                return
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.addRequestPermissionResultListener(permissionListener)
                Shizuku.requestPermission(REQUEST_CODE)
                publish("WAITING • Approve C100 System Fixer in the Shizuku permission prompt")
                return
            }
            bindService()
        } catch (e: Exception) {
            publish("CONNECTION ERROR • ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun bindService() {
        val activity = pendingActivity ?: return
        try {
            val args = Shizuku.UserServiceArgs(
                ComponentName(activity, OptimizerUserService::class.java)
            ).daemon(false).tag("c100-system-fixer-optimizer").processNameSuffix("optimizer").version(1)
            Shizuku.bindUserService(args, connection)
            publish("CONNECTING • Starting privileged optimizer service...")
        } catch (e: Exception) {
            publish("BIND FAILED • ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun forceStopSelectedApps(selectedPackages: Array<String>): String? {
        return try {
            optimizer?.forceStopApps(selectedPackages)
        } catch (e: Exception) {
            "FAILED|Shizuku| ${e.message ?: e.javaClass.simpleName}"
        }
    }
}
