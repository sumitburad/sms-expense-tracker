@file:OptIn(ExperimentalMaterial3Api::class)

package com.sumitburad.expensetracker.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.sumitburad.expensetracker.data.Repository
import com.sumitburad.expensetracker.data.Txn
import kotlinx.coroutines.launch
import java.time.YearMonth

private enum class Tab(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Filled.Home),
    Transactions("Transactions", Icons.AutoMirrored.Filled.List),
    Trends("Trends", Icons.Filled.BarChart),
    Budgets("Budgets", Icons.Filled.Savings),
}

private const val PREFS = "app"
private const val KEY_ONBOARDED = "onboarded"

private fun hasSmsPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

@Composable
fun App() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val repo = remember { Repository.get(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var onboarded by remember { mutableStateOf(prefs.getBoolean(KEY_ONBOARDED, false)) }
    var smsAllowed by remember { mutableStateOf(hasSmsPermission(context)) }
    var importing by remember { mutableStateOf(false) }

    fun runImport() {
        if (!hasSmsPermission(context) || importing) return
        importing = true
        scope.launch {
            val added = runCatching { repo.importInbox() }.getOrDefault(0)
            importing = false
            snackbar.showSnackbar(
                if (added == 0) "No new bank or UPI messages found" else "Added $added transactions from your SMS"
            )
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        smsAllowed = result[Manifest.permission.READ_SMS] == true
        prefs.edit().putBoolean(KEY_ONBOARDED, true).apply()
        onboarded = true
        if (smsAllowed) runImport()
    }

    LaunchedEffect(Unit) {
        repo.refresh()
        if (onboarded && smsAllowed && repo.txns.value.isEmpty()) runImport()
    }

    if (!onboarded) {
        Onboarding(
            onAllow = {
                permissionLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
            },
            onSkip = {
                prefs.edit().putBoolean(KEY_ONBOARDED, true).apply()
                onboarded = true
            }
        )
        return
    }

    val txns by repo.txns.collectAsState()
    val budgets by repo.budgets.collectAsState()
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Txn?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (tab == Tab.Home) "Expense Tracker" else tab.label) },
                actions = {
                    if (smsAllowed) {
                        IconButton(onClick = { runImport() }, enabled = !importing) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Scan SMS again")
                        }
                    } else {
                        IconButton(onClick = {
                            permissionLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
                        }) { Icon(Icons.Filled.Refresh, contentDescription = "Allow SMS reading") }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(t.icon, contentDescription = null) },
                        label = { Text(t.label) }
                    )
                }
            }
        },
        floatingActionButton = {
            if (tab == Tab.Home || tab == Tab.Transactions) {
                FloatingActionButton(onClick = { showAdd = true }) {
                    Icon(Icons.Filled.Add, contentDescription = "Add a cash entry")
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        val modifier = Modifier.padding(padding).fillMaxSize()
        when (tab) {
            Tab.Home -> HomeScreen(
                txns = txns, budgets = budgets, month = month, onMonth = { month = it },
                importing = importing, smsAllowed = smsAllowed, onOpen = { editing = it },
                onSeeAll = { tab = Tab.Transactions }, modifier = modifier
            )
            Tab.Transactions -> TransactionsScreen(txns = txns, month = month, onMonth = { month = it }, onOpen = { editing = it }, modifier = modifier)
            Tab.Trends -> TrendsScreen(txns = txns, modifier = modifier)
            Tab.Budgets -> BudgetsScreen(
                txns = txns, budgets = budgets, month = month, onMonth = { month = it },
                onSetBudget = { cat, amt -> scope.launch { repo.setBudget(cat, amt) } },
                modifier = modifier
            )
        }
    }

    if (showAdd) {
        AddEntryDialog(
            onDismiss = { showAdd = false },
            onSave = { type, amount, category, note, ts ->
                showAdd = false
                scope.launch { repo.addManual(type, amount, category, note, ts) }
            }
        )
    }
    editing?.let { t ->
        EditTxnDialog(
            txn = t,
            onDismiss = { editing = null },
            onSave = { updated, applyAll ->
                editing = null
                scope.launch { repo.save(updated, applyAll) }
            },
            onDelete = {
                editing = null
                scope.launch { repo.delete(t.id) }
            }
        )
    }
}

/** Google Play asks for a clear notice before the SMS permission prompt. */
@Composable
private fun Onboarding(onAllow: () -> Unit, onSkip: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(32.dp))
        Text("Track your money from your bank SMS", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(
            "This app reads the SMS your bank, card and UPI apps send, so it can list your income and " +
                "expenses, sort them into categories and show your trends.",
            style = MaterialTheme.typography.bodyLarge
        )
        Text("How your messages are used", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            "• Only messages about money (debits, credits, card spends, UPI payments) are kept.\n" +
                "• Personal messages and OTPs are skipped and never stored.\n" +
                "• Everything stays on this phone. Nothing is uploaded.\n" +
                "• You can turn off SMS access any time in Android settings.",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(8.dp))
        Button(onClick = onAllow, modifier = Modifier.fillMaxWidth()) { Text("Allow SMS reading") }
        OutlinedButton(onClick = onSkip, modifier = Modifier.fillMaxWidth()) { Text("Not now, I'll add entries myself") }
    }
}
