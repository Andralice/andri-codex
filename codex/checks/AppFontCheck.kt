package com.codexserver.mobile

import androidx.compose.material3.Typography
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class AppFontCheck {
    @Test fun fixedUiTypographyDoesNotDependOnOldSavedPreferences() {
        assertEquals(Typography(), appTypography())
        val source = File("app/src/main/java/com/codexserver/mobile/AppTypography.kt").readText()
        assertFalse(source.contains("getSharedPreferences("))
        assertTrue(source.contains("Typeface.create(\"sans-serif\""))
        assertTrue(source.contains("Typeface.DEFAULT"))
    }

    @Test fun oldFontSettingsStayRemoved() {
        val main = File("app/src/main/java/com/codexserver/mobile/MainActivity.kt").readText()
        assertFalse(main.contains("FontSettingsDialog"))
        assertFalse(File("app/src/main/java/com/codexserver/mobile/AppFont.kt").exists())
        assertFalse(File("app/src/main/java/com/codexserver/mobile/FontSettings.kt").exists())
    }
}
