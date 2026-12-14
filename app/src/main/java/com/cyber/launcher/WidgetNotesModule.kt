package com.cyber.launcher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun WidgetHostCard(
    activeWidgetId: Int,
    appWidgetManager: AppWidgetManager,
    appWidgetHost: AppWidgetHost,
    cardBg: Color,
    accentColor: Color,
    textMuted: Color,
    onRemoveWidget: () -> Unit,
    onAddWidgetClick: () -> Unit
) {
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
                Text(text = stringResource(R.string.widget_area), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accentColor)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (activeWidgetId != -1) {
                        Text(
                            text = stringResource(R.string.btn_widget_remove),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFDA4AF),
                            modifier = Modifier.clickable { onRemoveWidget() }
                        )
                    }
                    Text(
                        text = stringResource(R.string.btn_widget_add),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.clickable { onAddWidgetClick() }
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
                    text = stringResource(R.string.widget_empty_desc),
                    fontSize = 12.sp,
                    color = textMuted
                )
            }
        }
    }
}

@Composable
fun QuickNotesCard(
    notes: List<String>,
    shortTargetLabel: String,
    bgTop: Color,
    cardBg: Color,
    cardBorder: Color,
    accentColor: Color,
    textPrimary: Color,
    textMuted: Color,
    onChangeTargetClick: () -> Unit,
    onOpenTargetAppClick: () -> Unit,
    onDeleteNoteRequest: (String) -> Unit,
    onSendNoteClick: (String) -> Unit
) {
    var sketchMode by remember { mutableStateOf(false) }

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
                Text(text = stringResource(R.string.notes_title), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accentColor)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (sketchMode) stringResource(R.string.btn_sketch_close) else stringResource(R.string.btn_sketch_open),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (sketchMode) Color(0xFFFDA4AF) else accentColor,
                        modifier = Modifier
                            .background(accentColor.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                            .clickable { sketchMode = !sketchMode }
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                    if (!sketchMode) {
                        Text(
                            text = stringResource(R.string.notes_default_prefix, shortTargetLabel.uppercase()),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = textMuted,
                            modifier = Modifier.clickable { onChangeTargetClick() }
                        )
                        Text(
                            text = stringResource(R.string.btn_open_ext),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentColor,
                            modifier = Modifier.clickable { onOpenTargetAppClick() }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (sketchMode) {
                SketchPadSection(
                    bgTop = bgTop,
                    cardBorder = cardBorder,
                    accentColor = accentColor,
                    textMuted = textMuted
                )
            } else if (notes.isEmpty()) {
                Text(text = stringResource(R.string.notes_empty), fontSize = 12.sp, color = textMuted)
            } else {
                notes.forEach { note ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "▪ $note",
                            color = textPrimary,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f).clickable { onDeleteNoteRequest(note) }
                        )
                        Text(
                            text = "$shortTargetLabel ↗",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentColor,
                            modifier = Modifier
                                .background(accentColor.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                                .clickable { onSendNoteClick(note) }
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}
