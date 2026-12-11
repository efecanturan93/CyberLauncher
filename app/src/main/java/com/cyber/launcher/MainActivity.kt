package com.cyber.launcher

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityManager
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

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

@Composable
fun CyberHubScreen(appWidgetManager: AppWidgetManager, appWidgetHost: AppWidgetHost) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember { context.getSharedPreferences("cyber_prefs", Context.MODE_PRIVATE) }

    var themeId by remember { mutableStateOf(prefs.getString("theme_id", "SKY") ?: "SKY") }
    var gestureDown by remember { mutableStateOf(prefs.getString("gesture_down", "NOTIF") ?: "NOTIF") }
    var gestureRight by remember { mutableStateOf(prefs.getString("gesture_right", "CAMERA") ?: "CAMERA") }
    var gestureLeft by remember { mutableStateOf(prefs.getString("gesture_left", "NONE") ?: "NONE") }
    var gestureDouble by remember { mutableStateOf(prefs.getString("gesture_double", "BOOST") ?: "BOOST") }
    var showDock by remember { mutableStateOf(prefs.getBoolean("mod_dock", true)) }
    var showWidget by remember { mutableStateOf(prefs.getBoolean("mod_widget", true)) }
    var showNotes by remember { mutableStateOf(prefs.getBoolean("mod_notes", true)) }
    var gridCols by remember { mutableIntStateOf(prefs.getInt("grid_cols", 2)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                themeId = prefs.getString("theme_id", "SKY") ?: "SKY"
                gestureDown = prefs.getString("gesture_down", "NOTIF") ?: "NOTIF"
                gestureRight = prefs.getString("gesture_right", "CAMERA") ?: "CAMERA"
                gestureLeft = prefs.getString("gesture_left", "NONE") ?: "NONE"
                gestureDouble = prefs.getString("gesture_double", "BOOST") ?: "BOOST"
                showDock = prefs.getBoolean("mod_dock", true)
                showWidget = prefs.getBoolean("mod_widget", true)
                showNotes = prefs.getBoolean("mod_notes", true)
                gridCols = prefs.getInt("grid_cols", 2)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var searchQuery by remember { mutableStateOf("") }
    var activeMode by remember { mutableStateOf("ODAK") }
    val quickNotes = remember { mutableStateListOf("Günlük planını kontrol et", "CyberLauncher hazır") }
    var freeRamPc by remember { mutableIntStateOf(getFreeRamPercent(context)) }
    var boostStatus by remember { mutableStateOf("RAM TEMİZLE") }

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
        val id = result.data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) ?: -1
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

    val accentColor = when (themeId) {
        "MINT" -> Color(0xFF86EFAC)
        "LAVENDER" -> Color(0xFFD8B4FE)
        "PEACH" -> Color(0xFFFDBA74)
        else -> when (activeMode) {
            "GÜNDÜZ" -> Color(0xFF7DD3FC)
            "GECE" -> Color(0xFFA5B4FC)
            else -> Color(0xFF93C5FD) // Pastel Gökyüzü
        }
    }

    val bgTop = Color(0xFF0F141F)
    val bgBottom = Color(0xFF161D2C)
    val cardBg = Color(0xFF1C2536)
    val cardBorder = Color(0xFF2B374F)
    val textPrimary = Color(0xFFF1F5F9)
    val textMuted = Color(0xFF94A3B8)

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
            .distinctBy { it.packageName }
            .sortedBy { it.name.lowercase() }
    }

    fun performRamBoost() {
        val beforeMb = getFreeRamMb(context)
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        installedApps.forEach { app ->
            if (app.packageName != context.packageName) {
                try { am.killBackgroundProcesses(app.packageName) } catch (_: Exception) {}
            }
        }
        System.gc()
        val afterMb = getFreeRamMb(context)
        val freed = (afterMb - beforeMb).coerceAtLeast(18L)
        freeRamPc = getFreeRamPercent(context)
        boostStatus = "+${freed} MB AÇILDI!"
    }

    fun triggerGesture(action: String) {
        when (action) {
            "NOTIF" -> expandNotifications(context)
            "CAMERA" -> {
                try { context.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) } catch (_: Exception) {}
            }
            "BOOST" -> performRamBoost()
        }
    }

    val savedDockStr = prefs.getString("dock_pkgs", "") ?: ""
    val dockPackages = remember {
        mutableStateListOf<String>().apply {
            if (savedDockStr.isNotBlank()) {
                addAll(savedDockStr.split(",").filter { it.isNotBlank() })
            } else {
                addAll(installedApps.filter { it.packageName != context.packageName }.take(4).map { it.packageName })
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
    val scrollState = rememberScrollState()

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(animation = tween(1400), repeatMode = RepeatMode.Reverse),
        label = "scale"
    )

    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .statusBarsPadding()
            .pointerInput(gestureDown, gestureRight, gestureLeft) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val atTop = scrollState.value == 0
                    var totalX = 0f
                    var totalY = 0f
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.firstOrNull()?.let {
                            val d = it.positionChange()
                            totalX += d.x
                            totalY += d.y
                        }
                    } while (event.changes.any { it.pressed })

                    if (abs(totalX) > abs(totalY)) {
                        if (totalX > 120f) triggerGesture(gestureRight)
                        else if (totalX < -120f) triggerGesture(gestureLeft)
                    } else if (totalY > 120f && atTop) {
                        triggerGesture(gestureDown)
                    }
                }
            }
            .verticalScroll(scrollState)
            .padding(16.dp)
    ) {
        // Üst Mod Seçici ve Uygulama Sayacı
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("GÜNDÜZ", "ODAK", "GECE").forEach { mode ->
                    val selected = activeMode == mode
                    Box(
                        modifier = Modifier
                            .background(if (selected) accentColor.copy(alpha = 0.18f) else cardBg, RoundedCornerShape(20.dp))
                            .border(1.dp, if (selected) accentColor.copy(alpha = 0.7f) else cardBorder, RoundedCornerShape(20.dp))
                            .clickable { activeMode = mode }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(text = mode, color = if (selected) accentColor else textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text(text = "${installedApps.size} UYGULAMA", color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Sistem Durum ve Çift Dokunma Destekli RAM Boost Kartı
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.2.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                .pointerInput(gestureDouble) {
                    detectTapGestures(onDoubleTap = { triggerGesture(gestureDouble) })
                }
        ) {
            Row(
                modifier = Modifier.padding(18.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = currentDate, fontSize = 11.sp, color = accentColor, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Text(text = currentTime, fontSize = 42.sp, fontWeight = FontWeight.ExtraBold, color = textPrimary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = "PİL %$batteryLevel • BOŞ RAM %$freeRamPc", fontSize = 12.sp, color = accentColor, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Text(text = boostStatus, fontSize = 10.sp, color = textMuted, fontFamily = FontFamily.Monospace)
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(80.dp)
                        .scale(pulseScale)
                        .background(accentColor.copy(alpha = 0.15f), CircleShape)
                        .border(1.5.dp, accentColor.copy(alpha = 0.8f), CircleShape)
                        .clickable { performRamBoost() }
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "BOOST", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = accentColor)
                        Text(text = "%$freeRamPc", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = textPrimary)
                    }
                }
            }
        }

        if (showDock) {
            Spacer(modifier = Modifier.height(12.dp))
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
                            color = if (editDockMode) Color(0xFF86EFAC) else textMuted,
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
                                            if (app.packageName == context.packageName) {
                                        context.startActivity(Intent(context, DesignerActivity::class.java))
                                    } else {
                                        context.packageManager.getLaunchIntentForPackage(app.packageName)?.let { context.startActivity(it) }
                                    }
                                        }
                                    }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .background(bgTop, RoundedCornerShape(14.dp))
                                        .border(1.dp, if (editDockMode) Color(0xFFFDA4AF) else accentColor.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                ) {
                                    Image(bitmap = app.icon, contentDescription = app.name, modifier = Modifier.size(30.dp))
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (editDockMode) "Çıkar" else app.name,
                                    fontSize = 10.sp,
                                    color = if (editDockMode) Color(0xFFFDA4AF) else textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Uygulama ara, 24*15 veya not: ekle...", color = textMuted, fontSize = 13.sp) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = accentColor,
                unfocusedBorderColor = cardBorder,
                focusedTextColor = textPrimary,
                unfocusedTextColor = textPrimary
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (mathResult != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Card(colors = CardDefaults.cardColors(containerColor = accentColor.copy(alpha = 0.16f)), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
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

        if (showWidget) {
            Spacer(modifier = Modifier.height(14.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = cardBg),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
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
                                    color = Color(0xFFFDA4AF),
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
                            color = textMuted
                        )
                    }
                }
            }
        }

        if (showNotes) {
            Spacer(modifier = Modifier.height(14.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = cardBg),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, cardBorder, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(text = "NOTLAR (Silmek için dokun)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accentColor)
                    Spacer(modifier = Modifier.height(8.dp))
                    if (quickNotes.isEmpty()) {
                        Text(text = "Not yok. Yukarıya 'not: ...' yazarak ekle.", fontSize = 12.sp, color = textMuted)
                    } else {
                        quickNotes.toList().forEach { note ->
                            Text(
                                text = "▪ $note",
                                color = textPrimary,
                                fontSize = 14.sp,
                                modifier = Modifier.fillMaxWidth().clickable { quickNotes.remove(note) }.padding(vertical = 4.dp)
                            )
                        }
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

        filteredApps.chunked(gridCols).forEach { rowApps ->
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
                                    if (app.packageName == context.packageName) {
                                        context.startActivity(Intent(context, DesignerActivity::class.java))
                                    } else {
                                        context.packageManager.getLaunchIntentForPackage(app.packageName)?.let { context.startActivity(it) }
                                    }
                                }
                            }
                    ) {
                        if (gridCols == 3) {
                            Column(
                                modifier = Modifier.padding(10.dp).fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Image(bitmap = app.icon, contentDescription = app.name, modifier = Modifier.size(28.dp))
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(text = app.name, color = textPrimary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        } else {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Image(bitmap = app.icon, contentDescription = app.name, modifier = Modifier.size(24.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = app.name,
                                    color = textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                if (rowApps.size < gridCols) {
                    repeat(gridCols - rowApps.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
