package com.sumitburad.expensetracker.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sumitburad.expensetracker.data.Txn
import com.sumitburad.expensetracker.parse.Categories
import java.time.YearMonth

@Composable
fun BudgetsScreen(
    txns: List<Txn>,
    budgets: Map<String, Long>,
    month: YearMonth,
    onMonth: (YearMonth) -> Unit,
    onSetBudget: (String, Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spent = txns.inMonth(month).expenseByCategory().toMap()
    var editing by remember { mutableStateOf<String?>(null) }
    val rows = Categories.expense.sortedWith(
        compareByDescending<String> { budgets.containsKey(it) }.thenByDescending { spent[it] ?: 0L }
    )
    val totalBudget = budgets.values.sum()
    val totalSpentInBudgets = budgets.keys.sumOf { spent[it] ?: 0L }

    LazyColumn(modifier, contentPadding = PaddingValues(bottom = 32.dp)) {
        item { MonthSwitcher(month, onMonth, Modifier.padding(horizontal = 8.dp)) }
        item {
            Text(
                if (totalBudget == 0L) "Tap a category to set a monthly limit."
                else "${money(totalSpentInBudgets)} of ${money(totalBudget)} used across your budgets.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
        items(rows) { cat ->
            val limit = budgets[cat]
            val used = spent[cat] ?: 0L
            Column(
                Modifier.fillMaxWidth().clickable { editing = cat }.padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(cat, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (limit == null) (if (used > 0) money(used) else "No limit")
                        else "${money(used)} / ${money(limit)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (limit != null && used > limit) ExpenseRed else MaterialTheme.colorScheme.onSurface
                    )
                }
                if (limit != null) {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { (used.toFloat() / limit).coerceIn(0f, 1f) },
                        color = if (used > limit) ExpenseRed else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth().height(6.dp)
                    )
                }
            }
        }
    }

    editing?.let { cat ->
        var text by remember(cat) { mutableStateOf(budgets[cat]?.let { (it / 100).toString() } ?: "") }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Monthly limit for $cat") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                    label = { Text("Amount in ₹") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            },
            confirmButton = {
                TextButton(onClick = { onSetBudget(cat, parseRupees(text)); editing = null }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { onSetBudget(cat, null); editing = null }) { Text("Remove limit") }
            }
        )
    }
}
