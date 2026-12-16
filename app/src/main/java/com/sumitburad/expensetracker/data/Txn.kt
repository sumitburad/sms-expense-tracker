package com.sumitburad.expensetracker.data

import com.sumitburad.expensetracker.parse.Channel
import com.sumitburad.expensetracker.parse.TxnType

enum class Source { SMS, MANUAL }

data class Txn(
    val id: Long = 0,
    val timestamp: Long,
    val type: TxnType,
    val amountPaise: Long,
    val account: String?,
    val bank: String?,
    val channel: Channel,
    val counterparty: String?,
    val merchantKey: String?,
    val refNo: String?,
    val balancePaise: Long?,
    val category: String,
    val note: String?,
    val excluded: Boolean,
    val source: Source,
    val smsBody: String?,
    val smsSender: String?,
) {
    val displayName: String
        get() = note?.takeIf { source == Source.MANUAL && it.isNotBlank() }
            ?: counterparty
            ?: bank?.let { "$it ${if (type == TxnType.DEBIT) "debit" else "credit"}" }
            ?: if (type == TxnType.DEBIT) "Expense" else "Income"
}
