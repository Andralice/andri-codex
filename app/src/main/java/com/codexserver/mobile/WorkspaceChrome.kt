package com.codexserver.mobile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Workspace chrome keeps its own white style, independently of chat. */
@Composable
internal fun WorkspaceTheme(content: @Composable () -> Unit) {
    WorkspaceTheme(rememberWorkspaceTheme(), AppColors, content)
}

@Composable
internal fun WorkspaceTheme(palette: MarkdownTheme, baseColors: ColorScheme, content: @Composable () -> Unit) {
    val family = rememberChatBodyFamily()
    val base = MaterialTheme.typography
    val colors = palette.chatColorScheme(baseColors).copy(
        primary = palette.secondary, onPrimary = palette.page,
        secondary = palette.secondary, onSecondary = palette.page,
        background = palette.page, onBackground = palette.text,
        surface = palette.control, onSurface = palette.text,
        surfaceVariant = palette.userBubble, onSurfaceVariant = palette.secondary,
        primaryContainer = palette.userBubble, onPrimaryContainer = palette.text,
        secondaryContainer = palette.userBubble, onSecondaryContainer = palette.text,
        outline = palette.secondary, outlineVariant = palette.rule,
        error = palette.failure, surfaceTint = Color.Transparent)
    CompositionLocalProvider(LocalMarkdownChatTheme provides palette) {
        MaterialTheme(colorScheme = colors, typography = base.copy(
            bodyLarge = base.bodyLarge.copy(fontFamily = family, fontWeight = FontWeight.Normal),
            bodyMedium = base.bodyMedium.copy(fontFamily = family, fontWeight = FontWeight.Normal),
            bodySmall = base.bodySmall.copy(fontFamily = family, fontWeight = FontWeight.Normal),
            titleLarge = base.titleLarge.copy(fontFamily = family, fontWeight = FontWeight.Normal),
            titleMedium = base.titleMedium.copy(fontFamily = family, fontWeight = FontWeight.Normal),
            titleSmall = base.titleSmall.copy(fontFamily = family, fontWeight = FontWeight.Normal),
            labelLarge = base.labelLarge.copy(fontFamily = family, fontWeight = FontWeight.Medium),
            labelMedium = base.labelMedium.copy(fontFamily = family, fontWeight = FontWeight.Medium),
            labelSmall = base.labelSmall.copy(fontFamily = family, fontWeight = FontWeight.Normal)), content = content)
    }
}

@Composable
internal fun WorkspaceTopBar(title: String, project: String, tabCount: Int, expanded: Boolean,
    onBack: () -> Unit, onToggleTabs: () -> Unit, onNewTab: () -> Unit,
    onQuote: (() -> Unit)? = null, quoteEnabled: Boolean = true, backDescription: String = "返回聊天") {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().heightIn(min = 60.dp).background(colors.background)) {
        Column(Modifier.align(Alignment.Center).fillMaxWidth()
            .padding(horizontal = if (onQuote == null) 96.dp else 136.dp, vertical = 8.dp)
            .clickable(onClick = onToggleTabs).semantics {
                contentDescription = "切换工作区标签"
                stateDescription = if (expanded) "已展开" else "已折叠"
            }, horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontFamily = rememberChatTitleFamily(), fontWeight = FontWeight.Normal,
                fontSize = 18.sp, lineHeight = 24.sp, color = colors.onBackground,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(project.trimEnd('/').substringAfterLast('/').ifBlank { "工作区" },
                fontSize = 12.sp, lineHeight = 16.sp, color = LocalMarkdownChatTheme.current?.muted ?: colors.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onBack, Modifier.align(Alignment.CenterStart).padding(start = 10.dp).size(44.dp)
            .chatPressFeedback().semantics { contentDescription = backDescription }) {
            LineIcon("back", Modifier.size(20.dp), colors.onSurfaceVariant)
        }
        Row(Modifier.align(Alignment.CenterEnd).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onQuote != null) IconButton(onQuote, enabled = quoteEnabled,
                modifier = Modifier.size(40.dp).chatPressFeedback().semantics { contentDescription = "引用到聊天" }) {
                LineIcon("paperclip", Modifier.size(18.dp))
            }
            IconButton(onToggleTabs, Modifier.size(44.dp).chatPressFeedback().semantics {
                contentDescription = "标签列表，$tabCount 个标签"
                stateDescription = if (expanded) "已展开" else "已折叠"
            }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(tabCount.toString(), fontSize = 12.sp, color = colors.onSurfaceVariant)
                    Text(if (expanded) "⌃" else "⌄", fontSize = 14.sp, color = colors.onSurfaceVariant)
                }
            }
            IconButton(onNewTab, Modifier.size(44.dp).chatPressFeedback().semantics { contentDescription = "新建标签页" }) {
                LineIcon("plus", Modifier.size(21.dp), colors.onSurfaceVariant)
            }
        }
    }
}

