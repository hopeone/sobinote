package com.hopeone.ollibudget

import com.hopeone.ollibudget.ui.theme.registrationFieldBackground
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
import androidx.compose.ui.draw.clip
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
    shaded: Boolean = false, picker: Boolean = false, open: () -> Unit
) {
    // 라이트·다크 테마의 중립 음영, 양옆 여백과 활성 강조 테두리를 조정한다.
    val palette = MaterialTheme.colorScheme
    val dividerColor = if (active) palette.primary else palette.outlineVariant
    val dividerHeight = if (active) 2.dp else 1.dp
    val background = if (shaded) Modifier.clip(RegistrationFieldShape)
        .background(palette.registrationFieldBackground) else Modifier
    val activeBorder = if (shaded && active) Modifier.border(2.dp, palette.primary, RegistrationFieldShape) else Modifier
    Column(
        Modifier.fillMaxWidth().then(background).then(activeBorder)
            .clickable(enabled = enabled, role = Role.Button, onClick = open)
            .padding(horizontal = if (shaded) 12.dp else 0.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(label, Modifier.weight(0.3f), style = MaterialTheme.typography.bodyMedium)
            Column(Modifier.weight(0.7f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        value, Modifier.weight(1f).padding(vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End
                    )
                    if (picker) Icon(
                        painterResource(R.drawable.ic_budget_expand), contentDescription = null,
                        Modifier.padding(start = 6.dp).size(18.dp), tint = palette.onSurfaceVariant
                    )
                }
                if (!shaded) HorizontalDivider(thickness = dividerHeight, color = dividerColor)
            }
        }
    }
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
