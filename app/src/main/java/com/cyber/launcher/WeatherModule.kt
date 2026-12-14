package com.cyber.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder
import java.util.Calendar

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

@Composable
fun WeatherHeaderCard(
    currentDate: String,
    weather: WeatherState,
    appCount: Int,
    cardBg: Color,
    cardBorder: Color,
    accentColor: Color,
    textPrimary: Color,
    textMuted: Color,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = cardBg),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
            .clickable { onClick() }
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
                text = "$appCount UYG.",
                color = textMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}
