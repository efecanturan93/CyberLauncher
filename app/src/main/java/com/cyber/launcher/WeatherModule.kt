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
import androidx.compose.ui.res.stringResource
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
import java.util.Locale

fun weatherCodeToLocalized(context: Context, code: Int): String {
    val resId = when (code) {
        0 -> R.string.w_clear
        1, 2 -> R.string.w_partly_cloudy
        3 -> R.string.w_overcast
        45, 48 -> R.string.w_fog
        51, 53, 55, 56, 57 -> R.string.w_drizzle
        61, 63, 65, 66, 67 -> R.string.w_rain
        71, 73, 75, 77 -> R.string.w_snow
        80, 81, 82 -> R.string.w_showers
        95, 96, 99 -> R.string.w_storm
        else -> R.string.w_partly_cloudy
    }
    return context.getString(resId)
}

@SuppressLint("MissingPermission")
suspend fun fetchWeatherInfo(context: Context): WeatherState = withContext(Dispatchers.IO) {
    val prefs = context.getSharedPreferences("cyber_prefs", Context.MODE_PRIVATE)
    val weatherMode = prefs.getString("weather_mode", "AUTO") ?: "AUTO"
    val defaultCity = if (Locale.getDefault().language == "tr") "İzmir" else "London"
    val savedCity = prefs.getString("weather_city", defaultCity) ?: defaultCity
    val langCode = Locale.getDefault().language.ifBlank { "en" }

    var lat = if (langCode == "tr") 38.4237 else 51.5074
    var lon = if (langCode == "tr") 27.1428 else -0.1278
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
                    resolvedCity = context.getString(R.string.weather_location)
                    usedGps = true
                }
            }
        } catch (_: Exception) {}
    }

    if (!usedGps && savedCity.isNotBlank()) {
        try {
            val encoded = URLEncoder.encode(savedCity, "UTF-8")
            val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=$langCode&format=json"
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

        val rainLabel = if (precipMm > 0.0) {
            context.getString(R.string.weather_rain_mm, rainProb, precipMm.toString())
        } else {
            context.getString(R.string.weather_rain_prob, rainProb)
        }
        WeatherState(
            cityLabel = resolvedCity,
            tempText = "${temp}°C",
            condition = weatherCodeToLocalized(context, code),
            rainInfo = rainLabel
        )
    } catch (_: Exception) {
        WeatherState(cityLabel = resolvedCity, tempText = "--°C", condition = context.getString(R.string.weather_offline), rainInfo = "")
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
    val condText = weather.condition.ifBlank { stringResource(R.string.weather_loading) }
    val summary = if (weather.rainInfo.isNotBlank()) "${weather.tempText} • $condText • ${weather.rainInfo}" else "${weather.tempText} • $condText"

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
                    text = summary,
                    color = textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = stringResource(R.string.apps_count, appCount),
                color = textMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}
