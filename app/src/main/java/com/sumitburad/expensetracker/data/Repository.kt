package com.sumitburad.expensetracker.data

import android.content.Context
import android.provider.Telephony
import com.sumitburad.expensetracker.parse.Categorizer
import com.sumitburad.expensetracker.parse.Channel
import com.sumitburad.expensetracker.parse.SmsParser
import com.sumitburad.expensetracker.parse.TxnType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class Repository private constructor(private val context: Context) {

    private val db = Db(context)
    private val lock = Mutex()

    private val _txns = MutableStateFlow<List<Txn>>(emptyList())
    val txns: StateFlow<List<Txn>> = _txns.asStateFlow()

    private val _budgets = MutableStateFlow<Map<String, Long>>(emptyMap())
    val budgets: StateFlow<Map<String, Long>> = _budgets.asStateFlow()

    suspend fun refresh() = withContext(Dispatchers.IO) {
        _txns.value = db.allTxns()
        _budgets.value = db.budgets()
    }

    /** Reads bank, card and UPI SMS from the last [days] days. Returns how many new entries were added. */
    suspend fun importInbox(days: Int = 180): Int = withContext(Dispatchers.IO) {
        val since = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days.toLong())
        var added = 0
        lock.withLock {
            val learned = db.learnedRules()
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.TextBasedSmsColumns.ADDRESS, Telephony.TextBasedSmsColumns.BODY, Telephony.TextBasedSmsColumns.DATE),
                "${Telephony.TextBasedSmsColumns.DATE} >= ?",
                arrayOf(since.toString()),
                "${Telephony.TextBasedSmsColumns.DATE} ASC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val sender = c.getString(0) ?: continue
                    val body = c.getString(1) ?: continue
                    val date = c.getLong(2)
                    if (addFromSms(sender, body, date, learned)) added++
                }
            }
        }
        refresh()
        added
    }

    /** Called for each new SMS as it arrives. */
    suspend fun onSmsReceived(sender: String, body: String, date: Long) = withContext(Dispatchers.IO) {
        lock.withLock { addFromSms(sender, body, date, db.learnedRules()) }
        refresh()
    }

    private fun addFromSms(sender: String, body: String, date: Long, learned: Map<String, String>): Boolean {
        val key = "$sender|$date|${body.hashCode()}"
        if (db.hasSmsKey(key)) return false
        val parsed = SmsParser.parse(sender, body) ?: return false
        val merchantKey = SmsParser.merchantKey(parsed.counterparty)
        val category = Categorizer.categorize(parsed, body, merchantKey?.let { learned[it] })
        val txn = Txn(
            timestamp = date,
            type = parsed.type,
            amountPaise = parsed.amountPaise,
            account = parsed.account,
            bank = parsed.bank,
            channel = parsed.channel,
            counterparty = parsed.counterparty,
            merchantKey = merchantKey,
            refNo = parsed.refNo,
            balancePaise = parsed.balancePaise,
            category = category,
            note = null,
            excluded = false,
            source = Source.SMS,
            smsBody = body,
            smsSender = sender,
        )
        if (db.findDuplicate(txn) != null) return false
        return db.insert(txn, key) > 0
    }

    suspend fun addManual(type: TxnType, amountPaise: Long, category: String, note: String, timestamp: Long) =
        withContext(Dispatchers.IO) {
            db.insert(
                Txn(
                    timestamp = timestamp, type = type, amountPaise = amountPaise, account = null, bank = null,
                    channel = Channel.CASH, counterparty = null, merchantKey = null, refNo = null,
                    balancePaise = null, category = category, note = note.ifBlank { null }, excluded = false,
                    source = Source.MANUAL, smsBody = null, smsSender = null,
                ),
                smsKey = null
            )
            refresh()
        }

    suspend fun save(txn: Txn, applyToMerchant: Boolean) = withContext(Dispatchers.IO) {
        db.update(txn)
        if (applyToMerchant && txn.merchantKey != null) db.setCategoryForMerchant(txn.merchantKey, txn.category)
        refresh()
    }

    suspend fun delete(id: Long) = withContext(Dispatchers.IO) {
        db.delete(id)
        refresh()
    }

    suspend fun setBudget(category: String, amountPaise: Long?) = withContext(Dispatchers.IO) {
        db.setBudget(category, amountPaise)
        refresh()
    }

    companion object {
        @Volatile private var instance: Repository? = null
        fun get(context: Context): Repository =
            instance ?: synchronized(this) {
                instance ?: Repository(context.applicationContext).also { instance = it }
            }
    }
}
