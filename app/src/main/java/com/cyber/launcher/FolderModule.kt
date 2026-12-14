package com.cyber.launcher

import android.content.SharedPreferences
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

data class AppFolder(
    val id: String,
    val name: String,
    val packages: List<String>
)

sealed class GridTileItem {
    abstract val keyId: String
    data class SingleApp(val app: AppInfo) : GridTileItem() {
        override val keyId: String = "app_${app.packageName}"
    }
    data class FolderTile(val folder: AppFolder, val apps: List<AppInfo>) : GridTileItem() {
        override val keyId: String = "folder_${folder.id}"
    }
}

fun loadFoldersFromPrefs(prefs: SharedPreferences): MutableList<AppFolder> {
    val result = mutableListOf<AppFolder>()
    val raw = prefs.getString("app_folders_json", null) ?: return result
    try {
        val arr = JSONArray(raw)
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val id = obj.optString("id", "f_$i")
            val name = obj.optString("name", "").trim()
            val pkgArr = obj.optJSONArray("packages") ?: JSONArray()
            val pkgs = mutableListOf<String>()
            for (j in 0 until pkgArr.length()) {
                val p = pkgArr.optString(j, "")
                if (p.isNotBlank() && !pkgs.contains(p)) pkgs.add(p)
            }
            if (name.isNotEmpty()) {
                result.add(AppFolder(id = id, name = name, packages = pkgs))
            }
        }
    } catch (_: Exception) {}
    return result
}

fun saveFoldersToPrefs(prefs: SharedPreferences, folders: List<AppFolder>) {
    val arr = JSONArray()
    folders.forEach { f ->
        val obj = JSONObject()
        obj.put("id", f.id)
        obj.put("name", f.name)
        val pkgArr = JSONArray()
        f.packages.forEach { pkgArr.put(it) }
        obj.put("packages", pkgArr)
        arr.put(obj)
    }
    prefs.edit().putString("app_folders_json", arr.toString()).apply()
}

