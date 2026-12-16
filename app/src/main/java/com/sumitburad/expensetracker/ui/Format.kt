package com.sumitburad.expensetracker.ui

import com.sumitburad.expensetracker.data.Txn
import com.sumitburad.expensetracker.parse.TxnType
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val inLocale = Locale.Builder().setLanguage("en").setRegion("IN").build()
private val wholeFormat = NumberFormat.getCurrencyInstance(inLocale).apply { maximumFractionDigits = 0 }
private val exactFormat = NumberFormat.getCurrencyInstance(inLocale).apply {
    minimumFractionDigits = 2; maximumFractionDigits = 2
}

/** ₹1,23,456 style. Shows paise only when there are some. */
fun money(paise: Long): String =
    if (paise % 100 == 0L) wholeFormat.format(paise / 100) else exactFormat.format(paise / 100.0)

fun moneyShort(paise: Long): String {
    val rupees = paise / 100.0
    return when {
        rupees >= 1_00_00_000 -> String.format(inLocale, "₹%.1fCr", rupees / 1_00_00_000)
        rupees >= 1_00_000 -> String.format(inLocale, "₹%.1fL", rupees / 1_00_000)
        rupees >= 1_000 -> String.format(inLocale, "₹%.1fK", rupees / 1_000)
        else -> wholeFormat.format(rupees)
    }
}

val zone: ZoneId get() = ZoneId.systemDefault()

fun Txn.date(): LocalDate = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
fun Txn.month(): YearMonth = YearMonth.from(date())

val monthTitle: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", inLocale)
val monthShort: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM", inLocale)
val dayTitle: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", inLocale)
val timeOnly: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", inLocale)

/** Rupees typed by the user, like "1,250.50", into paise. */
fun parseRupees(text: String): Long? =
    text.replace(",", "").trim().toBigDecimalOrNull()
        ?.takeIf { it.signum() > 0 }
        ?.movePointRight(2)?.setScale(0, java.math.RoundingMode.HALF_UP)?.toLong()

data class Totals(val income: Long, val expense: Long) {
    val net get() = income - expense
}

fun List<Txn>.counted() = filter { !it.excluded }

fun List<Txn>.totals(): Totals {
    var inc = 0L
    var exp = 0L
    for (t in counted()) if (t.type == TxnType.CREDIT) inc += t.amountPaise else exp += t.amountPaise
    return Totals(inc, exp)
}

fun List<Txn>.inMonth(m: YearMonth) = filter { it.month() == m }

fun List<Txn>.expenseByCategory(): List<Pair<String, Long>> =
    counted().filter { it.type == TxnType.DEBIT }
        .groupBy { it.category }
        .map { (k, v) -> k to v.sumOf { it.amountPaise } }
        .sortedByDescending { it.second }
