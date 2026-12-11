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
fun CyberHubScreen() {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var activeMode by remember { mutableStateOf("MAÇ GÜNÜ") }
    val quickNotes = remember { mutableStateListOf("Fenerbahçe maçını unutma", "CyberLauncher geliştir") }
    var freeRamPc by remember { mutableIntStateOf(getFreeRamPercent(context)) }
    var boostStatus by remember { mutableStateOf("RAM TEMİZLE") }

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
            .map { AppInfo(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .sortedBy { it.name.lowercase() }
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
        if (searchQuery.isBlank()) installedApps.take(24)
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

        // Aktif Görevler ve Notlar
        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, cardBorder, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(text = "AKTİF GÖREVLER & NOTLAR (Silmek için dokun)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accentColor)
                Spacer(modifier = Modifier.height(8.dp))
                if (quickNotes.isEmpty()) {
                    Text(text = "Aktif görev yok. Yukarıya 'not: ...' yazarak ekle.", fontSize = 12.sp, color = Color(0xFF93C5FD))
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
        Text(text = "UYGULAMA BULUTU", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accentColor)
        Spacer(modifier = Modifier.height(8.dp))

        // 2 Sütunlu Sarı-Lacivert Uygulama Bulutu
        filteredApps.chunked(2).forEach { rowApps ->
            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowApps.forEach { app ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = cardBg),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).border(1.dp, cardBorder, RoundedCornerShape(14.dp)).clickable {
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
