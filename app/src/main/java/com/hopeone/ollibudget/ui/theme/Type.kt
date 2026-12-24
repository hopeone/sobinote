package com.hopeone.ollibudget.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.hopeone.ollibudget.R

// 시스템 글꼴 대신 앱에 포함한 파일을 굵기별로 사용한다. 글자 크기는 기존 sp 설정을 따른다.
internal val Pretendard = FontFamily(
    Font(R.font.pretendard_regular, FontWeight.Normal),
    Font(R.font.pretendard_medium, FontWeight.Medium),
    Font(R.font.pretendard_bold, FontWeight.Bold),
)

// 제목·거래 내용·저장 시각의 공통 글씨 크기와 줄 높이
private val base = Typography(
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
)

// 기존 크기·줄 높이·굵기는 유지하고 Material 3의 모든 기본 스타일에서 글꼴만 바꾼다.
val Typography = base.copy(
    displayLarge = base.displayLarge.copy(fontFamily = Pretendard),
    displayMedium = base.displayMedium.copy(fontFamily = Pretendard),
    displaySmall = base.displaySmall.copy(fontFamily = Pretendard),
    headlineLarge = base.headlineLarge.copy(fontFamily = Pretendard),
    headlineMedium = base.headlineMedium.copy(fontFamily = Pretendard),
    headlineSmall = base.headlineSmall.copy(fontFamily = Pretendard),
    titleLarge = base.titleLarge.copy(fontFamily = Pretendard),
    titleMedium = base.titleMedium.copy(fontFamily = Pretendard),
    titleSmall = base.titleSmall.copy(fontFamily = Pretendard),
    bodyLarge = base.bodyLarge.copy(fontFamily = Pretendard),
    bodyMedium = base.bodyMedium.copy(fontFamily = Pretendard),
    bodySmall = base.bodySmall.copy(fontFamily = Pretendard),
    labelLarge = base.labelLarge.copy(fontFamily = Pretendard),
    labelMedium = base.labelMedium.copy(fontFamily = Pretendard),
    labelSmall = base.labelSmall.copy(fontFamily = Pretendard)
)
