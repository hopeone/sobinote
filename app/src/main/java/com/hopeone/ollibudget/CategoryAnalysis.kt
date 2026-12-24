package com.hopeone.ollibudget

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hopeone.ollibudget.data.*
import com.hopeone.ollibudget.ui.theme.AppColors
import java.math.BigInteger
import java.time.YearMonth
import java.util.Locale

// 이름이 같은 분류와 삭제된 분류를 구별하도록 거래에 저장된 ID로 묶는다.
internal data class CategoryAmount(val id: Long?, val amount: BigInteger, val rows: List<BudgetEntry>)

internal fun categoryAmounts(entries: List<BudgetEntry>, month: YearMonth, type: TransactionType): List<CategoryAmount> {
    val days = month.atDay(1).toEpochDay()..month.atEndOfMonth().toEpochDay()
    return entries.filter { it.day in days && it.type == type.code }
        .groupBy { it.categoryId }
        .map { (id, rows) -> CategoryAmount(id, rows.sumOf { it.amount.toBigInteger() }, rows) }
        .sortedByDescending { it.amount }
}

// 여섯 번째 조각만 나머지 합계로 만들고 상세 목록에는 모든 분류를 보존한다.
internal fun donutAmounts(ranked: List<CategoryAmount>): List<BigInteger> {
    val top = ranked.take(5).map { it.amount }
    return if (ranked.size <= 5) top else top + ranked.drop(5).sumOf { it.amount }
}

private val earth = listOf(AppColors.Expense, Color(0xFFC98A4B), AppColors.PrimaryBrown,
    Color(0xFF5E7F6B), AppColors.Income, Color(0xFFD6CEBE))

@Composable
private fun CategoryDot(index: Int) {
    Spacer(Modifier.size(10.dp).background(earth[index.coerceAtMost(5)], CircleShape))
}

@Composable
internal fun CategoryAnalysis(
    entries: List<BudgetEntry>, categories: List<Category>, methods: List<PaymentMethod>,
    month: YearMonth, more: () -> Unit
) {
    var type by rememberSaveable { mutableStateOf(TransactionType.PURCHASE) }
    val colors = MaterialTheme.colorScheme
    val figures = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold)
    val small = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
    val ranked = remember(entries, month, type) { categoryAmounts(entries, month, type) }
    val slices = remember(ranked) { donutAmounts(ranked) }
    val total = slices.fold(BigInteger.ZERO, BigInteger::add)
    val names = remember(categories) { categories.associate { it.id to (it.name + if (it.active) "" else " (삭제됨)") } }
    fun label(row: CategoryAmount) = names[row.id] ?: "미분류"
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).selectableGroup().background(colors.surface, CircleShape).padding(3.dp)) {
            listOf(TransactionType.SALES, TransactionType.PURCHASE).forEach { option ->
                val active = type == option
                Box(Modifier.weight(1f).background(if (active) colors.primaryContainer else Color.Transparent, CircleShape)
                    .selectable(active, role = Role.Tab) { type = option }.heightIn(min = 48.dp),
                    contentAlignment = Alignment.Center) {
                    Text(option.label, color = if (active) colors.primary else colors.onSurfaceVariant,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
        TextButton(more) { Text("상세 통계") }
    }
    key(month, type) {
        var detail by remember { mutableStateOf<CategoryAmount?>(null) }
        LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                ReportCard {
                    if (ranked.isEmpty()) {
                        Text("내역이 없습니다", Modifier.fillMaxWidth().padding(vertical = 40.dp),
                            color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                    } else {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            // 총액이 길어지면 원 안의 텍스트 영역을 세로로 늘려 겹침을 막는다.
                            Box(Modifier.widthIn(max = 228.dp).fillMaxWidth().aspectRatio(1f),
                                contentAlignment = Alignment.Center) {
                                Canvas(Modifier.fillMaxSize().padding(16.dp)) {
                                    val stroke = Stroke(size.minDimension * 0.15f)
                                    drawCircle(colors.surfaceVariant, style = stroke)
                                    var start = -90f
                                    slices.forEachIndexed { i, amount ->
                                        val sweep = (360 * expenseShare(amount, total)).toFloat()
                                        if (sweep > 0f) drawArc(earth[i], start, sweep, false, style = stroke)
                                        start += sweep
                                    }
                                }
                                Column(Modifier.fillMaxWidth(0.63f).verticalScroll(rememberScrollState()),
                                    horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("총 ${type.label}", style = small, color = colors.onSurfaceVariant)
                                    Text("${money(total)}원", style = figures, textAlign = TextAlign.Center)
                                }
                            }
                        }
                        FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            slices.indices.forEach { i ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CategoryDot(i)
                                    Text(if (i == 5) "기타" else label(ranked[i]), Modifier.padding(start = 5.dp), style = small)
                                }
                            }
                        }
                    }
                }
            }
            if (ranked.isNotEmpty()) item {
                ReportCard {
                    Text("카테고리별 ${type.label}", style = MaterialTheme.typography.titleMedium)
                    ranked.forEachIndexed { i, row ->
                        val share = expenseShare(row.amount, total)
                        Column(Modifier.fillMaxWidth().clickable { detail = row }.padding(vertical = 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CategoryDot(i)
                                Text(label(row), Modifier.weight(1f).padding(horizontal = 7.dp))
                                Column(Modifier.weight(1.25f), horizontalAlignment = Alignment.End) {
                                    Text("${money(row.amount)}원", style = figures, textAlign = TextAlign.End)
                                    Text("%.1f%%".format(Locale.KOREA, share * 100), style = small, color = colors.onSurfaceVariant)
                                }
                            }
                            Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp).background(colors.surfaceVariant, CircleShape)) {
                                Spacer(Modifier.fillMaxWidth(share.toFloat()).fillMaxHeight().background(earth[i.coerceAtMost(5)], CircleShape))
                            }
                        }
                    }
                }
            }
        }
        detail?.let { chosen ->
            AlertDialog(onDismissRequest = { detail = null },
                title = { Text("${month.year}년 ${month.monthValue}월 · ${label(chosen)}") },
                text = { Box(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                    EntryList(chosen.rows, categories, methods, edit = null)
                } },
                confirmButton = { TextButton({ detail = null }) { Text("닫기") } })
        }
    }
}
