package com.codexserver.mobile

import android.graphics.Typeface
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily

internal fun appTypography(): Typography = Typography()

@Composable
internal fun rememberChatBodyTypeface(medium: Boolean = false): Typeface {
    val context = LocalContext.current
    return remember(context, medium) {
        val regular = runCatching { androidx.core.content.res.ResourcesCompat.getFont(context, R.font.chat_sans_regular) }
            .getOrNull() ?: Typeface.create("sans-serif", Typeface.NORMAL) ?: Typeface.DEFAULT
        if (medium && android.os.Build.VERSION.SDK_INT >= 28) Typeface.create(regular, 500, false) else regular
    }
}

@Composable
internal fun rememberChatBodyFamily(): FontFamily = FontFamily(rememberChatBodyTypeface())

@Composable
internal fun rememberChatTitleFamily(): FontFamily {
    val context = LocalContext.current
    return remember(context) {
        FontFamily(runCatching { androidx.core.content.res.ResourcesCompat.getFont(context, R.font.chat_serif_regular) }
            .getOrNull() ?: Typeface.create("serif", Typeface.NORMAL) ?: Typeface.DEFAULT)
    }
}

@Composable
internal fun AppTheme(colorScheme: ColorScheme, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colorScheme, typography = remember { appTypography() }, content = content)
}
