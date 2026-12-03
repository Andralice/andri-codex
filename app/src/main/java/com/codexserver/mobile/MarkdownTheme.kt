package com.codexserver.mobile

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import org.json.JSONObject

/** Conversation palette; settings/workspace use their own light tokens. */
internal class MarkdownTheme(val dark: Boolean, val tokens: JSONObject) {
    fun color(name: String) = Color(android.graphics.Color.parseColor(tokens.getString(name)))
    val page get() = color("page")
    val control get() = color("surface")
    val userBubble get() = color("bubble")
    val code get() = color("inlineBg")
    val text get() = color("text")
    val secondary get() = color("secondary")
    val muted get() = color("muted")
    val rule get() = color("rule")
    val failure get() = color("failure")
}

@Composable
internal fun rememberMarkdownTheme(dark: Boolean = isSystemInDarkTheme()): MarkdownTheme {
    return rememberPageTheme(dark, "light")
}

@Composable
internal fun rememberWorkspaceTheme(dark: Boolean = isSystemInDarkTheme()): MarkdownTheme {
    return rememberPageTheme(dark, "workspaceLight")
}

@Composable
private fun rememberPageTheme(dark: Boolean, lightSection: String): MarkdownTheme {
    val context = LocalContext.current
    val themes = remember(context) {
        context.assets.open("markdown/theme.json").bufferedReader().use { JSONObject(it.readText()) }
    }
    return remember(themes, dark, lightSection) {
        MarkdownTheme(dark, themes.getJSONObject(if (dark) "dark" else lightSection))
    }
}

internal val LocalMarkdownChatTheme = staticCompositionLocalOf<MarkdownTheme?> { null }

internal fun MarkdownTheme.chatColorScheme(light: ColorScheme): ColorScheme = if (!dark) light else
    darkColorScheme(primary = color("focus"), onPrimary = page, background = page, onBackground = text,
        surface = control, onSurface = text, surfaceVariant = userBubble, onSurfaceVariant = secondary,
        secondary = color("link"), primaryContainer = userBubble, onPrimaryContainer = text,
        secondaryContainer = userBubble, onSecondaryContainer = text, error = failure,
        outline = rule, outlineVariant = rule, surfaceTint = Color.Transparent)
