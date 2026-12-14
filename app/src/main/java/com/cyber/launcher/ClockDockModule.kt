package com.cyber.launcher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ClockSystemCard(
    currentTime: String,
    batteryLevel: Int,
    freeRamPc: Int,
    boostStatus: String,
    pulseScale: Float,
    gestureDouble: String,
    cardBg: Color,
    accentColor: Color,
    textPrimary: Color,
    textMuted: Color,
    onDoubleTap: () -> Unit,
    onBoostClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = cardBg),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.2.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            .pointerInput(gestureDouble) {
                detectTapGestures(onDoubleTap = { onDoubleTap() })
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
                Text(
                    text = stringResource(R.string.bat_ram_status, batteryLevel, freeRamPc),
                    fontSize = 12.sp,
                    color = accentColor,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(text = boostStatus, fontSize = 10.sp, color = textMuted, fontFamily = FontFamily.Monospace)
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(80.dp)
                    .scale(pulseScale)
                    .background(accentColor.copy(alpha = 0.15f), CircleShape)
                    .border(1.5.dp, accentColor.copy(alpha = 0.8f), CircleShape)
                    .clickable { onBoostClick() }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = "BOOST", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = accentColor)
                    Text(text = "%$freeRamPc", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = textPrimary)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DockCard(
    dockApps: List<AppInfo>,
    editDockMode: Boolean,
    bgTop: Color,
    cardBg: Color,
    cardBorder: Color,
    accentColor: Color,
    textPrimary: Color,
    textMuted: Color,
    onToggleEdit: () -> Unit,
    onAppClick: (AppInfo) -> Unit,
    onAppLongClick: (AppInfo) -> Unit
) {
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
                    text = if (editDockMode) stringResource(R.string.dock_edit_hint) else stringResource(R.string.dock_title),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
                Text(
                    text = if (editDockMode) stringResource(R.string.btn_done) else stringResource(R.string.btn_edit),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (editDockMode) Color(0xFF86EFAC) else textMuted,
                    modifier = Modifier.clickable { onToggleEdit() }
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
                                onClick = { onAppClick(app) },
                                onLongClick = { onAppLongClick(app) }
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
                            text = if (editDockMode) stringResource(R.string.btn_remove) else app.name,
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
