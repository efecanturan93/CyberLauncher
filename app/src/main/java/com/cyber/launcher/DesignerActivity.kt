package com.cyber.launcher

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun isDefaultLauncher(context: Context): Boolean {
    val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME) }
    val resolveInfo = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
    return resolveInfo?.activityInfo?.packageName == context.packageName
}

data class NoteTargetApp(val label: String, val packageName: String)

fun getAvailableNoteApps(context: Context): List<NoteTargetApp> {
    val pm = context.packageManager
    val shareIntent = Intent(Intent.ACTION_SEND).apply { type = "text/plain" }
    return pm.queryIntentActivities(shareIntent, 0)
        .map {
            NoteTargetApp(
                label = it.loadLabel(pm).toString(),
                packageName = it.activityInfo.packageName
            )
        }
        .filter { it.packageName != context.packageName }
        .distinctBy { it.packageName }
        .sortedWith(
            compareByDescending<NoteTargetApp> {
                val lower = "${it.label} ${it.packageName}".lowercase()
                lower.contains("keep") || lower.contains("note") || lower.contains("not") || lower.contains("notion") || lower.contains("memo")
            }.thenBy { it.label.lowercase() }
        )
}

class DesignerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                DesignerStudioScreen(onApplyAndGoHome = {
                    val homeIntent = Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    startActivity(homeIntent)
                    finish()
                })
            }
        }
    }
}

