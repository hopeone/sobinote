package com.hopeone.ollibudget

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

internal enum class EntryPickerField(val title: Int, val managementSection: Int) {
    CATEGORY(R.string.entry_category, 0),
    PAYMENT(R.string.entry_payment, 1),
    VENDOR(R.string.entry_vendor, 2)
}

@Composable
internal fun EntrySelectionRow(
    label: String, value: String, enabled: Boolean, active: Boolean,
    picker: Boolean = false, open: () -> Unit
) {
    val palette = MaterialTheme.colorScheme
    // 행 전체를 터치 영역으로 사용하며 긴 값은 필요한 만큼 높이를 늘린다.
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = open)
        .heightIn(min = CompactFieldHeight).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        // 화살표가 값의 오른쪽 기준선을 밀지 않도록 항목명과 묶는다.
        Row(Modifier.width(EntryLabelWidth), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium,
                color = if (active) palette.primary else palette.onSurfaceVariant)
            if (picker) Icon(painterResource(R.drawable.ic_budget_expand), null,
                Modifier.size(18.dp), tint = palette.onSurfaceVariant)
        }
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
            color = palette.onSurface, textAlign = TextAlign.End)
    }
    EntryDivider(active)
}

// 선택·입력 행의 구분선 굵기와 포커스 색상은 여기서 조정한다.
@Composable
internal fun EntryDivider(active: Boolean) {
    val palette = MaterialTheme.colorScheme
    HorizontalDivider(thickness = if (active) 1.dp else 0.5.dp,
        color = if (active) palette.primary else palette.outlineVariant)
}

@Composable
internal fun EntrySelectionPanel(
    field: EntryPickerField, options: List<Pair<Long, String>>, selected: Long?,
    close: () -> Unit, manage: () -> Unit, modifier: Modifier = Modifier,
    select: (Long?) -> Unit
) {
    val palette = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth(), color = palette.surfaceContainerLow) {
        Column {
            // 화면 하단에 고정되는 선택 패널의 제목과 48dp 편집·닫기 동작이다.
            Surface(color = palette.surfaceContainerHighest) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(field.title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    BudgetIconButton(R.drawable.ic_budget_edit, R.string.entry_edit_options, action = manage)
                    BudgetIconButton(R.drawable.ic_budget_close, R.string.entry_close_panel, action = close)
                }
            }
            val choices = listOf(null to stringResource(R.string.entry_no_selection)) + options
            // 4열을 유지하며 이름은 줄바꿈하고, 항목이 많으면 그리드만 스크롤한다.
            key(field) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    items(choices, key = { it.first ?: 0L }) { (id, name) ->
                        val isSelected = id == selected
                        Box(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                .background(if (isSelected) palette.primaryContainer else palette.surfaceContainerLow)
                                .border(0.5.dp, palette.outlineVariant)
                                .clickable(role = Role.Button) { select(id) }
                                .semantics { this.selected = isSelected }
                                .padding(horizontal = 4.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                name, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                                color = if (isSelected) palette.onPrimaryContainer else palette.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}
