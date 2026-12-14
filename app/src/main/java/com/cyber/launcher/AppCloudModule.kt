package com.cyber.launcher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppGridRow(
    rowApps: List<AppInfo>,
    gridCols: Int,
    dockPackages: List<String>,
    editDockMode: Boolean,
    cardBg: Color,
    cardBorder: Color,
    accentColor: Color,
    textPrimary: Color,
    onAppClick: (AppInfo) -> Unit,
    onAppLongClick: (AppInfo) -> Unit
) {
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
                        onClick = { onAppClick(app) },
                        onLongClick = { onAppLongClick(app) }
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

@Composable
fun AppLongPressDialog(
    targetApp: AppInfo,
    inDock: Boolean,
    isSelfApp: Boolean,
    bgTop: Color,
    cardBg: Color,
    cardBorder: Color,
    accentColor: Color,
    textPrimary: Color,
    textMuted: Color,
    onDismiss: () -> Unit,
    onToggleDock: () -> Unit,
    onAppInfo: () -> Unit,
    onHideApp: () -> Unit,
    onUninstallApp: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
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
                        .clickable { onToggleDock() }
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (inDock) stringResource(R.string.dlg_dock_remove) else stringResource(R.string.dlg_dock_add),
                        color = textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(if (inDock) "−" else "+", color = accentColor, fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bgTop, RoundedCornerShape(10.dp))
                        .border(1.dp, cardBorder, RoundedCornerShape(10.dp))
                        .clickable { onAppInfo() }
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.dlg_app_info), color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text("⚙", color = accentColor)
                }

                if (!isSelfApp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bgTop, RoundedCornerShape(10.dp))
                            .border(1.dp, cardBorder, RoundedCornerShape(10.dp))
                            .clickable { onHideApp() }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.dlg_hide_app), color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("👁‍🗨", color = textMuted)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFFDA4AF).copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                            .border(1.dp, Color(0xFFFDA4AF).copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .clickable { onUninstallApp() }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.dlg_uninstall_app), color = Color(0xFFFDA4AF), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("🗑", color = Color(0xFFFDA4AF))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_close), color = accentColor, fontWeight = FontWeight.Bold)
            }
        }
    )
}
