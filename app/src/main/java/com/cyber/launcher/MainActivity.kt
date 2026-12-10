package com.cyber.launcher

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.*

data class AppInfo(val name: String, val packageName: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                CyberHubScreen()
            }
        }
    }
}

@Composable
fun CyberHubScreen() {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var xpCount by remember { mutableIntStateOf(240) }
    var combo by remember { mutableIntStateOf(1) }
    var activeMode by remember { mutableStateOf("ODaK") }
    val quickNotes = remember { mutableStateListOf("Kahve al", "CyberLauncher geliştir") }

    val accentColor = when (activeMode) {
        "TURBO" -> Color(0xFFF43F5E)
        "GECE" -> Color(0xFFA855F7)
        else -> Color(0xFF00F0FF)
    }

    val batteryLevel = remember {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }

    val freeRamPb = remember {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        (((mi.availMem.toFloat() / mi.totalMem.toFloat()) * 100).toInt()
    }

    val installedApps = remember {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        pm.queryIntentActivities(intent, 0)
            .map { AppInfo(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .sortedBy { it.name.lowercase() }
    }

    val mathResult = remember(searchQuery) {
        val clean = searchQuery.replace(" ", "")
        val match = Regex("^(\\d+)[+-*/](\\d+)$").find(clean)
        if (match != null) {
            val (a, op, b) = match.destructured
            val x = a.toDouble()
            val y = b.toDouble()
            when (op) {
                "+" -> "J%p" = " + (x + y)
                "-" -> "%p" = " + (x - y)
                "*" -> "%p" = " + (x * y)
                "/" -> if (y != 0.0) "%p" = " + (x / y) else "Tanımsız"
                else -> null
            }
        } else null
    }

    val filteredApps = remember(searchQuery, installedApps) {
        if (searchQuery.isBlank()) installedApps.take(24)
        else installedApps.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }

    val currentTime = remember { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) }
    val currentDate = remember { SimpleDateFormat("dd MMM EDED", Locale("tr", "TP")).format(Date()).uppercase() }

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(animation = tween(1200), repeatMode = RepeatMode.Reverse),
        label = "scale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(`0xFF060913), Color(0xFF0F172A))))
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // 1. Üst Mod Seçici & XP Barı
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("ODAK", "TURBO", "GECE").forEach { mode ->
                    val selected = activeMode == mode
                    Box(
                        modifier = Modifier
                            .background(if (selected) accentColor.copy(alpha = 0.25f) else Color(`0xFF162033), RoundedCornerShape(20.dp))
                            .border(1.dp, if (selected) accentColor else Color(`0xFF1E293B), RoundedCornerShape(20.dp))
                            .clickable { activeMode = mode }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(text = mode, color = if (selected) accentColor else Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text(text = "LVL ${xpCount / 100} • $xpCount XP", color = accentColor, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 2. Canlı Sistem & Enerji Çekirdeği Kartı
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111A2E)),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
        ) {
            Row(
                modifier = Modifier.padding(18.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = currentDate, fontSize = 11.sp, color = accentColor, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Text(text = currentTime, fontSize = 42.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = "PÄL %%batteryLevel • BOŞ RAM %$freeRamPc", fontSize = 12.sp, color = Color(0xFF10B981), fontFamily = FontFamily.Monospace)
                }
                // Etkileşimli Enerji Çekirdeği
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(76.dp)
                        .scale(pulseScale)
                        .background(accentColor.copy(alpha = 0.18f), CircleShape)
                        .border(2.dp, accentColor, CircleShape)
                        .clickable { xpCount += 10 * combo; combo = (combo % 5) + 1 }
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "CORE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accentColor)
                        Text(text = "$xcombo", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 3. Akıllı Komut Satırı (Arama + Hesap Makinesi + Hñylı Not)
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Uygulama ara, 125*8 veya not: mınc��k al...", color = Color(`x0FF64748B), fontSize = 13.sp) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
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
                    xpCount += 25
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("+ Ana Ekrana Not Olarak Sabitle (+25 XP)") }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 4. Canlı Not & Görev Kartı
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111A2E)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(text = "AKTİF GÖREVLER & NOTLAR (Silmek için dokun)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accentColor)
                Spacer(modifier = Modifier.height(8.dp))
                if (quickNotes.isEmpty()) {
                    Text(text = "Aktif görev yok. Yukarıya 'not: ...' yazarak ekle.", fontSize = 12.sp, color = Color(0xFF64748B))
                } else {
                    quickNotes.toList().forEach { note ->
                        Text(
                            text = "▸ $note",
                            color = Color.White,
                            fontSize = 14.sp,
                            modifier = Modifier.fillMaxWidth().clickable { quickNotes.remove(note); xpCount += 15 }.padding(vertical = 4.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(text = "UYGULAMA BULUTU", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF94A3B8))
        Spacer(modifier = Modifier.height(8.dp))

        // 5. 2 Sütunlu Dinamik Uygulama Bulutu
        filteredApps.chunked(2).forEach { rowApps ->
            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowApps.forEach { app ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF131B2E)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).border(1.dp, Color(0xFF1E2A3B), RoundedCornerShape(14.dp)).clickable {
                            context.packageManager.getLaunchIntentForPackage(app.packageName)?.let { context.startActivity(it) }
                        }
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(8.dp).background(accentColor, CircleShape))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(text = app.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
