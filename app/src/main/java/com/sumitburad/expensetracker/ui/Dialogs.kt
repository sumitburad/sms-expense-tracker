package com.sumitburad.expensetracker.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sumitburad.expensetracker.data.Source
import com.sumitburad.expensetracker.data.Txn
import com.sumitburad.expensetracker.parse.Categories
import com.sumitburad.expensetracker.parse.TxnType
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun AddEntryDialog(
    onDismiss: () -> Unit,
    onSave: (TxnType, Long, String, String, Long) -> Unit,
) {
    val context = LocalContext.current
    var type by remember { mutableStateOf(TxnType.DEBIT) }
    var amount by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(Categories.OTHER) }
    var note by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var picking by remember { mutableStateOf(false) }
    val paise = parseRupees(amount)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add an entry") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = type == TxnType.DEBIT, onClick = {
                        type = TxnType.DEBIT; category = Categories.OTHER
                    })
                    Text("Spent")
                    RadioButton(selected = type == TxnType.CREDIT, onClick = {
                        type = TxnType.CREDIT; category = Categories.OTHER_INCOME
                    })
                    Text("Received")
                }
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                    label = { Text("Amount in ₹") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("What was it for?") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) { Text("Category: $category") }
                OutlinedButton(onClick = {
                    DatePickerDialog(context, { _, y, m, d -> date = LocalDate.of(y, m + 1, d) },
                        date.year, date.monthValue - 1, date.dayOfMonth).apply {
                        datePicker.maxDate = System.currentTimeMillis()
                    }.show()
                }, modifier = Modifier.fillMaxWidth()) { Text("Date: ${date.format(dayTitle)}") }
            }
        },
        confirmButton = {
            TextButton(enabled = paise != null, onClick = {
                val ts = date.atTime(if (date == LocalDate.now()) LocalTime.now() else LocalTime.NOON)
                    .atZone(zone).toInstant().toEpochMilli()
                onSave(type, paise!!, category, note, ts)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (picking) {
        CategoryPicker(type = type, current = category, onPick = { category = it; picking = false }, onDismiss = { picking = false })
    }
}

@Composable
fun EditTxnDialog(
    txn: Txn,
    onDismiss: () -> Unit,
    onSave: (Txn, Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    var category by remember { mutableStateOf(txn.category) }
    var note by remember { mutableStateOf(txn.note ?: "") }
    var excluded by remember { mutableStateOf(txn.excluded) }
    var applyAll by remember { mutableStateOf(true) }
    var picking by remember { mutableStateOf(false) }
    var showSms by remember { mutableStateOf(false) }
    val time = Instant.ofEpochMilli(txn.timestamp).atZone(zone)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    (if (txn.type == TxnType.CREDIT) "+" else "−") + money(txn.amountPaise),
                    color = if (txn.type == TxnType.CREDIT) IncomeGreen else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
                Text(txn.displayName, style = MaterialTheme.typography.bodyLarge)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    listOfNotNull(
                        "${time.toLocalDate().format(dayTitle)}, ${time.toLocalTime().format(timeOnly)}",
                        txn.bank,
                        txn.account?.let { "Account ••$it" },
                        txn.channel.name.takeIf { txn.source == Source.SMS },
                        txn.refNo?.let { "Ref $it" },
                        txn.balancePaise?.let { "Balance after: ${money(it)}" },
                    ).joinToString("\n"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) { Text("Category: $category") }
                if (txn.merchantKey != null && category != txn.category) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = applyAll, onCheckedChange = { applyAll = it })
                        Text("Use this category for every payment to ${txn.counterparty}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") }, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Leave out of totals", style = MaterialTheme.typography.bodyMedium)
                        Text("For transfers between your own accounts", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = excluded, onCheckedChange = { excluded = it })
                }
                if (txn.smsBody != null) {
                    TextButton(onClick = { showSms = !showSms }) { Text(if (showSms) "Hide the SMS" else "Show the SMS") }
                    if (showSms) {
                        Text("${txn.smsSender}\n${txn.smsBody}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(txn.copy(category = category, note = note.ifBlank { null }, excluded = excluded),
                    applyAll && category != txn.category)
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (txn.source == Source.MANUAL) TextButton(onClick = onDelete) { Text("Delete") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )

    if (picking) {
        CategoryPicker(type = txn.type, current = category, onPick = { category = it; picking = false }, onDismiss = { picking = false })
    }
}

@Composable
fun CategoryPicker(type: TxnType, current: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pick a category") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(Categories.forType(type)) { c ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(c) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = c == current, onClick = { onPick(c) })
                        Text(c)
                    }
                    HorizontalDivider()
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
