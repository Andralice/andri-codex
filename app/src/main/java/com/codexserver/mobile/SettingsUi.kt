package com.codexserver.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties


private val SettingsBackground = Color(0xFFF2F2F2)

@Composable
internal fun SettingsFrame(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val colors = MaterialTheme.colorScheme.copy(
            primary = Color(0xFF333333), onPrimary = Color.White,
            primaryContainer = Color(0xFFEAEAEA), onPrimaryContainer = Color(0xFF222222),
            secondary = Color(0xFF555555), surface = Color.White,
            surfaceVariant = Color(0xFFF6F6F6), onSurfaceVariant = Color(0xFF777777),
            outline = Color(0xFFDDDDDD), outlineVariant = Color(0xFFEDEDED))
        MaterialTheme(colorScheme = colors) {
        Box(Modifier.fillMaxSize().background(SettingsBackground).safeDrawingPadding().imePadding()) {
            val scroll = rememberScrollState()
            val headerHazeState = rememberFrostedBackdropState()
            // The scroll source and header effect are siblings, so recording the
            // content never recursively draws the effect that consumes it.
            Column(Modifier.fillMaxSize().frostedSource(headerHazeState).verticalScroll(scroll)
                .padding(start = 12.dp, end = 12.dp, top = 58.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
            Box(Modifier.fillMaxWidth().height(56.dp)) {
                FrostedBackdrop(headerHazeState, SettingsBackground, Modifier.matchParentSize())
                Row(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.clip(RoundedCornerShape(50)).background(Color.White)
                    .clickable(onClick = onDismiss).heightIn(min = 42.dp).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("‹", fontSize = 25.sp, color = Color(0xFF333333), lineHeight = 25.sp)
                    Spacer(Modifier.width(7.dp))
                    Text("设置", fontSize = 15.sp, fontWeight = FontWeight.Normal, color = Color(0xFF222222))
                }
            }
        }
        }
        }
    }
}

@Composable
internal fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White).padding(horizontal = 17.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
internal fun SettingsDetail(onDismissRequest: () -> Unit, title: @Composable () -> Unit,
    text: @Composable () -> Unit, confirmButton: @Composable () -> Unit, dismissButton: (@Composable () -> Unit)? = null) {
    SettingsFrame(onDismissRequest) {
        ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal, color = Color(0xFF222222))) {
            Box(Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) { title() }
        }
        SettingsCard {
            ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Normal, color = Color(0xFF333333))) { text() }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                dismissButton?.invoke()
                confirmButton()
            }
        }
    }
}
