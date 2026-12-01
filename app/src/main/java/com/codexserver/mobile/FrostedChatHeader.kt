package com.codexserver.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
    pendingApprovalCount: Int = 0,
    onOpenApprovals: () -> Unit = {},
    actions: @Composable () -> Unit
) {
    val background = MaterialTheme.colorScheme.background
    val foreground = MaterialTheme.colorScheme.onBackground
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Box(modifier.fillMaxWidth()) {
        FrostedBackdrop(state, background, Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().heightIn(min = 60.dp)) {
                Column(Modifier.align(Alignment.Center).fillMaxWidth()
                    .padding(horizontal = 64.dp, vertical = 8.dp),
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
                // Only the decorative circle is clipped; the action and badge are siblings.
                Box(Modifier.align(Alignment.CenterEnd).padding(end = 10.dp).size(44.dp),
                    contentAlignment = Alignment.Center) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(background.copy(alpha = 0.7f)))
                    actions()
                }
            }
            if (pendingApprovalCount > 0) {
                TextButton(onClick = onOpenApprovals,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp).heightIn(min = 40.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("待处理问答与审批 · $pendingApprovalCount 项", Modifier.weight(1f),
                            color = secondary, fontSize = 12.sp, lineHeight = 18.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("›", color = secondary, fontSize = 18.sp)
                    }
                }
            }
        }
    }
}

/** Keep the count inside the hit area instead of BadgedBox's outward badge anchor. */
@Composable
internal fun PendingRequestMenuButton(requestCount: Int, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.size(44.dp)) {
        IconButton(onClick = onClick, modifier = Modifier.matchParentSize().semantics {
            contentDescription = "更多选项"
            if (requestCount > 0) stateDescription = "$requestCount 项待处理问答与审批"
        }, content = content)
        if (requestCount > 0) {
            Badge(modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp).widthIn(max = 36.dp),
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError) {
                Text(if (requestCount > 99) "99+" else requestCount.toString(),
                    fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, softWrap = false,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
