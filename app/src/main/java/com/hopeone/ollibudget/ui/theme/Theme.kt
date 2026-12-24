package com.hopeone.ollibudget.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// 화면 좌우 여백, 카드 간격·모서리와 금액 표시 범위를 여기서 조절한다.
internal object BudgetStyle {
    val margin = 16.dp
    val gap = 10.dp
    val card = RoundedCornerShape(16.dp)
    val amountMin = 14.sp
    val summaryMax = 22.sp
    val entryMax = 16.sp
}

// 차콜 테마에서 사용하는 골드 색상이다.
internal val BudgetGold = Color(0xFFE8BF68)

// 등록 양식의 배경색은 현재 테마의 표면 밝기에 맞춰 적용한다.
internal val ColorScheme.registrationFieldBackground: Color
    get() = if (surface.luminance() < 0.5f) Color(0xFF333333) else AppColors.Background

private val Charcoal = darkColorScheme(
    primary = BudgetGold,
    surfaceVariant = Color(0xFF302B24),
    outlineVariant = Color(0xFF443E35),
    primaryContainer = Color(0xFF302B24),
    onPrimaryContainer = BudgetGold,
    onPrimary = Color(0xFF281B05),
    background = Color(0xFF181818),
    surface = Color(0xFF222222),
    surfaceContainer = Color(0xFF2B2823),
    onBackground = Color(0xFFF5F1E8),
    onSurface = Color(0xFFF5F1E8)
)

// Color.kt의 공통 색상이 홈, 달력, 분석, 설정과 입력 양식에 함께 적용된다.
private val Light = lightColorScheme(
    primary = AppColors.PrimaryBrown,
    onPrimary = Color.White,
    primaryContainer = AppColors.ActivePill,
    onPrimaryContainer = AppColors.PrimaryBrown,
    secondary = AppColors.PrimaryBrown,
    secondaryContainer = AppColors.ActivePill,
    onSecondaryContainer = AppColors.PrimaryBrown,
    background = AppColors.Background,
    onBackground = AppColors.TextPrimary,
    surface = AppColors.Surface,
    onSurface = AppColors.TextPrimary,
    surfaceVariant = AppColors.SandHeader,
    onSurfaceVariant = AppColors.TextSecondary,
    surfaceContainerLowest = AppColors.Surface,
    surfaceContainerLow = AppColors.Surface,
    surfaceContainer = AppColors.Background,
    surfaceContainerHigh = AppColors.SandHeader,
    surfaceContainerHighest = AppColors.ActivePill,
    outline = AppColors.TextSecondary,
    outlineVariant = AppColors.Border,
    error = AppColors.Expense
)

@Composable
fun OlliBudgetTheme(darkTheme: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) Charcoal else Light, typography = Typography,
        shapes = androidx.compose.material3.Shapes(medium = BudgetStyle.card), content = content)
}
