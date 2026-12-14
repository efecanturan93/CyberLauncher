package com.cyber.launcher

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppInfo(val name: String, val packageName: String, val icon: ImageBitmap)

data class WeatherState(
    val cityLabel: String = "",
    val tempText: String = "--°C",
    val condition: String = "Yükleniyor...",
    val rainInfo: String = "Yağmur: --%"
)

object AppCache {
    var cachedApps: List<AppInfo> = emptyList()
}

suspend fun loadInstalledAppsAsync(context: Context): List<AppInfo> = withContext(Dispatchers.IO) {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN, null).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
    val list = pm.queryIntentActivities(intent, 0)
        .map {
            AppInfo(
                name = it.loadLabel(pm).toString(),
                packageName = it.activityInfo.packageName,
                icon = it.loadIcon(pm).toBitmap(56, 56).asImageBitmap()
            )
        }
        .distinctBy { it.packageName }
        .sortedBy { it.name.lowercase() }
    AppCache.cachedApps = list
    list
}

@SuppressLint("WrongConstant")
fun expandNotifications(context: Context) {
    try {
        val sbService = context.getSystemService("statusbar")
        val statusbarManager = Class.forName("android.app.StatusBarManager")
        val showMethod = statusbarManager.getMethod("expandNotificationsPanel")
        showMethod.invoke(sbService)
    } catch (_: Exception) {}
}

fun getFreeRamPercent(context: Context): Int {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mi = ActivityManager.MemoryInfo()
    am.getMemoryInfo(mi)
    return ((mi.availMem.toFloat() / mi.totalMem.toFloat()) * 100).toInt()
}

fun getFreeRamMb(context: Context): Long {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mi = ActivityManager.MemoryInfo()
    am.getMemoryInfo(mi)
    return mi.availMem / (1024 * 1024)
}

fun openAppInfoSettings(context: Context, packageName: String) {
    try {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "Uygulama bilgisi açılamadı", Toast.LENGTH_SHORT).show()
    }
}

fun uninstallAppPackage(context: Context, packageName: String) {
    try {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.parse("package:$packageName")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "Bu uygulama kaldırılamıyor", Toast.LENGTH_SHORT).show()
    }
}

fun sendTextToSelectedNoteApp(context: Context, noteText: String) {
    val prefs = context.getSharedPreferences("cyber_prefs", Context.MODE_PRIVATE)
    val targetPkg = prefs.getString("note_app_pkg", "ASK") ?: "ASK"

    val baseSend = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "CyberLauncher Notu")
        putExtra(Intent.EXTRA_TEXT, noteText)
    }

    if (targetPkg != "ASK" && targetPkg.isNotBlank()) {
        val targeted = Intent(baseSend).apply { setPackage(targetPkg) }
        try {
            context.startActivity(targeted)
            return
        } catch (_: Exception) {}
    }

    try {
        context.startActivity(Intent.createChooser(baseSend, "Not Uygulaması Seç"))
    } catch (_: Exception) {
        Toast.makeText(context, "Paylaşılacak uygulama bulunamadı", Toast.LENGTH_SHORT).show()
    }
}

fun sendToGoogleTasks(context: Context, taskText: String) {
    val tasksPkg = "com.google.android.apps.tasks"
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        setPackage(tasksPkg)
        putExtra(Intent.EXTRA_SUBJECT, taskText)
        putExtra(Intent.EXTRA_TEXT, taskText)
    }
    try {
        context.startActivity(sendIntent)
    } catch (_: Exception) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(tasksPkg)
        if (launchIntent != null) {
            context.startActivity(launchIntent)
        } else {
            Toast.makeText(context, "Google Görevler yüklü değil, genel paylaşım açılıyor", Toast.LENGTH_SHORT).show()
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, taskText)
            }
            try { context.startActivity(Intent.createChooser(fallback, "Görev Uygulaması Seç")) } catch (_: Exception) {}
        }
    }
}

fun openSelectedNoteApp(context: Context) {
    val prefs = context.getSharedPreferences("cyber_prefs", Context.MODE_PRIVATE)
    val targetPkg = prefs.getString("note_app_pkg", "ASK") ?: "ASK"

    if (targetPkg != "ASK" && targetPkg.isNotBlank()) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(targetPkg)
        if (launchIntent != null) {
            context.startActivity(launchIntent)
            return
        }
    }
    sendTextToSelectedNoteApp(context, "")
}
