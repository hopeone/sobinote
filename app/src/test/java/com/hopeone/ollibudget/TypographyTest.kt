package com.hopeone.ollibudget

import com.hopeone.ollibudget.ui.theme.Pretendard
import com.hopeone.ollibudget.ui.theme.Typography
import org.junit.Assert.assertSame
import org.junit.Test

class TypographyTest {
    @Test fun allMaterialStylesUseBundledPretendard() {
        with(Typography) {
            listOf(
                displayLarge, displayMedium, displaySmall,
                headlineLarge, headlineMedium, headlineSmall,
                titleLarge, titleMedium, titleSmall,
                bodyLarge, bodyMedium, bodySmall,
                labelLarge, labelMedium, labelSmall
            ).forEach { assertSame(Pretendard, it.fontFamily) }
        }
    }
}
