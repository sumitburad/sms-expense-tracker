@file:OptIn(ExperimentalMaterial3Api::class)

package com.sumitburad.expensetracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sumitburad.expensetracker.data.Txn
import com.sumitburad.expensetracker.parse.TxnType
import java.time.YearMonth

private enum class Filter(val label: String) { All("All"), Spent("Spent"), Income("Income") }

@Composable
fun TransactionsScreen(
    txns: List<Txn>,
    month: YearMonth,
    onMonth: (YearMonth) -> Unit,
    onOpen: (Txn) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(Filter.All) }

    val shown = txns.inMonth(month).filter { t ->
        when (filter) {
            Filter.All -> true
            Filter.Spent -> t.type == TxnType.DEBIT
            Filter.Income -> t.type == TxnType.CREDIT
        }
    }.filter { t ->
        query.isBlank() || listOfNotNull(t.counterparty, t.category, t.note, t.bank, t.account)
            .any { it.contains(query.trim(), ignoreCase = true) }
    }
    val byDay = shown.groupBy { it.date() }.toSortedMap(compareByDescending { it })

    Column(modifier) {
        MonthSwitcher(month, onMonth, Modifier.padding(horizontal = 8.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search name, category or bank") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        )
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Filter.entries.forEach { f ->
                FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
            }
        }
        val totals = shown.totals()
        Text(
            "In ${money(totals.income)}  ·  Out ${money(totals.expense)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
            if (shown.isEmpty()) {
                item { Text("Nothing here for this month.", modifier = Modifier.padding(24.dp)) }
            }
            byDay.forEach { (day, list) ->
                item(key = "h$day") {
                    val dayTotals = list.totals()
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(day.format(dayTitle), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        if (dayTotals.expense > 0) {
                            Text("Spent ${money(dayTotals.expense)}", style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    HorizontalDivider()
                }
                items(list, key = { it.id }) { TxnRow(it) { onOpen(it) } }
            }
        }
    }
}