fun buildGridTiles(
    visibleApps: List<AppInfo>,
    folders: List<AppFolder>,
    searchQuery: String
): List<GridTileItem> {
    val appByPkg = visibleApps.associateBy { it.packageName }
    val validFolders = folders.mapNotNull { folder ->
        val matched = folder.packages.mapNotNull { pkg -> appByPkg[pkg] }
        if (matched.isNotEmpty()) folder to matched else null
    }
    val groupedPkgs = validFolders.flatMap { (_, matched) -> matched.map { it.packageName } }.toSet()

    if (searchQuery.isNotBlank()) {
        val matchingApps = visibleApps.filter { it.name.contains(searchQuery, ignoreCase = true) }
        val matchingFolders = validFolders.filter { (folder, matched) ->
            folder.name.contains(searchQuery, ignoreCase = true) ||
                matched.any { it.name.contains(searchQuery, ignoreCase = true) }
        }
        val items = mutableListOf<GridTileItem>()
        matchingFolders.forEach { (folder, matched) ->
            items.add(GridTileItem.FolderTile(folder, matched))
        }
        matchingApps.forEach { app ->
            items.add(GridTileItem.SingleApp(app))
        }
        return items
    }

    val items = mutableListOf<GridTileItem>()
    validFolders.forEach { (folder, matched) ->
        items.add(GridTileItem.FolderTile(folder, matched))
    }
    visibleApps.filter { !groupedPkgs.contains(it.packageName) }.forEach { app ->
        items.add(GridTileItem.SingleApp(app))
    }
    return items
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MixedGridRow(
    rowItems: List<GridTileItem>,
    gridCols: Int,
    dockPackages: List<String>,
    editDockMode: Boolean,
    cardBg: Color,
    cardBorder: Color,
    accentColor: Color,
    textPrimary: Color,
    textMuted: Color,
    onAppClick: (AppInfo) -> Unit,
    onAppLongClick: (AppInfo) -> Unit,
    onFolderClick: (AppFolder) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        rowItems.forEach { tile ->
            when (tile) {
                is GridTileItem.SingleApp -> {
                    val app = tile.app
                    val inDock = dockPackages.contains(app.packageName)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = if (inDock && editDockMode) accentColor.copy(alpha = 0.22f) else cardBg),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, if (inDock && editDockMode) accentColor else cardBorder, RoundedCornerShape(14.dp))
                            .combinedClickable(
                                onClick = { onAppClick(app) },
                                onLongClick = { onAppLongClick(app) }
                            )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 11.dp)
                        ) {
                            Image(bitmap = app.icon, contentDescription = app.name, modifier = Modifier.size(26.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = app.name,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (editDockMode && inDock) {
                                Text("★", color = accentColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                is GridTileItem.FolderTile -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = cardBg),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, accentColor.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                            .clickable { onFolderClick(tile.folder) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 11.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(26.dp)
                                    .background(accentColor.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                            ) {
                                Text("📁", fontSize = 13.sp)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tile.folder.name,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.folder_apps_count, tile.apps.size),
                                    fontSize = 10.sp,
                                    color = textMuted,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
        repeat((gridCols - rowItems.size).coerceAtLeast(0)) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun FolderContentsDialog(
    folder: AppFolder,
    apps: List<AppInfo>,
    cardBg: Color,
    cardBorder: Color,
    accentColor: Color,
    textPrimary: Color,
    textMuted: Color,
    onDismiss: () -> Unit,
    onLaunchApp: (AppInfo) -> Unit,
    onRemoveAppFromFolder: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cardBg,
        titleContentColor = accentColor,
        title = { Text(stringResource(R.string.dlg_folder_title, folder.name), fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                apps.forEach { app ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .background(Color(0xFF0F141F), RoundedCornerShape(10.dp))
                            .border(1.dp, cardBorder, RoundedCornerShape(10.dp))
                            .clickable {
                                onDismiss()
                                onLaunchApp(app)
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(bitmap = app.icon, contentDescription = app.name, modifier = Modifier.size(26.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = app.name,
                            color = textPrimary,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.btn_remove_from_folder),
                            color = Color(0xFFFDA4AF),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable { onRemoveAppFromFolder(app.packageName) }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (apps.isEmpty()) {
                    Text(text = "-", color = textMuted, fontSize = 12.sp)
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

@Composable
fun AssignFolderDialog(
    targetApp: AppInfo,
    folders: List<AppFolder>,
    cardBg: Color,
    cardBorder: Color,
    accentColor: Color,
    textPrimary: Color,
    textMuted: Color,
    onDismiss: () -> Unit,
    onAssignToExisting: (String) -> Unit,
    onCreateAndAssign: (String) -> Unit
) {
    var newFolderName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cardBg,
        titleContentColor = textPrimary,
        title = { Text(stringResource(R.string.dlg_select_folder_title), fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                Text(text = targetApp.name, color = accentColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))

                folders.forEach { folder ->
                    val alreadyInside = folder.packages.contains(targetApp.packageName)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .background(if (alreadyInside) accentColor.copy(alpha = 0.16f) else Color(0xFF0F141F), RoundedCornerShape(10.dp))
                            .border(1.dp, if (alreadyInside) accentColor else cardBorder, RoundedCornerShape(10.dp))
                            .clickable { onAssignToExisting(folder.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "📁 ${folder.name}", color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(
                            text = if (alreadyInside) "✓" else "+",
                            color = accentColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.dlg_new_folder_hint), color = textMuted, fontSize = 12.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = cardBorder,
                        focusedTextColor = textPrimary,
                        unfocusedTextColor = textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        val trimmed = newFolderName.trim()
                        if (trimmed.isNotEmpty()) {
                            onCreateAndAssign(trimmed)
                        }
                    },
                    enabled = newFolderName.trim().isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color(0xFF0F141F)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.btn_create_add), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_cancel), color = textMuted)
            }
        }
    )
}
