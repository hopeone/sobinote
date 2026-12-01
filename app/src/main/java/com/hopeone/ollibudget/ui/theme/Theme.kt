package com.hopeone.ollibudget.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

// 기본 테마와 홈 카드 강조 테두리에 사용하는 골드 색상이다.
internal val BudgetGold = Color(0xFFE8BF68)

// 등록 양식의 중립 회색은 현재 테마의 표면 밝기에 맞춰 적용한다.
internal val ColorScheme.registrationFieldBackground: Color
    get() = if (surface.luminance() < 0.5f) Color(0xFF333333) else Color(0xFFF0F0F0)

private val Charcoal = darkColorScheme(
    primary = BudgetGold,
    onPrimary = Color(0xFF281B05),
    background = Color(0xFF181818),
    surface = Color(0xFF222222),
    surfaceContainer = Color(0xFF2B2823),
    onBackground = Color(0xFFF5F1E8),
    onSurface = Color(0xFFF5F1E8)
)

private val Light = lightColorScheme(primary = Color(0xFF765500))

@Composable
fun OlliBudgetTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) Charcoal else Light, typography = Typography, content = content)
}
