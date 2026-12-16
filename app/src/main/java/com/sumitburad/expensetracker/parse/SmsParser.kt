package com.sumitburad.expensetracker.parse

import java.util.Locale

/**
 * Reads Indian bank, credit card and UPI transaction SMS.
 * Works on the phone only. Anything that is not clearly a completed money movement
 * (OTPs, offers, bill reminders, failed or future debits) returns null.
 */
object SmsParser {

    private val rejectPhrases = listOf(
        "otp", "one time password", "one-time password", "verification code",
        "will be debited", "will be auto-debited", "will be deducted", "is due", "due on", "due date",
        "due by", "minimum amount due", "min amt due", "total amt due", "total amount due",
        "has requested", "requested money", "collect request", "payment request",
        "pre-approved", "pre approved", "preapproved", "loan offer", "apply now", "click here to apply",
        "failed", "declined", "unsuccessful", "could not be processed", "insufficient",
        "scheduled", "standing instruction", "e-mandate", "emandate registered", "mandate created",
        "statement is ready", "statement for", "reward points", "points credited",
    )

    private val debitWords = listOf(
        "debited", "debit ", "spent", "withdrawn", "withdrawal", "paid", "sent", "purchase",
        "txn of", "transaction of", "dr ", "dr.", "transferred", "payment of",
    )
    private val creditWords = listOf(
        "credited", "credit ", "received", "deposited", "refund", "reversed", "reversal",
        "cashback", "cr ", "cr.",
    )
    private val moneyContext = listOf(
        "a/c", "a/c.", "acct", "account", "ac ", "card", "upi", "vpa", "neft", "imps", "rtgs",
        "atm", "wallet", "bank", "ref", "rrn", "utr",
    )

