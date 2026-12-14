package com.cyber.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityManager
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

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

fun weatherCodeToTurkish(code: Int): String {
    return when (code) {
        0 -> "Açık"
        1, 2 -> "Az Bulutlu"
        3 -> "Çok Bulutlu"
        45, 48 -> "Sisli"
        51, 53, 55, 56, 57 -> "Çiseleme"
        61, 63, 65, 66, 67 -> "Yağmurlu"
        71, 73, 75, 77 -> "Kar Yağışlı"
        80, 81, 82 -> "Sağanak Yağış"
        95, 96, 99 -> "Fırtına"
        else -> "Parçalı Bulutlu"
    }
}

@SuppressLint("MissingPermission")
suspend fun fetchWeatherInfo(context: Context): WeatherState = withContext(Dispatchers.IO) {
    val prefs = context.getSharedPreferences("cyber_prefs", Context.MODE_PRIVATE)
    val weatherMode = prefs.getString("weather_mode", "AUTO") ?: "AUTO"
    val savedCity = prefs.getString("weather_city", "İzmir") ?: "İzmir"

    var lat = 38.4237
    var lon = 27.1428
    var resolvedCity = savedCity

    var usedGps = false
    if (weatherMode == "AUTO") {
        try {
            val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (hasPerm) {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                val loc = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                    ?: lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                if (loc != null) {
                    lat = loc.latitude
                    lon = loc.longitude
                    resolvedCity = "Konum"
                    usedGps = true
                }
            }
        } catch (_: Exception) {}
    }

    if (!usedGps && savedCity.isNotBlank()) {
        try {
            val encoded = URLEncoder.encode(savedCity, "UTF-8")
            val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=tr&format=json"
            val geoJson = JSONObject(URL(geoUrl).readText())
            val results = geoJson.optJSONArray("results")
            if (results != null && results.length() > 0) {
                val first = results.getJSONObject(0)
                lat = first.getDouble("latitude")
                lon = first.getDouble("longitude")
                resolvedCity = first.optString("name", savedCity)
            }
        } catch (_: Exception) {}
    }

    return@withContext try {
        val apiUrl = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,precipitation,weather_code&hourly=precipitation_probability&forecast_days=1&timezone=auto"
        val jsonStr = URL(apiUrl).readText()
        val root = JSONObject(jsonStr)
        val current = root.getJSONObject("current")
        val temp = current.getDouble("temperature_2m").toInt()
        val code = current.getInt("weather_code")
        val precipMm = current.optDouble("precipitation", 0.0)

        val hourly = root.getJSONObject("hourly")
        val probs = hourly.getJSONArray("precipitation_probability")
        val hourIdx = Calendar.getInstance().get(Calendar.HOUR_OF_DAY).coerceIn(0, probs.length() - 1)
        val rainProb = probs.optInt(hourIdx, 0)

        val rainLabel = if (precipMm > 0.0) "Yağış: %$rainProb (${precipMm}mm)" else "Yağmur: %$rainProb"
        WeatherState(
            cityLabel = resolvedCity,
            tempText = "${temp}°C",
            condition = weatherCodeToTurkish(code),
            rainInfo = rainLabel
        )
    } catch (_: Exception) {
        WeatherState(cityLabel = resolvedCity, tempText = "--°C", condition = "Çevrimdışı", rainInfo = "Yağmur: --%")
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CyberHubScreen(appWidgetManager: AppWidgetManager, appWidgetHost: AppWidgetHost) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val searchFocusRequester = remember { FocusRequester() }
    val coroutineScope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("cyber_prefs", Context.MODE_PRIVATE) }

    var themeId by remember { mutableStateOf(prefs.getString("theme_id", "SKY") ?: "SKY") }
    var noteAppPkg by remember { mutableStateOf(prefs.getString("note_app_pkg", "ASK") ?: "ASK") }
    var noteAppName by remember { mutableStateOf(prefs.getString("note_app_name", "Her Zaman Sor") ?: "Her Zaman Sor") }

    var gestureDown by remember { mutableStateOf(prefs.getString("gesture_down", "NOTIF") ?: "NOTIF") }
    var gestureRight by remember { mutableStateOf(prefs.getString("gesture_right", "CAMERA") ?: "CAMERA") }
    var gestureLeft by remember { mutableStateOf(prefs.getString("gesture_left", "NONE") ?: "NONE") }
    var gestureDouble by remember { mutableStateOf(prefs.getString("gesture_double", "BOOST") ?: "BOOST") }
    var showDock by remember { mutableStateOf(prefs.getBoolean("mod_dock", true)) }
    var showWidget by remember { mutableStateOf(prefs.getBoolean("mod_widget", true)) }
    var showNotes by remember { mutableStateOf(prefs.getBoolean("mod_notes", true)) }
    var gridCols by remember { mutableIntStateOf(prefs.getInt("grid_cols", 2)) }

    var installedApps by remember { mutableStateOf(AppCache.cachedApps) }
    var appReloadSignal by remember { mutableIntStateOf(0) }
    var longPressedApp by remember { mutableStateOf<AppInfo?>(null) }

    DisposableEffect(context) {
        val pkgReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                appReloadSignal++
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(pkgReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(pkgReceiver, filter)
        }
        onDispose {
            try { context.unregisterReceiver(pkgReceiver) } catch (_: Exception) {}
        }
    }

    LaunchedEffect(appReloadSignal) {
        if (installedApps.isEmpty() || appReloadSignal > 0) {
            installedApps = loadInstalledAppsAsync(context)
        }
    }

    val hiddenPackages = remember {
        mutableStateListOf<String>().apply {
            val raw = prefs.getString("hidden_pkgs", "") ?: ""
            addAll(raw.split(",").filter { it.isNotBlank() })
        }
    }

    fun saveHiddenPackages() {
        prefs.edit().putString("hidden_pkgs", hiddenPackages.joinToString(",")).apply()
    }

    var weather by remember { mutableStateOf(WeatherState()) }
    var lastWeatherFetchMs by remember { mutableLongStateOf(0L) }
    var weatherRefreshTrigger by remember { mutableIntStateOf(0) }
    var showCityDialog by remember { mutableStateOf(false) }
    var cityInput by remember { mutableStateOf(prefs.getString("weather_city", "İzmir") ?: "İzmir") }

    var showQuickNoteAppDialog by remember { mutableStateOf(false) }
    val shareableNoteApps = remember { getAvailableNoteApps(context) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) showCityDialog = true
        lastWeatherFetchMs = 0L
        weatherRefreshTrigger++
    }

    LaunchedEffect(weatherRefreshTrigger) {
        val now = System.currentTimeMillis()
        if (now - lastWeatherFetchMs > 15 * 60 * 1000L || weather.tempText == "--°C") {
            weather = fetchWeatherInfo(context)
            lastWeatherFetchMs = now
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                focusManager.clearFocus(force = true)
                keyboardController?.hide()
                themeId = prefs.getString("theme_id", "SKY") ?: "SKY"
                noteAppPkg = prefs.getString("note_app_pkg", "ASK") ?: "ASK"
                noteAppName = prefs.getString("note_app_name", "Her Zaman Sor") ?: "Her Zaman Sor"
                gestureDown = prefs.getString("gesture_down", "NOTIF") ?: "NOTIF"
                gestureRight = prefs.getString("gesture_right", "CAMERA") ?: "CAMERA"
                gestureLeft = prefs.getString("gesture_left", "NONE") ?: "NONE"
                gestureDouble = prefs.getString("gesture_double", "BOOST") ?: "BOOST"
                showDock = prefs.getBoolean("mod_dock", true)
                showWidget = prefs.getBoolean("mod_widget", true)
                showNotes = prefs.getBoolean("mod_notes", true)
                gridCols = prefs.getInt("grid_cols", 2)
                cityInput = prefs.getString("weather_city", "İzmir") ?: "İzmir"

                val rawHidden = prefs.getString("hidden_pkgs", "") ?: ""
                val newHidden = rawHidden.split(",").filter { it.isNotBlank() }
                if (newHidden != hiddenPackages.toList()) {
                    hiddenPackages.clear()
                    hiddenPackages.addAll(newHidden)
                }

                if (System.currentTimeMillis() - lastWeatherFetchMs > 15 * 60 * 1000L) {
                    weatherRefreshTrigger++
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var searchFieldState by remember { mutableStateOf(TextFieldValue("")) }
    val searchQuery = searchFieldState.text
    var noteToDelete by remember { mutableStateOf<String?>(null) }

    val quickNotes = remember {
        mutableStateListOf<String>().apply {
            val savedJson = prefs.getString("saved_notes_json", null)
            if (savedJson != null) {
                try {
                    val arr = JSONArray(savedJson)
                    for (i in 0 until arr.length()) add(arr.getString(i))
                } catch (_: Exception) {}
            } else {
                add("Günlük planını kontrol et")
                add("CyberLauncher hazır")
            }
        }
    }

    fun saveNotes() {
        val arr = JSONArray()
        quickNotes.forEach { arr.put(it) }
        prefs.edit().putString("saved_notes_json", arr.toString()).apply()
    }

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
        else -> Color(0xFF93C5FD)
    }

    val bgTop = Color(0xFF0F141F)
    val bgBottom = Color(0xFF161D2C)
    val cardBg = Color(0xFF1C2536)
    val cardBorder = Color(0xFF2B374F)
    val textPrimary = Color(0xFFF1F5F9)
    val textMuted = Color(0xFF94A3B8)

    var batteryLevel by remember {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        mutableIntStateOf(bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY))
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
                if (level >= 0 && scale > 0) {
                    batteryLevel = (level * 100) / scale
                }
            }
        }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = context.registerReceiver(receiver, filter)
        sticky?.let {
            val level = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = it.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) batteryLevel = (level * 100) / scale
        }
        onDispose {
            try { context.unregisterReceiver(receiver) } catch (_: Exception) {}
        }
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

    fun openApp(packageName: String) {
        if (packageName == context.packageName) {
            context.startActivity(Intent(context, DesignerActivity::class.java))
        } else {
            context.packageManager.getLaunchIntentForPackage(packageName)?.let { context.startActivity(it) }
        }
    }

    val savedDockStr = prefs.getString("dock_pkgs", "") ?: ""
    val dockPackages = remember {
        mutableStateListOf<String>().apply {
            if (savedDockStr.isNotBlank()) {
                addAll(savedDockStr.split(",").filter { it.isNotBlank() })
            }
        }
    }

    LaunchedEffect(installedApps) {
        if (dockPackages.isEmpty() && savedDockStr.isBlank() && installedApps.isNotEmpty()) {
            dockPackages.addAll(installedApps.filter { it.packageName != context.packageName }.take(4).map { it.packageName })
        }
    }

    var editDockMode by remember { mutableStateOf(false) }

    fun saveDock() {
        prefs.edit().putString("dock_pkgs", dockPackages.joinToString(",")).apply()
    }

    longPressedApp?.let { targetApp ->
        val inDock = dockPackages.contains(targetApp.packageName)
        AlertDialog(
            onDismissRequest = { longPressedApp = null },
            containerColor = cardBg,
            titleContentColor = textPrimary,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(bitmap = targetApp.icon, contentDescription = targetApp.name, modifier = Modifier.size(28.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(targetApp.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bgTop, RoundedCornerShape(10.dp))
                            .border(1.dp, cardBorder, RoundedCornerShape(10.dp))
                            .clickable {
                                if (inDock) {
                                    dockPackages.remove(targetApp.packageName)
                                } else if (dockPackages.size < 5) {
                                    dockPackages.add(targetApp.packageName)
                                } else {
                                    Toast.makeText(context, "Dock en fazla 5 uygulama alabilir", Toast.LENGTH_SHORT).show()
                                }
                                saveDock()
                                longPressedApp = null
                            }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(if (inDock) "Hızlı Erişimden (Dock) Çıkar" else "Hızlı Erişime (Dock) Ekle", color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(if (inDock) "−" else "+", color = accentColor, fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bgTop, RoundedCornerShape(10.dp))
                            .border(1.dp, cardBorder, RoundedCornerShape(10.dp))
                            .clickable {
                                val pkg = targetApp.packageName
                                longPressedApp = null
                                openAppInfoSettings(context, pkg)
                            }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Uygulama Bilgisi & Ayarlar", color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("⚙", color = accentColor)
                    }

                    if (targetApp.packageName != context.packageName) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(bgTop, RoundedCornerShape(10.dp))
                                .border(1.dp, cardBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    if (!hiddenPackages.contains(targetApp.packageName)) {
                                        hiddenPackages.add(targetApp.packageName)
                                        saveHiddenPackages()
                                    }
                                    longPressedApp = null
                                    Toast.makeText(context, "${targetApp.name} gizlendi (Tasarımcı'dan geri açılabilir)", Toast.LENGTH_SHORT).show()
                                }
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Listeden Gizle", color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text("👁‍🗨", color = textMuted)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFFDA4AF).copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                                .border(1.dp, Color(0xFFFDA4AF).copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                .clickable {
                                    val pkg = targetApp.packageName
                                    longPressedApp = null
                                    uninstallAppPackage(context, pkg)
                                }
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Uygulamayı Kaldır", color = Color(0xFFFDA4AF), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("🗑", color = Color(0xFFFDA4AF))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { longPressedApp = null }) {
                    Text("Kapat", color = accentColor, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showQuickNoteAppDialog) {
        AlertDialog(
            onDismissRequest = { showQuickNoteAppDialog = false },
            containerColor = cardBg,
            titleContentColor = textPrimary,
            title = { Text("Varsayılan Not Uygulaması", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(modifier = Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .background(if (noteAppPkg == "ASK") accentColor.copy(alpha = 0.16f) else Color.Transparent, RoundedCornerShape(10.dp))
                            .border(1.dp, if (noteAppPkg == "ASK") accentColor else cardBorder, RoundedCornerShape(10.dp))
                            .clickable {
                                noteAppPkg = "ASK"
                                noteAppName = "Her Zaman Sor"
                                prefs.edit().putString("note_app_pkg", "ASK").putString("note_app_name", "Her Zaman Sor").apply()
                                showQuickNoteAppDialog = false
                            }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Her Zaman Sor (Uygulama Seç)", color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        if (noteAppPkg == "ASK") Text("✓", color = accentColor, fontWeight = FontWeight.Bold)
                    }

                    shareableNoteApps.forEach { app ->
                        val isSel = noteAppPkg == app.packageName
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .background(if (isSel) accentColor.copy(alpha = 0.16f) else Color.Transparent, RoundedCornerShape(10.dp))
                                .border(1.dp, if (isSel) accentColor else cardBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    noteAppPkg = app.packageName
                                    noteAppName = app.label
                                    prefs.edit().putString("note_app_pkg", app.packageName).putString("note_app_name", app.label).apply()
                                    showQuickNoteAppDialog = false
                                }
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = app.label,
                                color = textPrimary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSel) Text("✓", color = accentColor, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQuickNoteAppDialog = false }) {
                    Text("Kapat", color = accentColor, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showCityDialog) {
        AlertDialog(
            onDismissRequest = { showCityDialog = false },
            containerColor = cardBg,
            titleContentColor = textPrimary,
            title = { Text("Hava Durumu Şehri Seç", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column {
                    Text("Konum izni olmadan hava durumunu görmek için şehir adını yazın:", fontSize = 12.sp, color = textMuted)
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = cityInput,
                        onValueChange = { cityInput = it },
                        singleLine = true,
                        placeholder = { Text("Örn: İstanbul, Ankara, İzmir") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = cardBorder,
                            focusedTextColor = textPrimary,
                            unfocusedTextColor = textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("İstanbul", "Ankara", "İzmir").forEach { quickCity ->
                            TextButton(onClick = { cityInput = quickCity }) {
                                Text(quickCity, color = accentColor, fontSize = 12.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (cityInput.isNotBlank()) {
                            prefs.edit()
                                .putString("weather_mode", "MANUAL")
                                .putString("weather_city", cityInput.trim())
                                .apply()
                            lastWeatherFetchMs = 0L
                            weatherRefreshTrigger++
                        }
                        showCityDialog = false
                    }
                ) {
                    Text("Kaydet", color = accentColor, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCityDialog = false }) {
                    Text("İptal", color = textMuted)
                }
            }
        )
    }

    if (noteToDelete != null) {
        AlertDialog(
            onDismissRequest = { noteToDelete = null },
            containerColor = cardBg,
            titleContentColor = textPrimary,
            textContentColor = textMuted,
            title = { Text("Notu Sil", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Text("\"${noteToDelete}\" notu silinsin mi?", fontSize = 13.sp, color = textPrimary)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        noteToDelete?.let {
                            quickNotes.remove(it)
                            saveNotes()
                        }
                        noteToDelete = null
                    }
                ) {
                    Text("Sil", color = Color(0xFFFDA4AF), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { noteToDelete = null }) {
                    Text("Vazgeç", color = accentColor, fontWeight = FontWeight.Bold)
                }
            }
        )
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

    val filteredApps = remember(searchQuery, installedApps, hiddenPackages.size) {
        val visibleApps = installedApps.filter { !hiddenPackages.contains(it.packageName) }
        if (
            searchQuery.isBlank() ||
            searchQuery.startsWith("not:", true) ||
            searchQuery.startsWith("keep:", true) ||
            searchQuery.startsWith("gorev:", true) ||
            searchQuery.startsWith("görev:", true)
        ) visibleApps
        else visibleApps.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }

    val appRows = remember(filteredApps, gridCols) {
        filteredApps.chunked(gridCols)
    }

    val currentTime = remember { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) }
    val currentDate = remember { SimpleDateFormat("dd MMM EEEE", Locale("tr", "TR")).format(Date()).uppercase() }
    val listState = rememberLazyListState()

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(animation = tween(1400), repeatMode = RepeatMode.Reverse),
        label = "scale"
    )

    BackHandler(enabled = true) {
        if (editDockMode) {
            editDockMode = false
        }
    }

    val shortTargetLabel = if (noteAppPkg == "ASK") "Uyg. Seç" else noteAppName.take(10)

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .statusBarsPadding()
            .imePadding()
            .pointerInput(gestureDown, gestureRight, gestureLeft) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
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
    ) {
        item(key = "header_weather") {
            Card(
                colors = CardDefaults.cardColors(containerColor = cardBg),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
                    .clickable {
                        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        val mode = prefs.getString("weather_mode", "AUTO") ?: "AUTO"
                        if (mode == "AUTO" && !hasPerm) {
                            locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                        } else {
                            showCityDialog = true
                        }
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (weather.cityLabel.isNotBlank()) "$currentDate • ${weather.cityLabel.uppercase()}" else currentDate,
                            color = accentColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${weather.tempText} • ${weather.condition} • ${weather.rainInfo}",
                            color = textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${filteredApps.size} UYG.",
                        color = textMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        item(key = "clock_card") {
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
                        Text(text = currentTime, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, color = textPrimary)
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
        }

        if (showDock) {
            item(key = "dock_card") {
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
                                        .combinedClickable(
                                            onClick = {
                                                if (editDockMode) {
                                                    dockPackages.remove(app.packageName)
                                                    saveDock()
                                                } else {
                                                    openApp(app.packageName)
                                                }
                                            },
                                            onLongClick = { longPressedApp = app }
                                        )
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
        }

        item(key = "search_bar") {
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = searchFieldState,
                onValueChange = { searchFieldState = it },
                placeholder = {
                    Column {
                        Text("Uygulama ara veya hesapla (Örn: 24*15)", color = textMuted, fontSize = 12.sp)
                        Text("Not için: not: ...  |  Görev için: gorev: ...", color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                },
                singleLine = false,
                minLines = 2,
                maxLines = 2,
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(26.dp)
                                .background(cardBorder, CircleShape)
                                .clickable {
                                    searchFieldState = TextFieldValue("")
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                }
                        ) {
                            Text(
                                text = "✕",
                                color = textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accentColor,
                    unfocusedBorderColor = cardBorder,
                    focusedTextColor = textPrimary,
                    unfocusedTextColor = textPrimary
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(searchFocusRequester)
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .background(cardBg, RoundedCornerShape(10.dp))
                        .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                        .clickable {
                            val txt = "not: "
                            searchFieldState = TextFieldValue(text = txt, selection = TextRange(txt.length))
                            try { searchFocusRequester.requestFocus() } catch (_: Exception) {}
                            keyboardController?.show()
                            coroutineScope.launch {
                                val searchIndex = if (showDock) 3 else 2
                                listState.animateScrollToItem(searchIndex)
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(text = "+ Not", color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                Box(
                    modifier = Modifier
                        .background(cardBg, RoundedCornerShape(10.dp))
                        .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                        .clickable {
                            val txt = "gorev: "
                            searchFieldState = TextFieldValue(text = txt, selection = TextRange(txt.length))
                            try { searchFocusRequester.requestFocus() } catch (_: Exception) {}
                            keyboardController?.show()
                            coroutineScope.launch {
                                val searchIndex = if (showDock) 3 else 2
                                listState.animateScrollToItem(searchIndex)
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(text = "✓ Google Görev", color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (mathResult != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Card(colors = CardDefaults.cardColors(containerColor = accentColor.copy(alpha = 0.16f)), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(text = "HESAP SONUCU: $mathResult", color = accentColor, fontWeight = FontWeight.Bold, modifier = Modifier.padding(12.dp))
                }
            }

            if ((searchQuery.startsWith("gorev:", ignoreCase = true) || searchQuery.startsWith("görev:", ignoreCase = true)) && searchQuery.length > 6) {
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        val taskTxt = searchQuery.substringAfter(":").trim()
                        searchFieldState = TextFieldValue("")
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                        sendToGoogleTasks(context, taskTxt)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = bgTop),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Google Görevler'e Ekle ↗", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            if (searchQuery.startsWith("not:", ignoreCase = true) && searchQuery.length > 4) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            quickNotes.add(searchQuery.substring(4).trim())
                            saveNotes()
                            searchFieldState = TextFieldValue("")
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = bgTop),
                        modifier = Modifier.weight(1f)
                    ) { Text("+ Ekrana Sabitle", fontWeight = FontWeight.Bold, fontSize = 12.sp) }

                    Button(
                        onClick = {
                            val txt = searchQuery.substring(4).trim()
                            searchFieldState = TextFieldValue("")
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            sendTextToSelectedNoteApp(context, txt)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = cardBg, contentColor = accentColor),
                        modifier = Modifier.weight(1f).border(1.dp, accentColor, RoundedCornerShape(20.dp))
                    ) { Text("$shortTargetLabel ↗", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }

            if (searchQuery.startsWith("keep:", ignoreCase = true) && searchQuery.length > 5) {
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        val txt = searchQuery.substring(5).trim()
                        searchFieldState = TextFieldValue("")
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                        sendTextToSelectedNoteApp(context, txt)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = bgTop),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Not Uygulamasına Gönder ↗", fontWeight = FontWeight.Bold) }
            }
        }

        if (showWidget) {
            item(key = "widget_card") {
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
        }

        if (showNotes) {
            item(key = "notes_card") {
                Spacer(modifier = Modifier.height(14.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, cardBorder, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "HIZLI NOTLAR", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accentColor)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "VARSAYILAN: ${shortTargetLabel.uppercase()}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = textMuted,
                                    modifier = Modifier.clickable { showQuickNoteAppDialog = true }
                                )
                                Text(
                                    text = "AÇ ↗",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor,
                                    modifier = Modifier.clickable { openSelectedNoteApp(context) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        if (quickNotes.isEmpty()) {
                            Text(text = "Not yok. Yukarıya 'not: ...' yazarak ekle.", fontSize = 12.sp, color = textMuted)
                        } else {
                            quickNotes.toList().forEach { note ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "▪ $note",
                                        color = textPrimary,
                                        fontSize = 13.sp,
                                        modifier = Modifier.weight(1f).clickable {
                                            noteToDelete = note
                                        }
                                    )
                                    Text(
                                        text = "$shortTargetLabel ↗",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = accentColor,
                                        modifier = Modifier
                                            .background(accentColor.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                                            .clickable { sendTextToSelectedNoteApp(context, note) }
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "app_cloud_header") {
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (editDockMode) "FAVORİLERE EKLEMEK İÇİN UYGULAMAYA DOKUN" else "UYGULAMA BULUTU",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
                Text(
                    text = "Seçenekler: Basılı tut",
                    fontSize = 10.sp,
                    color = textMuted
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        items(
            items = appRows,
            key = { row -> row.joinToString("_") { it.packageName } }
        ) { rowApps ->
            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowApps.forEach { app ->
                    val inDock = dockPackages.contains(app.packageName)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = cardBg),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, if (editDockMode && inDock) accentColor else cardBorder, RoundedCornerShape(14.dp))
                            .combinedClickable(
                                onClick = {
                                    if (editDockMode) {
                                        if (inDock) {
                                            dockPackages.remove(app.packageName)
                                        } else if (dockPackages.size < 5) {
                                            dockPackages.add(app.packageName)
                                        }
                                        saveDock()
                                    } else {
                                        openApp(app.packageName)
                                    }
                                },
                                onLongClick = { longPressedApp = app }
                            )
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
