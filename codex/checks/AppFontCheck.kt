package com.codexserver.mobile

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.*
import org.junit.Test

class AppFontCheck {
    @Test fun selectedFontPersistsForEveryChoiceIncludingSystem() {
        for (font in AppFont.entries) {
            var stored: String? = null
            val selection = AppFontSelection({ stored }, { stored = it })
            selection.select(font)
            assertEquals(font, selection.selected)
            assertEquals(font, AppFontSelection({ stored }, { stored = it }).selected)
        }
    }

    @Test fun missingOrUnknownPreferenceUsesSystemWithoutRewritingStorage() {
        for (key in listOf(null, "", "removed-font", "NotoSerif")) {
            val selection = AppFontSelection({ key }, { fail("Reading settings must not write them") })
            assertEquals(AppFont.System, selection.selected)
        }
    }

    @Test fun duplicateSelectionDoesNotWriteAndChangingFontDoes() {
        val writes = mutableListOf<String>()
        val selection = AppFontSelection({ AppFont.NotoSerif.key }, writes::add)
        selection.select(AppFont.NotoSerif)
        assertTrue(writes.isEmpty())
        selection.select(AppFont.WenKai)
        selection.select(AppFont.System)
        assertEquals(listOf(AppFont.WenKai.key, AppFont.System.key), writes)
    }

    @Test fun previewChoicesHaveStableKeysAndIndependentFamilies() {
        assertEquals(listOf("system", "misans", "noto_sans_sc", "noto_serif_sc", "lxgw_wenkai_screen"),
            AppFont.entries.map { it.key })
        assertEquals(5, AppFont.entries.map { it.fontFamily }.toSet().size)
        for (font in AppFont.entries) assertEquals(font, AppFont.fromKey(font.key))
    }

    @Test fun everyMaterialTextRoleUsesTheSelectionAndKeepsExistingMetrics() {
        fun styles(value: Typography) = listOf(
            value.displayLarge, value.displayMedium, value.displaySmall,
            value.headlineLarge, value.headlineMedium, value.headlineSmall,
            value.titleLarge, value.titleMedium, value.titleSmall,
            value.bodyLarge, value.bodyMedium, value.bodySmall,
            value.labelLarge, value.labelMedium, value.labelSmall
        )
        for (font in AppFont.entries) {
            styles(Typography()).zip(styles(appTypography(font.fontFamily))).forEach { (base, actual) ->
                assertEquals(base.copy(fontFamily = font.fontFamily), actual)
            }
        }
    }

    @Test fun headingsUseTheSelectedFamilyAndSystemKeepsItsOriginalSerifHeadings() {
        assertEquals(FontFamily.Serif, AppFont.System.headingFontFamily)
        AppFont.entries.filter { it != AppFont.System }.forEach {
            assertSame(it.fontFamily, it.headingFontFamily)
        }
    }

    @Test fun sansAndSerifFamiliesHaveRealRegularAndBoldFaces() {
        for (choice in listOf(AppFont.MiSans, AppFont.NotoSans, AppFont.NotoSerif)) {
            val fonts = choice.fontFamily as FontListFontFamily
            assertEquals(listOf(FontWeight.Normal, FontWeight.Bold), fonts.fonts.map { it.weight })
        }
    }
}