internal fun workspaceTabIcon(kind: Int): String = when (kind) {
    0 -> "folder"
    1 -> "branch"
    2 -> "link"
    3 -> "image"
    4 -> "chat"
    5 -> "eye"
    6 -> "terminal"
    8 -> "description"
    else -> "plus"
}

@Composable
internal fun WorkspaceStartPage(onOpenTab: (Int) -> Unit, onOpenAddress: (String) -> Unit,
    modifier: Modifier = Modifier) {
    var address by rememberSaveable { mutableStateOf("") }
    var moreOpen by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val colors = MaterialTheme.colorScheme
    val muted = LocalMarkdownChatTheme.current?.muted ?: colors.onSurfaceVariant
    val titleFamily = rememberChatTitleFamily()
    val bodyFamily = rememberChatBodyFamily()
    val addressRadius = maxOf(56.dp, with(LocalDensity.current) { 24.sp.toDp() } + 20.dp) / 2
    fun openAddress() {
        if (address.isNotBlank()) { onOpenAddress(address); keyboard?.hide() }
    }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 18.dp)) {
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(addressRadius), color = Color.White,
            contentColor = colors.onSurface, tonalElevation = 0.dp, shadowElevation = 0.dp,
            border = BorderStroke(1.dp, Color(0xFF606060))) {
            Row(Modifier.fillMaxWidth().heightIn(min = addressRadius * 2).padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                LineIcon("search", Modifier.size(19.dp), colors.onSurfaceVariant)
                BasicTextField(address, { address = it }, Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp)
                    .semantics { contentDescription = "搜索或输入网址" }, singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontFamily = bodyFamily, fontWeight = FontWeight.Normal,
                        fontSize = 15.sp, lineHeight = 24.sp, color = colors.onSurface),
                    cursorBrush = SolidColor(colors.onSurfaceVariant),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { openAddress() }),
                    decorationBox = { field -> Box {
                        if (address.isBlank()) Text("搜索或输入网址", fontFamily = bodyFamily,
                            fontSize = 15.sp, lineHeight = 24.sp, color = muted)
                        field()
                    } })
                IconButton(::openAddress, enabled = address.isNotBlank(),
                    modifier = Modifier.size(44.dp).chatPressFeedback().semantics { contentDescription = "打开地址" }) {
                    LineIcon("arrow-right", Modifier.size(19.dp),
                        if (address.isNotBlank()) colors.onSurfaceVariant else muted.copy(alpha = .45f))
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth().padding(start = 2.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("打开", Modifier.weight(1f), fontFamily = titleFamily, fontSize = 17.sp,
                fontWeight = FontWeight.Normal, color = colors.onBackground)
            Box {
                IconButton({ moreOpen = true }, Modifier.size(40.dp).chatPressFeedback()
                    .semantics { contentDescription = "更多工作区入口" }) {
                    LineIcon("more", Modifier.size(19.dp), colors.onSurfaceVariant)
                }
                DropdownMenu(moreOpen, { moreOpen = false }, containerColor = colors.surface, tonalElevation = 0.dp) {
                    DropdownMenuItem(leadingIcon = { LineIcon("image", Modifier.size(18.dp)) },
                        text = { Text("媒体库", fontSize = 14.sp) }, onClick = { moreOpen = false; onOpenTab(3) })
                }
            }
        }
        listOf(0 to "文件", 1 to "变更", 6 to "终端", 4 to "侧边聊天", 8 to "工作簿").chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (kind, title) ->
                    Surface(onClick = { onOpenTab(kind) }, modifier = Modifier.weight(1f).padding(vertical = 5.dp).chatPressFeedback(),
                        shape = RoundedCornerShape(24.dp), color = colors.surface,
                        tonalElevation = 0.dp, shadowElevation = 0.dp) {
                        Column(Modifier.fillMaxWidth().heightIn(min = 88.dp).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            LineIcon(workspaceTabIcon(kind), Modifier.size(19.dp), colors.onSurfaceVariant)
                            Text(title, fontFamily = titleFamily, fontWeight = FontWeight.Normal, fontSize = 17.sp,
                                color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
