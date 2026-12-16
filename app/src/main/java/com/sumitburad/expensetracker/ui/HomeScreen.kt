package com.sumitburad.expensetracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sumitburad.expensetracker.data.Txn
import java.time.YearMonth

@Composable
fun HomeScreen(
    txns: List<Txn>,
    budgets: Map<String, Long>,
    month: YearMonth,
    onMonth: (YearMonth) -> Unit,
    importing: Boolean,
    smsAllowed: Boolean,
    onOpen: (Txn) -> Unit,
    onSeeAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val monthTxns = txns.inMonth(month)
    val totals = monthTxns.totals()
    val byCategory = monthTxns.expenseByCategory()
    val overBudget = byCategory.mapNotNull { (cat, spent) ->
        budgets[cat]?.let { limit -> if (spent >= limit * 8 / 10) Triple(cat, spent, limit) else null }
    }

    LazyColumn(modifier = modifier, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp)) {
        item { MonthSwitcher(month, onMonth, Modifier.padding(horizontal = 8.dp)) }
        if (importing) {
            item {
                Column(Modifier.padding(16.dp)) {
                    Text("Reading your bank SMS…", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        }
        item {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SummaryCard("Income", totals.income, IncomeGreen, Modifier.weight(1f))
                SummaryCard("Spent", totals.expense, ExpenseRed, Modifier.weight(1f))
                SummaryCard("Saved", totals.net, if (totals.net >= 0) IncomeGreen else ExpenseRed, Modifier.weight(1f))
            }
        }
        if (txns.isEmpty() && !importing) {
            item {
                Text(
                    if (smsAllowed) "No bank or UPI messages found yet. Tap + to add a cash entry."
                    else "SMS reading is off. Tap the refresh button above to allow it, or tap + to add entries yourself.",
                    modifier = Modifier.padding(24.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        if (overBudget.isNotEmpty()) {
            item { SectionTitle("Budget alerts") }
            items(overBudget) { (cat, spent, limit) ->
                val over = spent > limit
                Text(
                    if (over) "$cat: ${money(spent - limit)} over your ${money(limit)} budget"
                    else "$cat: ${money(spent)} of ${money(limit)} used",
                    color = if (over) ExpenseRed else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
        }
        if (byCategory.isNotEmpty()) {
            item { SectionTitle("Where the money went") }
            val top = byCategory.first().second.coerceAtLeast(1)
            items(byCategory) { (cat, amount) ->
                Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(cat, style = MaterialTheme.typography.bodyMedium)
                        Text(money(amount), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { amount.toFloat() / top },
                        modifier = Modifier.fillMaxWidth().height(6.dp)
                    )
                }
            }
        }
        if (monthTxns.isNotEmpty()) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Latest", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = onSeeAll) { Text("See all") }
                }
            }
            items(monthTxns.take(8), key = { it.id }) { TxnRow(it) { onOpen(it) } }
        }
    }
}

@Composable
private fun SummaryCard(label: String, amount: Long, color: Color, modifier: Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors()) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(
                (if (amount < 0) "−" else "") + moneyShort(kotlin.math.abs(amount)),
                style = MaterialTheme.typography.titleMedium,
                color = color,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp)
    )
}

