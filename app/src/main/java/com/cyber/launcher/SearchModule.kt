package com.cyber.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SearchActionSection(
    searchFieldState: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    searchFocusRequester: FocusRequester,
    mathResult: String?,
    shortTargetLabel: String,
    bgTop: Color,
    cardBg: Color,
    cardBorder: Color,
    accentColor: Color,
    textPrimary: Color,
    textMuted: Color,
    onClearClick: () -> Unit,
    onQuickNoteChipClick: () -> Unit,
    onQuickTaskChipClick: () -> Unit,
    onSendTaskClick: (String) -> Unit,
    onPinNoteClick: (String) -> Unit,
    onSendNoteClick: (String) -> Unit
) {
    val searchQuery = searchFieldState.text

    OutlinedTextField(
        value = searchFieldState,
        onValueChange = onValueChange,
        placeholder = {
            Column {
                Text("Uygulama ara veya hesapla (Örn: 24*15)", color = textMuted, fontSize = 12.sp)
                Text("Not için: not: ...  |  Görev için: gorev: ...", color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        },
        singleLine = false,
        minLines = 2,
        maxLines = 2,
        trailingIcon = {
            if (searchQuery.isNotEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(26.dp)
                        .background(cardBorder, CircleShape)
                        .clickable { onClearClick() }
                ) {
                    Text(text = "✕", color = textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        },
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = accentColor,
            unfocusedBorderColor = cardBorder,
            focusedTextColor = textPrimary,
            unfocusedTextColor = textPrimary
        ),
        modifier = Modifier.fillMaxWidth().focusRequester(searchFocusRequester)
    )

    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .background(cardBg, RoundedCornerShape(10.dp))
                .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                .clickable { onQuickNoteChipClick() }
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(text = "+ Not", color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }

        Box(
            modifier = Modifier
                .background(cardBg, RoundedCornerShape(10.dp))
                .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                .clickable { onQuickTaskChipClick() }
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(text = "✓ Google Görev", color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }

    if (mathResult != null) {
        Spacer(modifier = Modifier.height(8.dp))
        Card(
            colors = CardDefaults.cardColors(containerColor = accentColor.copy(alpha = 0.16f)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = "HESAP SONUCU: $mathResult", color = accentColor, fontWeight = FontWeight.Bold, modifier = Modifier.padding(12.dp))
        }
    }

    if ((searchQuery.startsWith("gorev:", ignoreCase = true) || searchQuery.startsWith("görev:", ignoreCase = true)) && searchQuery.length > 6) {
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = { onSendTaskClick(searchQuery.substringAfter(":").trim()) },
            colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = bgTop),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Google Görevler'e Ekle ↗", fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }

    if (searchQuery.startsWith("not:", ignoreCase = true) && searchQuery.length > 4) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onPinNoteClick(searchQuery.substring(4).trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = bgTop),
                modifier = Modifier.weight(1f)
            ) { Text("+ Ekrana Sabitle", fontWeight = FontWeight.Bold, fontSize = 12.sp) }

            Button(
                onClick = { onSendNoteClick(searchQuery.substring(4).trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = cardBg, contentColor = accentColor),
                modifier = Modifier.weight(1f).border(1.dp, accentColor, RoundedCornerShape(20.dp))
            ) { Text("$shortTargetLabel ↗", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }

    if (searchQuery.startsWith("keep:", ignoreCase = true) && searchQuery.length > 5) {
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = { onSendNoteClick(searchQuery.substring(5).trim()) },
            colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = bgTop),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Not Uygulamasına Gönder ↗", fontWeight = FontWeight.Bold) }
    }
}
