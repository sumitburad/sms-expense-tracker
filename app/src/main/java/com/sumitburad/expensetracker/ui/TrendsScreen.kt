@file:OptIn(ExperimentalMaterial3Api::class)

package com.sumitburad.expensetracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sumitburad.expensetracker.data.Txn
import com.sumitburad.expensetracker.parse.TxnType
import java.time.YearMonth

@Composable
fun TrendsScreen(txns: List<Txn>, modifier: Modifier = Modifier) {
    val now = YearMonth.now()
    val months = (5 downTo 0).map { now.minusMonths(it.toLong()) }
    val perMonth = months.map { m -> m to txns.inMonth(m).totals() }
    val spendMonths = perMonth.filter { it.second.expense > 0 }
    val avgSpend = if (spendMonths.isEmpty()) 0L else spendMonths.sumOf { it.second.expense } / spendMonths.size

    val sixMonthTxns = txns.filter { it.month() >= months.first() }
    val topCategories = sixMonthTxns.expenseByCategory().take(6).map { it.first }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val category = picked ?: topCategories.firstOrNull()

    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Last 6 months", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text("You spend about ${money(avgSpend)} a month on average.", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))
        Legend()
        Spacer(Modifier.height(8.dp))
        PairedBars(
            labels = months.map { it.format(monthShort) },
            first = perMonth.map { it.second.income },
            second = perMonth.map { it.second.expense },
        )
        Spacer(Modifier.height(8.dp))
        perMonth.reversed().forEach { (m, t) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(m.format(monthTitle), style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${money(t.expense)} spent · ${if (t.net >= 0) "saved" else "short"} ${money(kotlin.math.abs(t.net))}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (t.net >= 0) MaterialTheme.colorScheme.onSurface else ExpenseRed
                )
            }
        }

        if (category != null) {
            Spacer(Modifier.height(24.dp))
            Text("Spending by category", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                topCategories.forEach { c ->
                    FilterChip(selected = c == category, onClick = { picked = c }, label = { Text(c) })
                }
            }
            Spacer(Modifier.height(8.dp))
            val values = months.map { m ->
                txns.inMonth(m).counted().filter { it.type == TxnType.DEBIT && it.category == category }.sumOf { it.amountPaise }
            }
            PairedBars(labels = months.map { it.format(monthShort) }, first = null, second = values)
            val last = values.last()
            val prev = values.dropLast(1).filter { it > 0 }
            if (prev.isNotEmpty()) {
                val avg = prev.sum() / prev.size
                val change = if (avg == 0L) 0 else ((last - avg) * 100 / avg).toInt()
                Text(
                    when {
                        change > 10 -> "$category this month is $change% above your usual ${money(avg)}."
                        change < -10 -> "$category this month is ${-change}% below your usual ${money(avg)}."
                        else -> "$category this month is close to your usual ${money(avg)}."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun Legend() {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        LegendDot(IncomeGreen, "Income")
        LegendDot(ExpenseRed, "Spent")
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Canvas(Modifier.size(10.dp)) { drawCircle(color) }
        Spacer(Modifier.size(6.dp))
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

/** Simple bar chart. [first] is drawn green beside [second] in red; pass null for one series. */
@Composable
private fun PairedBars(labels: List<String>, first: List<Long>?, second: List<Long>) {
    val max = (listOfNotNull(first?.maxOrNull(), second.maxOrNull()).maxOrNull() ?: 0L).coerceAtLeast(1L)
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    Column {
        Box(Modifier.fillMaxWidth().height(160.dp)) {
            Canvas(Modifier.fillMaxWidth().height(160.dp)) {
                val n = labels.size
                val slot = size.width / n
                val bars = if (first == null) 1 else 2
                val barW = slot * 0.6f / bars
                drawLine(gridColor, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 2f)
                for (i in 0 until n) {
                    val left = i * slot + slot * 0.2f
                    val series = listOfNotNull(first?.get(i)?.let { it to IncomeGreen }, second[i] to ExpenseRed)
                    series.forEachIndexed { j, (v, c) ->
                        val h = size.height * (v.toFloat() / max)
                        drawRoundRect(
                            color = c,
                            topLeft = Offset(left + j * barW, size.height - h),
                            size = Size(barW * 0.9f, h),
                            cornerRadius = CornerRadius(6f, 6f)
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, l ->
                Column(Modifier.weight(1f), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                    Text(l, style = MaterialTheme.typography.labelSmall)
                    if (first == null) Text(moneyShort(second[i]), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
