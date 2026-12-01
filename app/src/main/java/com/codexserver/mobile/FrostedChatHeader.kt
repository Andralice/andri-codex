package com.codexserver.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Place beside the scrolling haze source, never inside it. */
@Composable
internal fun FrostedChatHeader(
    state: FrostedBackdropState,
    title: String,
    project: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit
) {
    val background = MaterialTheme.colorScheme.background
    val foreground = MaterialTheme.colorScheme.onBackground
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Box(modifier.fillMaxWidth().height(60.dp)) {
        // The tint belongs to the blur effect; drawing an opaque header over it
        // would hide the softened scrolling text and recreate a solid top bar.
        FrostedBackdrop(state, background, Modifier.matchParentSize())
        Column(Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 64.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Normal,
                fontSize = 16.sp, lineHeight = 21.sp, color = foreground,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(project, fontSize = 11.sp, lineHeight = 15.sp, color = secondary,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.align(Alignment.CenterStart).padding(start = 10.dp).size(44.dp),
            contentAlignment = Alignment.Center) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(background.copy(alpha = 0.7f)))
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                Icon(painterResource(R.drawable.ic_material_arrow_back), contentDescription = "返回对话列表",
                    modifier = Modifier.size(20.dp), tint = secondary)
            }
        }
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 10.dp).size(44.dp),
            contentAlignment = Alignment.Center) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(background.copy(alpha = 0.7f)))
            actions()
        }
    }
}