@Composable
fun DesignerStudioScreen(onApplyAndGoHome: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("cyber_prefs", Context.MODE_PRIVATE) }

    var isDefault by remember { mutableStateOf(isDefaultLauncher(context)) }
    var promptShownThisSession by remember { mutableStateOf(false) }

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        isDefault = isDefaultLauncher(context)
    }

    fun requestDefaultLauncher() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME) && !roleManager.isRoleHeld(RoleManager.ROLE_HOME)) {
                roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME))
                return
            }
        }
        context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
    }

    LaunchedEffect(Unit) {
        if (!isDefault && !promptShownThisSession) {
            promptShownThisSession = true
            requestDefaultLauncher()
        }
    }

    var selectedTheme by remember { mutableStateOf(prefs.getString("theme_id", "SKY") ?: "SKY") }
    var weatherMode by remember { mutableStateOf(prefs.getString("weather_mode", "AUTO") ?: "AUTO") }
    var customCity by remember { mutableStateOf(prefs.getString("weather_city", "İzmir") ?: "İzmir") }

    var noteAppPkg by remember { mutableStateOf(prefs.getString("note_app_pkg", "ASK") ?: "ASK") }
    var noteAppName by remember { mutableStateOf(prefs.getString("note_app_name", "Her Zaman Sor") ?: "Her Zaman Sor") }
    var showNoteAppPicker by remember { mutableStateOf(false) }
    val shareableApps = remember { getAvailableNoteApps(context) }

    var swipeDownAction by remember { mutableStateOf(prefs.getString("gesture_down", "NOTIF") ?: "NOTIF") }
    var swipeRightAction by remember { mutableStateOf(prefs.getString("gesture_right", "CAMERA") ?: "CAMERA") }
    var swipeLeftAction by remember { mutableStateOf(prefs.getString("gesture_left", "NONE") ?: "NONE") }
    var doubleTapAction by remember { mutableStateOf(prefs.getString("gesture_double", "LOCK") ?: "LOCK") }

    var showDock by remember { mutableStateOf(prefs.getBoolean("mod_dock", true)) }
    var showWidget by remember { mutableStateOf(prefs.getBoolean("mod_widget", true)) }
    var showNotes by remember { mutableStateOf(prefs.getBoolean("mod_notes", true)) }
    var gridColumns by remember { mutableIntStateOf(prefs.getInt("grid_cols", 2)) }

    var hiddenCount by remember {
        val raw = prefs.getString("hidden_pkgs", "") ?: ""
        mutableIntStateOf(raw.split(",").count { it.isNotBlank() })
    }

    fun savePref(block: android.content.SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
    }

    val previewAccent = when (selectedTheme) {
        "MINT" -> Color(0xFF86EFAC)
        "LAVENDER" -> Color(0xFFD8B4FE)
        "PEACH" -> Color(0xFFFDBA74)
        else -> Color(0xFF93C5FD)
    }

    val bgTop = Color(0xFF0F141F)
    val bgBottom = Color(0xFF161D2C)
    val cardBg = Color(0xFF1C2536)
    val cardBorder = Color(0xFF2B374F)

    if (showNoteAppPicker) {
        AlertDialog(
            onDismissRequest = { showNoteAppPicker = false },
            containerColor = cardBg,
            titleContentColor = Color(0xFFF1F5F9),
            title = { Text("Varsayılan Not Uygulaması Seç", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .background(if (noteAppPkg == "ASK") previewAccent.copy(alpha = 0.16f) else Color.Transparent, RoundedCornerShape(10.dp))
                            .border(1.dp, if (noteAppPkg == "ASK") previewAccent else cardBorder, RoundedCornerShape(10.dp))
                            .clickable {
                                noteAppPkg = "ASK"
                                noteAppName = "Her Zaman Sor"
                                savePref {
                                    putString("note_app_pkg", "ASK")
                                    putString("note_app_name", "Her Zaman Sor")
                                }
                                showNoteAppPicker = false
                            }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Her Zaman Sor (Uygulama Listesi)", color = Color(0xFFF1F5F9), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        if (noteAppPkg == "ASK") Text("✓", color = previewAccent, fontWeight = FontWeight.Bold)
                    }

                    shareableApps.forEach { app ->
                        val isSel = noteAppPkg == app.packageName
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .background(if (isSel) previewAccent.copy(alpha = 0.16f) else Color.Transparent, RoundedCornerShape(10.dp))
                                .border(1.dp, if (isSel) previewAccent else cardBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    noteAppPkg = app.packageName
                                    noteAppName = app.label
                                    savePref {
                                        putString("note_app_pkg", app.packageName)
                                        putString("note_app_name", app.label)
                                    }
                                    showNoteAppPicker = false
                                }
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = app.label,
                                color = Color(0xFFF1F5F9),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSel) Text("✓", color = previewAccent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNoteAppPicker = false }) {
                    Text("Kapat", color = previewAccent, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(text = "CYBERLAUNCHER", fontSize = 11.sp, color = previewAccent, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                Text(text = "Tasarımcı & Kontrol Merkezi", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFF1F5F9))
            }
            Button(
                onClick = onApplyAndGoHome,
                colors = ButtonDefaults.buttonColors(containerColor = previewAccent, contentColor = Color(0xFF0F172A)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Ana Ekrana Dön", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (!isDefault) {
            Spacer(modifier = Modifier.height(12.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = previewAccent.copy(alpha = 0.16f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, previewAccent, RoundedCornerShape(14.dp))
                    .clickable { requestDefaultLauncher() }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Varsayılan Ana Ekran Olarak Ayarla", color = previewAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(text = "Home tuşuna bastığında CyberLauncher açılsın.", color = Color(0xFFF1F5F9), fontSize = 11.sp)
                    }
                    Text(text = "AYARLA >", color = previewAccent, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 1. PASTEL TEMA & RENK PALETİ
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, cardBorder, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(text = "1. PASTEL TEMA & RENK PALETİ", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = previewAccent)
                Spacer(modifier = Modifier.height(10.dp))

                val themes = listOf(
                    Triple("SKY", "Pastel Gökyüzü (Buz Mavisi)", Color(0xFF93C5FD)),
                    Triple("MINT", "Pastel Nane & Adaçayı", Color(0xFF86EFAC)),
                    Triple("LAVENDER", "Pastel Lavanta (Yumuşak Mor)", Color(0xFFD8B4FE)),
                    Triple("PEACH", "Pastel Şeftali & Kum", Color(0xFFFDBA74))
                )

                themes.forEach { (id, label, color) ->
                    val isSelected = selectedTheme == id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .background(if (isSelected) color.copy(alpha = 0.14f) else Color.Transparent, RoundedCornerShape(10.dp))
                            .border(1.dp, if (isSelected) color else cardBorder, RoundedCornerShape(10.dp))
                            .clickable {
                                selectedTheme = id
                                savePref { putString("theme_id", id) }
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(14.dp).background(color, CircleShape))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(text = label, color = Color(0xFFF1F5F9), fontSize = 13.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                        }
                        if (isSelected) Text(text = "AKTİF ✓", color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 2. HAVA DURUMU & ŞEHİR SEÇİMİ
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, cardBorder, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(text = "2. HAVA DURUMU KONUMU", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = previewAccent)
                Spacer(modifier = Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("AUTO" to "Otomatik (GPS)", "MANUAL" to "Sabit Şehir Seç").forEach { (key, label) ->
                        val isSel = weatherMode == key
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(if (isSel) previewAccent.copy(alpha = 0.2f) else Color.Transparent, RoundedCornerShape(10.dp))
                                .border(1.dp, if (isSel) previewAccent else Color(0xFF475569), RoundedCornerShape(10.dp))
                                .clickable {
                                    weatherMode = key
                                    savePref { putString("weather_mode", key) }
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = label, color = if (isSel) previewAccent else Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (weatherMode == "MANUAL") {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = customCity,
                        onValueChange = {
                            customCity = it
                            savePref { putString("weather_city", it.trim()) }
                        },
                        label = { Text("Şehir Adı (Örn: İstanbul, Ankara, İzmir)", fontSize = 11.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = previewAccent,
                            unfocusedBorderColor = Color(0xFF475569),
                            focusedTextColor = Color(0xFFF1F5F9),
                            unfocusedTextColor = Color(0xFFF1F5F9)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("İstanbul", "Ankara", "İzmir", "Antalya").forEach { city ->
                            Box(
                                modifier = Modifier
                                    .background(if (customCity.equals(city, true)) previewAccent.copy(alpha = 0.2f) else Color.Transparent, RoundedCornerShape(8.dp))
                                    .border(1.dp, if (customCity.equals(city, true)) previewAccent else Color(0xFF475569), RoundedCornerShape(8.dp))
                                    .clickable {
                                        customCity = city
                                        savePref { putString("weather_city", city) }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(text = city, color = Color(0xFFF1F5F9), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 3. VARSAYILAN NOT UYGULAMASI SEÇİMİ
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, cardBorder, RoundedCornerShape(16.dp))
                .clickable { showNoteAppPicker = true }
        ) {
            Row(
                modifier = Modifier.padding(14.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "3. VARSAYILAN NOT UYGULAMASI", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = previewAccent)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = noteAppName, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF1F5F9))
                    Text(text = "Notları aktarırken kullanılacak hedef uygulama", fontSize = 11.sp, color = Color(0xFF94A3B8))
                }
                Text(
                    text = "DEĞİŞTİR >",
                    color = previewAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 4. PARMAK HAREKETLERİ & EKRAN KİLİDİ
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, cardBorder, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(text = "4. PARMAK HAREKETLERİ & EKRAN KİLİDİ", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = previewAccent)
                Spacer(modifier = Modifier.height(10.dp))

                GestureSelectorRow(
                    title = "Çift Dokunma (Saat Kartı / Boş Alan)",
                    options = listOf("LOCK" to "Ekranı Kilitle", "BOOST" to "RAM Boost", "NOTIF" to "Bildirim", "NONE" to "Kapalı"),
                    selected = doubleTapAction,
                    accent = previewAccent,
                    onSelect = { doubleTapAction = it; savePref { putString("gesture_double", it) } }
                )
                Spacer(modifier = Modifier.height(10.dp))

                GestureSelectorRow(
                    title = "Aşağı Kaydır (En Üstte)",
                    options = listOf("NOTIF" to "Bildirim Paneli", "NONE" to "Kapalı"),
                    selected = swipeDownAction,
                    accent = previewAccent,
                    onSelect = { swipeDownAction = it; savePref { putString("gesture_down", it) } }
                )
                Spacer(modifier = Modifier.height(10.dp))

                GestureSelectorRow(
                    title = "Sağa Kaydır",
                    options = listOf("CAMERA" to "Kamera", "BOOST" to "RAM Boost", "LOCK" to "Kilitle", "NONE" to "Kapalı"),
                    selected = swipeRightAction,
                    accent = previewAccent,
                    onSelect = { swipeRightAction = it; savePref { putString("gesture_right", it) } }
                )
                Spacer(modifier = Modifier.height(10.dp))

                GestureSelectorRow(
                    title = "Sola Kaydır",
                    options = listOf("CAMERA" to "Kamera", "BOOST" to "RAM Boost", "LOCK" to "Kilitle", "NONE" to "Kapalı"),
                    selected = swipeLeftAction,
                    accent = previewAccent,
                    onSelect = { swipeLeftAction = it; savePref { putString("gesture_left", it) } }
                )

                Spacer(modifier = Modifier.height(10.dp))
                val lockReady = CyberLockService.instance != null
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (lockReady) Color(0xFF86EFAC).copy(alpha = 0.12f) else previewAccent.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                        .border(1.dp, if (lockReady) Color(0xFF86EFAC) else previewAccent, RoundedCornerShape(10.dp))
                        .clickable {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (lockReady) "Ekran Kilidi Servisi: AKTİF ✓" else "Ekran Kilidi İzni: Kapalı (Açmak için dokun)",
                        color = if (lockReady) Color(0xFF86EFAC) else previewAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(text = "AYAR >", color = previewAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 5. ANA EKRAN MODÜLLERİ & DÜZEN
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, cardBorder, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(text = "5. ANA EKRAN MODÜLLERİ & DÜZEN", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = previewAccent)
                Spacer(modifier = Modifier.height(8.dp))

                ModuleSwitchRow("Hızlı Erişim Çubuğu (Dock)", showDock, previewAccent) {
                    showDock = it; savePref { putBoolean("mod_dock", it) }
                }
                ModuleSwitchRow("Android Widget Alanı", showWidget, previewAccent) {
                    showWidget = it; savePref { putBoolean("mod_widget", it) }
                }
                ModuleSwitchRow("Hızlı Notlar Kartı", showNotes, previewAccent) {
                    showNotes = it; savePref { putBoolean("mod_notes", it) }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Uygulama Listesi Sütun Sayısı", color = Color(0xFFF1F5F9), fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 3).forEach { cols ->
                            Box(
                                modifier = Modifier
                                    .background(if (gridColumns == cols) previewAccent else Color.Transparent, RoundedCornerShape(8.dp))
                                    .border(1.dp, previewAccent, RoundedCornerShape(8.dp))
                                    .clickable { gridColumns = cols; savePref { putInt("grid_cols", cols) } }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(text = "$cols Sütun", color = if (gridColumns == cols) Color(0xFF0F172A) else Color(0xFFF1F5F9), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (hiddenCount > 0) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            savePref { putString("hidden_pkgs", "") }
                            hiddenCount = 0
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = previewAccent.copy(alpha = 0.2f), contentColor = previewAccent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Gizlenen Uygulamaları Geri Göster ($hiddenCount)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Button(
            onClick = { context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) },
            colors = ButtonDefaults.buttonColors(containerColor = cardBg, contentColor = previewAccent),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, previewAccent.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
        ) {
            Text("Sistem Varsayılan Ana Ekran Ayarını Aç", fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 6.dp))
        }
    }
}

@Composable
fun GestureSelectorRow(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    accent: Color,
    onSelect: (String) -> Unit
) {
    Column {
        Text(text = title, color = Color(0xFFF1F5F9), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { (key, label) ->
                val isSel = selected == key
                Box(
                    modifier = Modifier
                        .background(if (isSel) accent.copy(alpha = 0.2f) else Color.Transparent, RoundedCornerShape(8.dp))
                        .border(1.dp, if (isSel) accent else Color(0xFF475569), RoundedCornerShape(8.dp))
                        .clickable { onSelect(key) }
                        .padding(horizontal = 9.dp, vertical = 6.dp)
                ) {
                    Text(text = label, color = if (isSel) accent else Color(0xFF94A3B8), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun ModuleSwitchRow(title: String, checked: Boolean, accent: Color, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, color = Color(0xFFF1F5F9), fontSize = 13.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF0F172A), checkedTrackColor = accent)
        )
    }
}
