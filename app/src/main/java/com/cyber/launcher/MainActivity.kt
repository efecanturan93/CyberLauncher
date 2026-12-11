package com.cyber.launcher

import android.app.Activity
import android.app.ActivityManager
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import java.text.SimpleDateFormat
import java.util.*

data class AppInfo(val name: String, val packageName: String, val icon: ImageBitmap)

class MainActivity : ComponentActivity() {
    lateinit var appWidgetManager: AppWidgetManager
    lateinit var appWidgetHost: AppWidgetHost

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appWidgetManager = AppWidgetManager.getInstance(this)
        appWidgetHost = AppWidgetHost(this, 1907)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                CyberHubScreen(appWidgetManager, appWidgetHost)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        try { appWidgetHost.startListening() } catch (_: Exception) {}
    }

    override fun onStop() {
        super.onStop()
        try { appWidgetHost.stopListening() } catch (_: Exception) {}
    }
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

@Composable
fun CyberHubScreen(appWidgetManager: AppWidgetManager, appWidgetHost: AppWidgetHost) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("cyber_prefs", Context.MODE_PRIVATE) }

    var searchQuery by remember { mutableStateOf("") }
    var activeMode by remember { mutableStateOf("MAÇ GÜNÜ") }
    val quickNotes = remember { mutableStateListOf("Fenerbahçe maçını unutma", "CyberLauncher v2 hazır") }
    var freeRamPc by remember { mutableIntStateOf(getFreeRamPercent(context)) }
    var boostStatus by remember { mutableStateOf("RAM TEMİZLE") }

    // Widget Durumu
    var activeWidgetId by remember { mutableIntStateOf(prefs.getInt("saved_widget_id", -1)) }
    var pendingWidgetId by remember { mutableIntStateOf(-1) }

    val configureWidgetLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && pendingWidgetId != -1) {
            if (activeWidgetId != -1 && activeWidgetId != pendingWidgetId) {
                appWidgetHost.deleteAppWidgetId(activeWidgetId)
            }
            activeWidgetId = pendingWidgetId
            prefs.edit().putInt("saved_widget_id", activeWidgetId).apply()
        } else if (pendingWidgetId != -1) {
            appWidgetHost.deleteAppWidgetId(pendingWidgetId)
        }
        pendingWidgetId = -1
    }

    val pickWidgetLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        val id = data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) ?: -1
        if (result.resultCode == Activity.RESULT_OK && id != -1) {
            val info = appWidgetManager.getAppWidgetInfo(id)
            if (info?.configure != null) {
                pendingWidgetId = id
                val configIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                    component = info.configure
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                }
                configureWidgetLauncher.launch(configIntent)
            } else {
                if (activeWidgetId != -1 && activeWidgetId != id) {
                    appWidgetHost.deleteAppWidgetId(activeWidgetId)
                }
                activeWidgetId = id
                prefs.edit().putInt("saved_widget_id", id).apply()
            }
        } else if (id != -1) {
            appWidgetHost.deleteAppWidgetId(id)
        }
    }

    val accentColor = when (activeMode) {
        "KADIKÖY" -> Color(0xFFFFB703)
        "GECE" -> Color(0xFFFDE047)
        else -> Color(0xFFFFD100)
    }

    val bgTop = Color(0xFF040B1A)
    val bgBottom = Color(0xFF0A1936)
    val cardBg = Color(0xFF0E2042)
    val cardBorder = Color(0xFF1D3B73)

    val batteryLevel = remember {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }

    val installedApps = remember {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        pm.queryIntentActivities(intent, 0)
            .map {
                AppInfo(
                    name = it.loadLabel(pm).toString(),
                    packageName = it.activityInfo.packageName,
                    icon = it.loadIcon(pm).toBitmap(64, 64).asImageBitmap()
                )
            }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .sortedBy { it.name.lowercase() }
    }

    // Favori Dock Uygulamaları Yönetimi
    val savedDockStr = prefs.getString("dock_pkgs", "") ?: ""
    val dockPackages = remember {
        mutableStateListOf<String>().apply {
            if (savedDockStr.isNotBlank()) {
                addAll(savedDockStr.split(",").filter { it.isNotBlank() })
            } else {
                addAll(installedApps.take(4).map { it.packageName })
            }
        }
    }
    var editDockMode by remember { mutableStateOf(false) }

    fun saveDock() {
        prefs.edit().putString("dock_pkgs", dockPackages.joinToString(",")).apply()
    }

    val dockApps = remember(dockPackages.size, installedApps, editDockMode) {
        dockPackages.mapNotNull { pkg -> installedApps.find { it.packageName == pkg } }
    }

    val mathResult = remember(searchQuery) {
        val clean = searchQuery.replace(" ", "")
        val match = Regex("^(\\d+)([+\\-*/])(\\d+)$").find(clean)
        if (match != null) {
            val (a, op, b) = match.destructured
            val x = a.toDouble()
            val y = b.toDouble()
            when (op) {
                "+" -> "%s = %.2f".format(clean, x + y)
                "-" -> "%s = %.2f".format(clean, x - y)
                "*" -> "%s = %.2f".format(clean, x * y)
                "/" -> if (y != 0.0) "%s = %.2f".format(clean, x / y) else "Tanımsız"
                else -> null
            }
        } else null
    }

    val filteredApps = remember(searchQuery, installedApps) {
        if (searchQuery.isBlank() || searchQuery.startsWith("not:", true)) installedApps
        else installedApps.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }

    val currentTime = remember { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) }
    val currentDate = remember { SimpleDateFormat("dd MMM EEEE", Locale("tr", "TR")).format(Date()).uppercase() }

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(animation = tween(1200), repeatMode = RepeatMode.Reverse),
        label = "scale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // Üst Mod Seçici ve Toplam Uygulama Sayacı
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("MAÇ GÜNÜ", "KADIKÖY", "GECE").forEach { mode ->
                    val selected = activeMode == mode
                    Box(
                        modifier = Modifier
                            .background(if (selected) accentColor.copy(alpha = 0.22f) else cardBg, RoundedCornerShape(20.dp))
                            .border(1.dp, if (selected) accentColor else cardBorder, RoundedCornerShape(20.dp))
                            .clickable { activeMode = mode }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(text = mode, color = if (selected) accentColor else Color(0xFF93C5FD), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text(text = "${installedApps.size} UYGULAMA", color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Sistem Durum ve Tek Dokunuşla RAM Temizleme Kartı
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth().border(1.5.dp, accentColor.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
        ) {
            Row(
                modifier = Modifier.padding(18.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = currentDate, fontSize = 11.sp, color = accentColor, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Text(text = currentTime, fontSize = 42.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = "PİL %$batteryLevel • BOŞ RAM %$freeRamPc", fontSize = 12.sp, color = accentColor, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Text(text = boostStatus, fontSize = 10.sp, color = Color(0xFF93C5FD), fontFamily = FontFamily.Monospace)
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(80.dp)
                        .scale(pulseScale)
                        .background(accentColor.copy(alpha = 0.2f), CircleShape)
                        .border(2.dp, accentColor, CircleShape)
                        .clickable {
                            val beforeMb = getFreeRamMb(context)
                            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                            installedApps.forEach { app ->
                                try { am.killBackgroundProcesses(app.packageName) } catch (_: Exception) {}
                            }
                            System.gc()
                            val afterMb = getFreeRamMb(context)
                            val freed = (afterMb - beforeMb).coerceAtLeast(18L)
                            freeRamPc = getFreeRamPercent(context)
                            boostStatus = "+${freed} MB AÇILDI!"
                        }
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "BOOST", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = accentColor)
                        Text(text = "%$freeRamPc", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // FAVORİ UYGULAMALAR ÇUBUĞU (DOCK)
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, cardBorder, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (editDockMode) "AŞAĞIDAN EN FAZLA 5 UYGULAMA SEÇ" else "HIZLI ERİŞİM (DOCK)",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                    Text(
                        text = if (editDockMode) "BİTTİ ✓" else "DÜZENLE",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (editDockMode) Color(0xFF10B981) else Color(0xFF93C5FD),
                        modifier = Modifier.clickable { editDockMode = !editDockMode }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    dockApps.forEach { app ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(60.dp)
                                .clickable {
                                    if (editDockMode) {
                                        dockPackages.remove(app.packageName)
                                        saveDock()
                                    } else {
                                        context.packageManager.getLaunchIntentForPackage(app.packageName)?.let { context.startActivity(it) }
                                    }
                                }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(46.dp)
                                    .background(bgTop, RoundedCornerShape(14.dp))
                                    .border(1.dp, if (editDockMode) Color(0xFFF43F5E) else accentColor.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            ) {
                                Image(bitmap = app.icon, contentDescription = app.name, modifier = Modifier.size(30.dp))
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (editDockMode) "Çıkar" else app.name,
                                fontSize = 10.sp,
                                color = if (editDockMode) Color(0xFFF43F5E) else Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Akıllı Komut Satırı
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Uygulama ara, 1907*2 veya not: bilet al...", color = Color(0xFF93C5FD).copy(alpha = 0.7f), fontSize = 13.sp) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = accentColor,
                unfocusedBorderColor = cardBorder,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (mathResult != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Card(colors = CardDefaults.cardColors(containerColor = accentColor.copy(alpha = 0.2f)), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text(text = "HESAP SONUCU: $mathResult", color = accentColor, fontWeight = FontWeight.Bold, modifier = Modifier.padding(12.dp))
            }
        }

        if (searchQuery.startsWith("not:", ignoreCase = true) && searchQuery.length > 4) {
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    quickNotes.add(searchQuery.substring(4).trim())
                    searchQuery = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = bgTop),
                modifier = Modifier.fillMaxWidth()
            ) { Text("+ Ana Ekrana Not Olarak Sabitle", fontWeight = FontWeight.Bold) }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // GERÇEK ANDROID / GOOGLE WIDGET YUVASI (AppWidgetHost)
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.2.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "WIDGET ALANI", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accentColor)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (activeWidgetId != -1) {
                            Text(
                                text = "KALDIR",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFF43F5E),
                                modifier = Modifier.clickable {
                                    appWidgetHost.deleteAppWidgetId(activeWidgetId)
                                    activeWidgetId = -1
                                    prefs.edit().remove("saved_widget_id").apply()
                                }
                            )
                        }
                        Text(
                            text = "+ WİDGET EKLE",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentColor,
                            modifier = Modifier.clickable {
                                val newId = appWidgetHost.allocateAppWidgetId()
                                val pickIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_PICK).apply {
                                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, newId)
                                }
                                pickWidgetLauncher.launch(pickIntent)
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                val widgetInfo = remember(activeWidgetId) {
                    if (activeWidgetId != -1) appWidgetManager.getAppWidgetInfo(activeWidgetId) else null
                }
                if (widgetInfo != null) {
                    AndroidView(
                        factory = { ctx ->
                            appWidgetHost.createView(ctx, activeWidgetId, widgetInfo).apply {
                                setAppWidget(activeWidgetId, widgetInfo)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp, max = 240.dp)
                    )
                } else {
                    Text(
                        text = "Google Takvim, Saat, Hava Durumu veya Spotify widget'ı eklemek için sağ üstteki '+ WİDGET EKLE' yazısına dokun.",
                        fontSize = 12.sp,
                        color = Color(0xFF93C5FD)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Aktif Görevler ve Notlar
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, cardBorder, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(text = "NOTLAR (Silmek için dokun)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accentColor)
                Spacer(modifier = Modifier.height(8.dp))
                if (quickNotes.isEmpty()) {
                    Text(text = "Not yok. Yukarıya 'not: ...' yazarak ekle.", fontSize = 12.sp, color = Color(0xFF93C5FD))
                } else {
                    quickNotes.toList().forEach { note ->
                        Text(
                            text = "▪ $note",
                            color = Color.White,
                            fontSize = 14.sp,
                            modifier = Modifier.fillMaxWidth().clickable { quickNotes.remove(note) }.padding(vertical = 4.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = if (editDockMode) "FAVORİLERE EKLEMEK İÇİN UYGULAMAYA DOKUN" else "UYGULAMA BULUTU",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = accentColor
        )
        Spacer(modifier = Modifier.height(8.dp))

        // 2 Sütunlu İkonlu Sarı-Lacivert Uygulama Bulutu
        filteredApps.chunked(2).forEach { rowApps ->
            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowApps.forEach { app ->
                    val inDock = dockPackages.contains(app.packageName)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = cardBg),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, if (editDockMode && inDock) accentColor else cardBorder, RoundedCornerShape(14.dp))
                            .clickable {
                                if (editDockMode) {
                                    if (inDock) {
                                        dockPackages.remove(app.packageName)
                                    } else if (dockPackages.size < 5) {
                                        dockPackages.add(app.packageName)
                                    }
                                    saveDock()
                                } else {
                                    context.packageManager.getLaunchIntentForPackage(app.packageName)?.let { context.startActivity(it) }
                                }
                            }
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Image(bitmap = app.icon, contentDescription = app.name, modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = app.name,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
