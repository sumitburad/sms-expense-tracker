package com.sumitburad.expensetracker.parse

enum class TxnType { DEBIT, CREDIT }

enum class Channel { UPI, CARD, ATM, NEFT, IMPS, RTGS, WALLET, BANK, CASH }

/** What we could read out of one bank, card or UPI SMS. Amounts are in paise. */
data class ParsedTxn(
    val type: TxnType,
    val amountPaise: Long,
    val account: String?,
    val bank: String?,
    val channel: Channel,
    val counterparty: String?,
    val refNo: String?,
    val balancePaise: Long?,
)
