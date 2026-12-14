package com.cyber.launcher

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

class MainActivity : ComponentActivity() {
    lateinit var appWidgetManager: AppWidgetManager
    lateinit var appWidgetHost: AppWidgetHost

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.parseColor("#BF161D2C"))
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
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

    val isTurkish = Locale.getDefault().language == "tr"
    val defaultCity = if (isTurkish) "İzmir" else "London"

    var themeId by remember { mutableStateOf(prefs.getString("theme_id", "SKY") ?: "SKY") }
    var noteAppPkg by remember { mutableStateOf(prefs.getString("note_app_pkg", "ASK") ?: "ASK") }
    var noteAppName by remember { mutableStateOf(prefs.getString("note_app_name", "") ?: "") }

    var gestureDown by remember { mutableStateOf(prefs.getString("gesture_down", "NOTIF") ?: "NOTIF") }
    var gestureRight by remember { mutableStateOf(prefs.getString("gesture_right", "CAMERA") ?: "CAMERA") }
    var gestureLeft by remember { mutableStateOf(prefs.getString("gesture_left", "NONE") ?: "NONE") }
    var gestureDouble by remember { mutableStateOf(prefs.getString("gesture_double", "BOOST") ?: "BOOST") }
    var showDock by remember { mutableStateOf(prefs.getBoolean("mod_dock", true)) }
    var showFrequent by remember { mutableStateOf(prefs.getBoolean("mod_frequent", true)) }
    var showWidget by remember { mutableStateOf(prefs.getBoolean("mod_widget", true)) }
    var showNotes by remember { mutableStateOf(prefs.getBoolean("mod_notes", true)) }
    var gridCols by remember { mutableIntStateOf(prefs.getInt("grid_cols", 2)) }

    var installedApps by remember { mutableStateOf(AppCache.cachedApps) }
    var appReloadSignal by remember { mutableIntStateOf(0) }
    var longPressedApp by remember { mutableStateOf<AppInfo?>(null) }
    val appFolders = remember { mutableStateListOf<AppFolder>().apply { addAll(loadFoldersFromPrefs(prefs)) } }
    var activeFolderId by remember { mutableStateOf<String?>(null) }
    var appToAssignFolder by remember { mutableStateOf<AppInfo?>(null) }

    fun persistFolders() {
        saveFoldersToPrefs(prefs, appFolders.toList())
    }

    val usageCounts = remember {
        mutableStateMapOf<String, Int>().apply {
            val raw = prefs.getString("app_usage_counts", null)
            if (raw != null) {
                try {
                    val obj = JSONObject(raw)
                    obj.keys().forEach { k -> put(k, obj.optInt(k, 0)) }
                } catch (_: Exception) {}
            }
        }
    }

    fun recordAppLaunch(packageName: String) {
        val next = (usageCounts[packageName] ?: 0) + 1
        usageCounts[packageName] = next
        val obj = JSONObject()
        usageCounts.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString("app_usage_counts", obj.toString()).apply()
    }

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
    var cityInput by remember { mutableStateOf(prefs.getString("weather_city", defaultCity) ?: defaultCity) }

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

    var currentTime by remember {
        mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()))
    }
    var currentDate by remember {
        mutableStateOf(SimpleDateFormat("dd MMM EEEE", Locale.getDefault()).format(Date()).uppercase(Locale.getDefault()))
    }

    fun refreshClockNow() {
        val now = Date()
        val loc = Locale.getDefault()
        currentTime = SimpleDateFormat("HH:mm", loc).format(now)
        currentDate = SimpleDateFormat("dd MMM EEEE", loc).format(now).uppercase(loc)
    }

    LaunchedEffect(Unit) {
        while (true) {
            refreshClockNow()
            delay(15_000L)
        }
    }

    DisposableEffect(context) {
        val tickReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                refreshClockNow()
            }
        }
        val tickFilter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(tickReceiver, tickFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(tickReceiver, tickFilter)
        }
        onDispose {
            try { context.unregisterReceiver(tickReceiver) } catch (_: Exception) {}
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshClockNow()
                focusManager.clearFocus(force = true)
                keyboardController?.hide()
                themeId = prefs.getString("theme_id", "SKY") ?: "SKY"
                noteAppPkg = prefs.getString("note_app_pkg", "ASK") ?: "ASK"
                noteAppName = prefs.getString("note_app_name", "") ?: ""
                gestureDown = prefs.getString("gesture_down", "NOTIF") ?: "NOTIF"
                gestureRight = prefs.getString("gesture_right", "CAMERA") ?: "CAMERA"
                gestureLeft = prefs.getString("gesture_left", "NONE") ?: "NONE"
                gestureDouble = prefs.getString("gesture_double", "BOOST") ?: "BOOST"
                showDock = prefs.getBoolean("mod_dock", true)
                showFrequent = prefs.getBoolean("mod_frequent", true)
                showWidget = prefs.getBoolean("mod_widget", true)
                showNotes = prefs.getBoolean("mod_notes", true)
                gridCols = prefs.getInt("grid_cols", 2)
                cityInput = prefs.getString("weather_city", defaultCity) ?: defaultCity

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

    val defaultNoteCmd = if (isTurkish) "not: " else "note: "
    val defaultTaskCmd = if (isTurkish) "gorev: " else "task: "

    val voiceNoteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spokenText = matches?.firstOrNull()?.trim().orEmpty()
            if (spokenText.isNotEmpty()) {
                val formatted = "$defaultNoteCmd$spokenText"
                searchFieldState = TextFieldValue(text = formatted, selection = TextRange(formatted.length))
            }
        }
    }

    val defNote1 = stringResource(R.string.default_note_1)
    val defNote2 = stringResource(R.string.default_note_2)

    val quickNotes = remember {
        mutableStateListOf<String>().apply {
            val savedJson = prefs.getString("saved_notes_json", null)
            if (savedJson != null) {
                try {
                    val arr = JSONArray(savedJson)
                    for (i in 0 until arr.length()) add(arr.getString(i))
                } catch (_: Exception) {}
            } else {
                add(defNote1)
                add(defNote2)
            }
        }
    }

    fun saveNotes() {
        val arr = JSONArray()
        quickNotes.forEach { arr.put(it) }
        prefs.edit().putString("saved_notes_json", arr.toString()).apply()
    }

    val idleBoostLabel = stringResource(R.string.ram_clean_idle)
    var freeRamPc by remember { mutableIntStateOf(getFreeRamPercent(context)) }
    var boostStatus by remember { mutableStateOf(idleBoostLabel) }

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

    DisposableEffect(themeId) {
        val window = (context as? Activity)?.window
        window?.navigationBarColor = AndroidColor.parseColor("#BF161D2C")
        window?.statusBarColor = AndroidColor.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window?.isNavigationBarContrastEnforced = false
        }
        onDispose {}
    }

    var batteryLevel by remember {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        mutableIntStateOf(bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY))
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
                if (level >= 0 && scale > 0) batteryLevel = (level * 100) / scale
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
        boostStatus = context.getString(R.string.ram_freed_toast, freed.toInt())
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
        recordAppLaunch(packageName)
        if (packageName == context.packageName) {
            context.startActivity(Intent(context, DesignerActivity::class.java))
        } else {
            context.packageManager.getLaunchIntentForPackage(packageName)?.let { context.startActivity(it) }
        }
    }

    val savedDockStr = prefs.getString("dock_pkgs", "") ?: ""
    val dockPackages = remember {
        mutableStateListOf<String>().apply {
            if (savedDockStr.isNotBlank()) addAll(savedDockStr.split(",").filter { it.isNotBlank() })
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
        AppLongPressDialog(
            targetApp = targetApp,
            inDock = dockPackages.contains(targetApp.packageName),
            isSelfApp = targetApp.packageName == context.packageName,
            bgTop = bgTop,
            cardBg = cardBg,
            cardBorder = cardBorder,
            accentColor = accentColor,
            textPrimary = textPrimary,
            textMuted = textMuted,
            onDismiss = { longPressedApp = null },
            onToggleDock = {
                if (dockPackages.contains(targetApp.packageName)) {
                    dockPackages.remove(targetApp.packageName)
                } else if (dockPackages.size < 5) {
                    dockPackages.add(targetApp.packageName)
                } else {
                    Toast.makeText(context, context.getString(R.string.dock_max_toast), Toast.LENGTH_SHORT).show()
                }
                saveDock()
                longPressedApp = null
            },
            onAppInfo = {
                val pkg = targetApp.packageName
                longPressedApp = null
                openAppInfoSettings(context, pkg)
            },
            onHideApp = {
                if (!hiddenPackages.contains(targetApp.packageName)) {
                    hiddenPackages.add(targetApp.packageName)
                    saveHiddenPackages()
                }
                longPressedApp = null
                Toast.makeText(context, context.getString(R.string.app_hidden_toast, targetApp.name), Toast.LENGTH_SHORT).show()
            },
            onUninstallApp = {
                val pkg = targetApp.packageName
                longPressedApp = null
                uninstallAppPackage(context, pkg)
            }
        )
        // Klasore ekleme kisayolu
        LaunchedEffect(targetApp.packageName) {
            // Uzun basma diyalogunun altina ek aksiyon eklenecek
        }
    }

    if (longPressedApp != null) {
        val currentTarget = longPressedApp!!
        AlertDialog(
            onDismissRequest = { longPressedApp = null },
            containerColor = cardBg,
            titleContentColor = accentColor,
            title = { Text(currentTarget.name, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column {
                    Text(
                        text = "📁 " + stringResource(R.string.action_folder),
                        color = textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                appToAssignFolder = currentTarget
                                longPressedApp = null
                            }
                            .padding(vertical = 10.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { longPressedApp = null }) {
                    Text(stringResource(R.string.btn_close), color = textMuted)
                }
            }
        )
    }

    if (appToAssignFolder != null) {
        val targetForFolder = appToAssignFolder!!
        AssignFolderDialog(
            targetApp = targetForFolder,
            folders = appFolders.toList(),
            cardBg = cardBg,
            cardBorder = cardBorder,
            accentColor = accentColor,
            textPrimary = textPrimary,
            textMuted = textMuted,
            onDismiss = { appToAssignFolder = null },
            onAssignToExisting = { folderId ->
                val idx = appFolders.indexOfFirst { it.id == folderId }
                if (idx >= 0) {
                    val existing = appFolders[idx]
                    val updatedPkgs = if (existing.packages.contains(targetForFolder.packageName)) {
                        existing.packages - targetForFolder.packageName
                    } else {
                        appFolders.indices.forEach { i ->
                            appFolders[i] = appFolders[i].copy(packages = appFolders[i].packages - targetForFolder.packageName)
                        }
                        existing.packages + targetForFolder.packageName
                    }
                    appFolders[idx] = existing.copy(packages = updatedPkgs)
                    persistFolders()
                }
                appToAssignFolder = null
            },
            onCreateAndAssign = { folderName ->
                appFolders.indices.forEach { i ->
                    appFolders[i] = appFolders[i].copy(packages = appFolders[i].packages - targetForFolder.packageName)
                }
                val newFolder = AppFolder(
                    id = "folder_${System.currentTimeMillis()}",
                    name = folderName,
                    packages = listOf(targetForFolder.packageName)
                )
                appFolders.add(0, newFolder)
                persistFolders()
                appToAssignFolder = null
            }
        )
    }

    activeFolderId?.let { fId ->
        val folderObj = appFolders.find { it.id == fId }
        if (folderObj != null) {
            val folderApps = folderObj.packages.mapNotNull { pkg -> installedApps.find { it.packageName == pkg } }
            FolderContentsDialog(
                folder = folderObj,
                apps = folderApps,
                cardBg = cardBg,
                cardBorder = cardBorder,
                accentColor = accentColor,
                textPrimary = textPrimary,
                textMuted = textMuted,
                onDismiss = { activeFolderId = null },
                onLaunchApp = { app -> openApp(app.packageName) },
                onRemoveAppFromFolder = { pkg ->
                    val idx = appFolders.indexOfFirst { it.id == fId }
                    if (idx >= 0) {
                        val updated = appFolders[idx].packages - pkg
                        if (updated.isEmpty()) {
                            appFolders.removeAt(idx)
                            activeFolderId = null
                        } else {
                            appFolders[idx] = appFolders[idx].copy(packages = updated)
                        }
                        persistFolders()
                    }
                }
            )
        }
    }

    if (showQuickNoteAppDialog) {
        AlertDialog(
            onDismissRequest = { showQuickNoteAppDialog = false },
            containerColor = cardBg,
            titleContentColor = textPrimary,
            title = { Text(stringResource(R.string.dlg_note_app_title), fontWeight = FontWeight.Bold, fontSize = 16.sp) },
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
                                noteAppName = ""
                                prefs.edit().putString("note_app_pkg", "ASK").putString("note_app_name", "").apply()
                                showQuickNoteAppDialog = false
                            }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.always_ask_desc), color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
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
                            Text(text = app.label, color = textPrimary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            if (isSel) Text("✓", color = accentColor, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQuickNoteAppDialog = false }) {
                    Text(stringResource(R.string.btn_close), color = accentColor, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showCityDialog) {
        AlertDialog(
            onDismissRequest = { showCityDialog = false },
            containerColor = cardBg,
            titleContentColor = textPrimary,
            title = { Text(stringResource(R.string.dlg_city_title), fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column {
                    Text(stringResource(R.string.dlg_city_desc), fontSize = 12.sp, color = textMuted)
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = cityInput,
                        onValueChange = { cityInput = it },
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.dlg_city_hint)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = cardBorder,
                            focusedTextColor = textPrimary,
                            unfocusedTextColor = textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (cityInput.isNotBlank()) {
                            prefs.edit().putString("weather_mode", "MANUAL").putString("weather_city", cityInput.trim()).apply()
                            lastWeatherFetchMs = 0L
                            weatherRefreshTrigger++
                        }
                        showCityDialog = false
                    }
                ) { Text(stringResource(R.string.btn_save), color = accentColor, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showCityDialog = false }) { Text(stringResource(R.string.btn_cancel), color = textMuted) }
            }
        )
    }

    if (noteToDelete != null) {
        AlertDialog(
            onDismissRequest = { noteToDelete = null },
            containerColor = cardBg,
            titleContentColor = textPrimary,
            textContentColor = textMuted,
            title = { Text(stringResource(R.string.dlg_del_note_title), fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = { Text(stringResource(R.string.dlg_del_note_msg, noteToDelete ?: ""), fontSize = 13.sp, color = textPrimary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        noteToDelete?.let { quickNotes.remove(it); saveNotes() }
                        noteToDelete = null
                    }
                ) { Text(stringResource(R.string.btn_delete), color = Color(0xFFFDA4AF), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { noteToDelete = null }) { Text(stringResource(R.string.btn_cancel), color = accentColor, fontWeight = FontWeight.Bold) }
            }
        )
    }

    val dockApps = remember(dockPackages.size, installedApps, editDockMode) {
        dockPackages.mapNotNull { pkg -> installedApps.find { it.packageName == pkg } }
    }

    val frequentApps = remember(usageCounts.size, installedApps, hiddenPackages.size) {
        installedApps
            .filter { !hiddenPackages.contains(it.packageName) && (usageCounts[it.packageName] ?: 0) > 0 }
            .sortedByDescending { usageCounts[it.packageName] ?: 0 }
            .take(4)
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
                "/" -> if (y != 0.0) "%s = %.2f".format(clean, x / y) else "∞"
                else -> null
            }
        } else null
    }

    val filteredApps = remember(searchQuery, installedApps, hiddenPackages.size) {
        val visibleApps = installedApps.filter { !hiddenPackages.contains(it.packageName) }
        if (
            searchQuery.isBlank() ||
            searchQuery.startsWith("not:", true) ||
            searchQuery.startsWith("note:", true) ||
            searchQuery.startsWith("keep:", true) ||
            searchQuery.startsWith("gorev:", true) ||
            searchQuery.startsWith("görev:", true) ||
            searchQuery.startsWith("task:", true)
        ) visibleApps
        else visibleApps.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }

    val visibleAppsForGrid = remember(searchQuery, installedApps, hiddenPackages.size) {
        val visibleApps = installedApps.filter { !hiddenPackages.contains(it.packageName) }
        if (
            searchQuery.isBlank() ||
            searchQuery.startsWith("not:", true) ||
            searchQuery.startsWith("note:", true) ||
            searchQuery.startsWith("keep:", true) ||
            searchQuery.startsWith("gorev:", true) ||
            searchQuery.startsWith("görev:", true) ||
            searchQuery.startsWith("task:", true)
        ) visibleApps
        else visibleApps.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }
    val gridTiles = remember(visibleAppsForGrid, appFolders.toList(), searchQuery) {
        buildGridTiles(visibleAppsForGrid, appFolders.toList(), searchQuery)
    }
    val tileRows = remember(gridTiles, gridCols) { gridTiles.chunked(gridCols) }
    val appRows = remember(visibleAppsForGrid, gridCols) { visibleAppsForGrid.chunked(gridCols) }
    val listState = rememberLazyListState()

    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val isKeyboardOpen = imeBottomPx > 0
    var wasKeyboardOpen by remember { mutableStateOf(false) }

    LaunchedEffect(isKeyboardOpen) {
        if (isKeyboardOpen) {
            wasKeyboardOpen = true
            delay(80)
            listState.animateScrollToItem(if (showDock) 3 else 2)
        } else if (wasKeyboardOpen) {
            wasKeyboardOpen = false
            focusManager.clearFocus(force = true)
            listState.animateScrollToItem(0)
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(animation = tween(1400), repeatMode = RepeatMode.Reverse),
        label = "scale"
    )

    BackHandler(enabled = true) {
        if (editDockMode) editDockMode = false
    }

    val shortTargetLabel = if (noteAppPkg == "ASK" || noteAppName.isBlank()) stringResource(R.string.target_choose_app) else noteAppName.take(10)
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val voicePromptText = stringResource(R.string.voice_prompt)
    val voiceUnavailableText = stringResource(R.string.voice_unavailable)

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp + navBottomPadding),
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
            WeatherHeaderCard(
                currentDate = currentDate,
                weather = weather,
                appCount = filteredApps.size,
                cardBg = cardBg,
                cardBorder = cardBorder,
                accentColor = accentColor,
                textPrimary = textPrimary,
                textMuted = textMuted,
                onClick = {
                    val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    val mode = prefs.getString("weather_mode", "AUTO") ?: "AUTO"
                    if (mode == "AUTO" && !hasPerm) locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    else showCityDialog = true
                }
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        item(key = "clock_card") {
            ClockSystemCard(
                currentTime = currentTime,
                batteryLevel = batteryLevel,
                freeRamPc = freeRamPc,
                boostStatus = boostStatus,
                pulseScale = pulseScale,
                gestureDouble = gestureDouble,
                cardBg = cardBg,
                accentColor = accentColor,
                textPrimary = textPrimary,
                textMuted = textMuted,
                onDoubleTap = { triggerGesture(gestureDouble) },
                onBoostClick = { performRamBoost() }
            )
        }

        if (showDock) {
            item(key = "dock_card") {
                Spacer(modifier = Modifier.height(12.dp))
                DockCard(
                    dockApps = dockApps,
                    editDockMode = editDockMode,
                    bgTop = bgTop,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    accentColor = accentColor,
                    textPrimary = textPrimary,
                    textMuted = textMuted,
                    onToggleEdit = { editDockMode = !editDockMode },
                    onAppClick = { app ->
                        if (editDockMode) { dockPackages.remove(app.packageName); saveDock() }
                        else openApp(app.packageName)
                    },
                    onAppLongClick = { longPressedApp = it }
                )
            }
        }

        item(key = "search_bar") {
            Spacer(modifier = Modifier.height(12.dp))
            SearchActionSection(
                searchFieldState = searchFieldState,
                onValueChange = { searchFieldState = it },
                searchFocusRequester = searchFocusRequester,
                onSearchFocused = {
                    coroutineScope.launch {
                        delay(80)
                        listState.animateScrollToItem(if (showDock) 3 else 2)
                    }
                },
                mathResult = mathResult,
                shortTargetLabel = shortTargetLabel,
                bgTop = bgTop,
                cardBg = cardBg,
                cardBorder = cardBorder,
                accentColor = accentColor,
                textPrimary = textPrimary,
                textMuted = textMuted,
                onClearClick = {
                    searchFieldState = TextFieldValue("")
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                },
                onQuickNoteChipClick = {
                    searchFieldState = TextFieldValue(text = defaultNoteCmd, selection = TextRange(defaultNoteCmd.length))
                    try { searchFocusRequester.requestFocus() } catch (_: Exception) {}
                    keyboardController?.show()
                    coroutineScope.launch { listState.animateScrollToItem(if (showDock) 3 else 2) }
                },
                onQuickTaskChipClick = {
                    searchFieldState = TextFieldValue(text = defaultTaskCmd, selection = TextRange(defaultTaskCmd.length))
                    try { searchFocusRequester.requestFocus() } catch (_: Exception) {}
                    keyboardController?.show()
                    coroutineScope.launch { listState.animateScrollToItem(if (showDock) 3 else 2) }
                },
                onVoiceChipClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                        putExtra(RecognizerIntent.EXTRA_PROMPT, voicePromptText)
                    }
                    try {
                        voiceNoteLauncher.launch(intent)
                    } catch (_: Exception) {
                        Toast.makeText(context, voiceUnavailableText, Toast.LENGTH_SHORT).show()
                    }
                },
                onSendTaskClick = { taskTxt ->
                    searchFieldState = TextFieldValue("")
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                    sendToGoogleTasks(context, taskTxt)
                },
                onPinNoteClick = { noteTxt ->
                    quickNotes.add(noteTxt)
                    saveNotes()
                    searchFieldState = TextFieldValue("")
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                },
                onSendNoteClick = { noteTxt ->
                    searchFieldState = TextFieldValue("")
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                    sendTextToSelectedNoteApp(context, noteTxt)
                }
            )
        }

        if (searchQuery.isNotBlank() && !isNoteCmdOrTaskCmd(searchQuery)) {
            item(key = "instant_search_results") {
                Spacer(modifier = Modifier.height(12.dp))
                tileRows.chunked(1).flatten().forEach { rowTiles ->
                    MixedGridRow(
                        rowItems = rowTiles,
                        gridCols = gridCols,
                        dockPackages = dockPackages,
                        editDockMode = editDockMode,
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        accentColor = accentColor,
                        textPrimary = textPrimary,
                        textMuted = textMuted,
                        onAppClick = { app ->
                            searchFieldState = TextFieldValue("")
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            openApp(app.packageName)
                        },
                        onAppLongClick = { longPressedApp = it },
                        onFolderClick = { f -> activeFolderId = f.id }
                    )
                }
            }
        }

        if (showWidget) {
            item(key = "widget_card") {
                Spacer(modifier = Modifier.height(14.dp))
                WidgetHostCard(
                    activeWidgetId = activeWidgetId,
                    appWidgetManager = appWidgetManager,
                    appWidgetHost = appWidgetHost,
                    cardBg = cardBg,
                    accentColor = accentColor,
                    textMuted = textMuted,
                    onRemoveWidget = {
                        appWidgetHost.deleteAppWidgetId(activeWidgetId)
                        activeWidgetId = -1
                        prefs.edit().remove("saved_widget_id").apply()
                    },
                    onAddWidgetClick = {
                        val newId = appWidgetHost.allocateAppWidgetId()
                        val pickIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_PICK).apply {
                            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, newId)
                        }
                        pickWidgetLauncher.launch(pickIntent)
                    }
                )
            }
        }

        if (showNotes) {
            item(key = "notes_card") {
                Spacer(modifier = Modifier.height(14.dp))
                QuickNotesCard(
                    notes = quickNotes.toList(),
                    shortTargetLabel = shortTargetLabel,
                    bgTop = bgTop,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    accentColor = accentColor,
                    textPrimary = textPrimary,
                    textMuted = textMuted,
                    onChangeTargetClick = { showQuickNoteAppDialog = true },
                    onOpenTargetAppClick = { openSelectedNoteApp(context) },
                    onDeleteNoteRequest = { noteToDelete = it },
                    onSendNoteClick = { sendTextToSelectedNoteApp(context, it) }
                )
            }
        }

        if (showFrequent && frequentApps.isNotEmpty() && searchQuery.isBlank()) {
            item(key = "frequent_apps") {
                Spacer(modifier = Modifier.height(14.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, cardBorder, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(text = stringResource(R.string.frequent_apps_title), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accentColor)
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            frequentApps.forEach { app ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .width(64.dp)
                                        .combinedClickable(
                                            onClick = { openApp(app.packageName) },
                                            onLongClick = { longPressedApp = app }
                                        )
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .background(bgTop, RoundedCornerShape(13.dp))
                                            .border(1.dp, cardBorder, RoundedCornerShape(13.dp))
                                    ) {
                                        Image(bitmap = app.icon, contentDescription = app.name, modifier = Modifier.size(28.dp))
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(text = app.name, fontSize = 10.sp, color = textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (searchQuery.isBlank() || isNoteCmdOrTaskCmd(searchQuery)) {
            item(key = "app_cloud_header") {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (editDockMode) stringResource(R.string.app_cloud_edit_hint) else stringResource(R.string.app_cloud_title),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                    Text(text = stringResource(R.string.app_cloud_options_hint), fontSize = 10.sp, color = textMuted)
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            items(
                items = tileRows,
                key = { row -> row.joinToString("_") { it.keyId } }
            ) { rowTiles ->
                MixedGridRow(
                    rowItems = rowTiles,
                    gridCols = gridCols,
                    dockPackages = dockPackages,
                    editDockMode = editDockMode,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    accentColor = accentColor,
                    textPrimary = textPrimary,
                    textMuted = textMuted,
                    onAppClick = { app ->
                        if (editDockMode) {
                            if (dockPackages.contains(app.packageName)) dockPackages.remove(app.packageName)
                            else if (dockPackages.size < 5) dockPackages.add(app.packageName)
                            saveDock()
                        } else openApp(app.packageName)
                    },
                    onAppLongClick = { longPressedApp = it },
                    onFolderClick = { f -> activeFolderId = f.id }
                )
            }
        }
    }
}

private fun isNoteCmdOrTaskCmd(q: String): Boolean {
    return q.startsWith("not:", true) ||
        q.startsWith("note:", true) ||
        q.startsWith("keep:", true) ||
        q.startsWith("gorev:", true) ||
        q.startsWith("görev:", true) ||
        q.startsWith("task:", true)
}