    private val amountRegex =
        Regex("""(?:rs\.?|inr|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""", RegexOption.IGNORE_CASE)
    private val accountRegex = Regex(
        """\b(?:a/c|a/c\.|acct|account|ac|card|card no\.?)\s*(?:no\.?\s*)?(?:ending\s*(?:with|in)?\s*)?[:\-]?\s*[x*.\s]*([0-9]{3,6})\b""",
        RegexOption.IGNORE_CASE
    )
    private val refRegex = Regex(
        """(?:upi\s*ref(?:\.|erence)?(?:\s*no\.?)?|ref(?:\.|erence)?(?:\s*no\.?)?|rrn|utr(?:\s*no\.?)?|txn\s*id|transaction\s*id)\s*[:.#\-]?\s*([a-z0-9]{6,})""",
        RegexOption.IGNORE_CASE
    )
    private val balanceRegex = Regex(
        """(?:avl|avbl|available|avail)?\.?\s*(?:bal|balance|bal\.)\s*(?:is|:|-)?\s*(?:rs\.?|inr|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val vpaRegex = Regex("""([a-z0-9._\-]{2,}@[a-z]{2,})""", RegexOption.IGNORE_CASE)
    private val personSender = Regex("""^\+?[0-9\s\-]{7,}$""")

    private val stop = """(?=\s+on\s|\s+ref|\s+upi|\s+via|\s+using|\s+avl|\s+avbl|\s+bal|\s+txn|\s+info|\s+from\s|\s+for\s|\s+if\s|\s+not\s|\s+call|\.\s|\.$|,|;|\(|$)"""
    private val namePart = """([a-z0-9&'._\-/ ]{2,40}?)"""
    private val counterpartyRegexes = listOf(
        Regex("""\b(?:to|towards)\s+vpa\s+([a-z0-9._\-]+@[a-z]+)""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:from|by)\s+vpa\s+([a-z0-9._\-]+@[a-z]+)""", RegexOption.IGNORE_CASE),
        Regex("""\bat\s+$namePart$stop""", RegexOption.IGNORE_CASE),
        Regex("""\binfo[:\s\-]+(?:upi/)?(?:p2m/|p2a/)?(?:[0-9]+/)?$namePart$stop""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:to|towards|trf to|transfer to)\s+$namePart$stop""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:from|by)\s+$namePart$stop""", RegexOption.IGNORE_CASE),
    )
    private val counterpartyNoise = Regex(
        """^(?:your|you|a/c|ac|acct|account|card|bank|the|xx+\d*|\d+|rs|inr|upi|imps|neft|rtgs|vpa)\b""",
        RegexOption.IGNORE_CASE
    )

    private val bankCodes = mapOf(
        "HDFCBK" to "HDFC Bank", "HDFCBN" to "HDFC Bank",
        "SBIINB" to "SBI", "SBIUPI" to "SBI", "SBMSMS" to "SBI", "CBSSBI" to "SBI", "SBIPSG" to "SBI",
        "SBICRD" to "SBI Card", "SBYONO" to "SBI",
        "ICICIB" to "ICICI Bank", "ICICIT" to "ICICI Bank", "ICIOTP" to "ICICI Bank",
        "AXISBK" to "Axis Bank", "AXISMR" to "Axis Bank",
        "KOTAKB" to "Kotak Bank", "KMBANK" to "Kotak Bank",
        "PAYTMB" to "Paytm Payments Bank", "YESBNK" to "Yes Bank", "IDFCFB" to "IDFC First Bank",
        "INDUSB" to "IndusInd Bank", "PNBSMS" to "PNB", "BOIIND" to "Bank of India",
        "CANBNK" to "Canara Bank", "UNIONB" to "Union Bank", "BOBTXN" to "Bank of Baroda",
        "BOBSMS" to "Bank of Baroda", "AUBANK" to "AU Bank", "FEDBNK" to "Federal Bank",
        "IOBCHN" to "Indian Overseas Bank", "CENTBK" to "Central Bank", "RBLBNK" to "RBL Bank",
        "AMEXIN" to "Amex", "ONECRD" to "OneCard", "JUPITR" to "Jupiter", "FIMONY" to "Fi",
    )

    fun parse(sender: String, body: String): ParsedTxn? {
        if (personSender.matches(sender.trim())) return null
        val headerParts = sender.uppercase(Locale.ROOT).split("-")
        if (headerParts.size >= 3 && headerParts.last() == "P") return null // promotional route

        val text = body.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
        val lower = text.lowercase(Locale.ROOT)
        if (rejectPhrases.any { lower.contains(it) }) return null

        // "credit card" and "debit card" name the card, not the direction of money.
        val forType = " " + lower
            .replace("credit card", "ccard")
            .replace("debit card", "dcard")
            .replace("credit limit", "climit") + " "
        val debitAt = firstIndex(forType, debitWords)
        val creditAt = firstIndex(forType, creditWords)
        val type = when {
            debitAt < 0 && creditAt < 0 -> return null
            creditAt < 0 -> TxnType.DEBIT
            debitAt < 0 -> TxnType.CREDIT
            debitAt <= creditAt -> TxnType.DEBIT
            else -> TxnType.CREDIT
        }

        if (moneyContext.none { lower.contains(it) }) return null

        val amount = findAmount(text) ?: return null
        if (amount <= 0) return null

        val balance = balanceRegex.find(text)?.groupValues?.get(1)?.let { toPaise(it) }
        val account = accountRegex.find(text)?.groupValues?.get(1)?.takeLast(4)
        val ref = refRegex.findAll(text)
            .map { it.groupValues[1] }
            .firstOrNull { r -> r.any { it.isDigit() } }
        val channel = detectChannel(lower)
        val counterparty = findCounterparty(text, type)
        val bank = bankFor(sender)

        return ParsedTxn(type, amount, account, bank, channel, counterparty, ref, balance)
    }

    /** First amount in the message that is not a balance or a limit. */
    private fun findAmount(text: String): Long? {
        for (m in amountRegex.findAll(text)) {
            val before = text.substring(maxOf(0, m.range.first - 22), m.range.first).lowercase(Locale.ROOT)
            if (before.contains("bal") || before.contains("limit") || before.contains("avl") ||
                before.contains("avbl") || before.contains("available")
            ) continue
            return toPaise(m.groupValues[1])
        }
        return null
    }

    private fun toPaise(raw: String): Long? {
        val clean = raw.replace(",", "").trimEnd('.')
        val value = clean.toBigDecimalOrNull() ?: return null
        return value.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
    }

    private fun firstIndex(text: String, words: List<String>): Int =
        words.map { text.indexOf(it) }.filter { it >= 0 }.minOrNull() ?: -1

    private fun detectChannel(lower: String): Channel = when {
        lower.contains("atm") || lower.contains("withdrawn") || lower.contains("cash withdrawal") -> Channel.ATM
        lower.contains("upi") || lower.contains("vpa") || vpaRegex.containsMatchIn(lower) -> Channel.UPI
        lower.contains("neft") -> Channel.NEFT
        lower.contains("imps") -> Channel.IMPS
        lower.contains("rtgs") -> Channel.RTGS
        lower.contains("card") -> Channel.CARD
        lower.contains("wallet") -> Channel.WALLET
        else -> Channel.BANK
    }

    private fun findCounterparty(text: String, type: TxnType): String? {
        val ordered = if (type == TxnType.CREDIT) {
            // For money coming in, "from"/"by" names the payer.
            listOf(1, 5, 3, 2, 0, 4)
        } else {
            listOf(0, 2, 3, 4, 1, 5)
        }
        for (i in ordered) {
            for (m in counterpartyRegexes[i].findAll(text)) {
                val cleaned = cleanName(m.groupValues[1]) ?: continue
                return cleaned
            }
        }
        return vpaRegex.find(text)?.groupValues?.get(1)?.lowercase(Locale.ROOT)
    }

    private fun cleanName(raw: String): String? {
        var s = raw.trim().trim('.', '-', '/', ' ')
        if (s.contains('@')) return s.lowercase(Locale.ROOT)
        s = s.replace(Regex("""\s+"""), " ")
        if (s.length < 2) return null
        if (counterpartyNoise.containsMatchIn(s)) return null
        if (s.all { it.isDigit() || it == ' ' || it == '/' }) return null
        return s.split(" ").joinToString(" ") { w ->
            if (w.any { it.isDigit() }) w
            else w.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
        }
    }

    fun bankFor(sender: String): String? {
        val parts = sender.uppercase(Locale.ROOT).split("-")
        val code = if (parts.size >= 2) parts[1] else parts[0]
        return bankCodes[code] ?: bankCodes.entries.firstOrNull { code.contains(it.key) }?.value
    }

    /** A stable key for "the same merchant", used for learned categories. */
    fun merchantKey(counterparty: String?): String? {
        if (counterparty.isNullOrBlank()) return null
        val c = counterparty.lowercase(Locale.ROOT)
        if (c.contains('@')) {
            // Merchant VPAs often carry a changing order id before the handle; keep the stable part.
            val user = c.substringBefore('@').replace(Regex("""[0-9.\-_]+$"""), "")
            return user.ifBlank { c } + "@" + c.substringAfter('@')
        }
        return c.replace(Regex("""[^a-z0-9 ]"""), "").replace(Regex("""\s+"""), " ").trim().ifBlank { null }
    }
}
