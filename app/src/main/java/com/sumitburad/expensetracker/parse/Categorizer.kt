package com.sumitburad.expensetracker.parse

import java.util.Locale

object Categories {
    const val FOOD = "Food & Dining"
    const val GROCERIES = "Groceries"
    const val SHOPPING = "Shopping"
    const val TRAVEL = "Travel"
    const val FUEL = "Fuel"
    const val BILLS = "Bills & Utilities"
    const val MOBILE = "Mobile & Internet"
    const val RENT = "Rent"
    const val HEALTH = "Health"
    const val EDUCATION = "Education"
    const val ENTERTAINMENT = "Entertainment"
    const val INVESTMENTS = "Investments"
    const val INSURANCE = "Insurance"
    const val EMI = "EMI & Loans"
    const val CASH = "Cash Withdrawal"
    const val TRANSFERS = "Transfers"
    const val OTHER = "Other"

    const val SALARY = "Salary"
    const val INTEREST = "Interest"
    const val REFUND = "Refund & Cashback"
    const val INVEST_RETURNS = "Investment Returns"
    const val TRANSFERS_IN = "Transfers In"
    const val OTHER_INCOME = "Other Income"

    val expense = listOf(
        FOOD, GROCERIES, SHOPPING, TRAVEL, FUEL, BILLS, MOBILE, RENT, HEALTH, EDUCATION,
        ENTERTAINMENT, INVESTMENTS, INSURANCE, EMI, CASH, TRANSFERS, OTHER,
    )
    val income = listOf(SALARY, INTEREST, REFUND, INVEST_RETURNS, TRANSFERS_IN, OTHER_INCOME)

    fun forType(type: TxnType) = if (type == TxnType.DEBIT) expense else income
}

object Categorizer {

    private val expenseRules: List<Pair<String, List<String>>> = listOf(
        Categories.CASH to listOf("atm", "cash withdrawal", "cash wdl", "withdrawn"),
        Categories.FOOD to listOf(
            "swiggy", "zomato", "restaurant", "cafe", "domino", "pizza", "mcdonald", "kfc", "starbucks",
            "eatsure", "burger", "haldiram", "bakery", "dhaba", "food",
        ),
        Categories.GROCERIES to listOf(
            "blinkit", "zepto", "bigbasket", "instamart", "dmart", "grofers", "jiomart", "reliance fresh",
            "more retail", "grocery", "kirana", "supermarket", "milkbasket", "country delight",
        ),
        Categories.FUEL to listOf("petrol", "fuel", "hpcl", "bpcl", "iocl", "indian oil", "bharat petroleum", "filling station"),
        Categories.TRAVEL to listOf(
            "uber", "ola", "rapido", "irctc", "makemytrip", "goibibo", "indigo", "air india", "redbus",
            "cleartrip", "yatra", "metro", "fastag", "akasa", "vistara", "ixigo",
        ),
        Categories.MOBILE to listOf(
            "airtel", "jio", "vodafone", "vi prepaid", "bsnl", "fibernet", "broadband", "recharge", "dth",
            "tata play", "hathway",
        ),
        Categories.BILLS to listOf(
            "electricity", "bescom", "mseb", "mpeb", "mpez", "mppkvvcl", "tata power", "adani electricity",
            "water bill", "gas bill", "mahanagar gas", "indane", "bharatgas", "hp gas", "bbps", "billdesk",
            "municipal", "property tax", "maintenance",
        ),
        Categories.ENTERTAINMENT to listOf(
            "netflix", "hotstar", "prime video", "spotify", "bookmyshow", "pvr", "inox", "youtube",
            "sonyliv", "zee5", "jiocinema", "apple.com",
        ),
        Categories.HEALTH to listOf(
            "pharmacy", "apollo", "medplus", "1mg", "pharmeasy", "hospital", "clinic", "netmeds",
            "diagnostic", "pathlab", "medical", "chemist",
        ),
        Categories.EDUCATION to listOf("school", "college", "university", "tuition", "udemy", "coursera", "byju", "academy"),
        Categories.INVESTMENTS to listOf(
            "zerodha", "groww", "upstox", "mutual fund", "sip", "nse clearing", "iccl", "indmoney",
            "kuvera", "ppf", "nps", "smallcase", "angel one", "dhan",
        ),
        Categories.INSURANCE to listOf("insurance", "lic of india", "licindia", "premium", "hdfc life", "icici pru", "star health"),
        Categories.EMI to listOf("emi", "loan", "bajaj finance", "bajajfinserv", "home credit", "nach"),
        Categories.RENT to listOf("rent", "nobroker", "housing.com"),
        Categories.SHOPPING to listOf(
            "amazon", "flipkart", "myntra", "ajio", "meesho", "nykaa", "tata cliq", "croma",
            "reliance digital", "decathlon", "lenskart", "ikea", "pepperfry", "shoppers stop", "lifestyle",
        ),
    )

    private val incomeRules: List<Pair<String, List<String>>> = listOf(
        Categories.SALARY to listOf("salary", "sal for", "payroll", "sal cr"),
        Categories.INTEREST to listOf("interest", "int.pd", "int pd", "int. credit"),
        Categories.REFUND to listOf("refund", "reversal", "reversed", "cashback", "chargeback"),
        Categories.INVEST_RETURNS to listOf("dividend", "redemption", "zerodha", "groww", "upstox", "nse clearing", "iccl"),
    )

    /**
     * Picks a category. [learned] is the user's own choice for this merchant, which always wins.
     */
    fun categorize(txn: ParsedTxn, body: String, learned: String? = null): String {
        if (learned != null) return learned
        val haystack = ((txn.counterparty ?: "") + " " + body).lowercase(Locale.ROOT)
        val rules = if (txn.type == TxnType.DEBIT) expenseRules else incomeRules
        if (txn.type == TxnType.DEBIT && txn.channel == Channel.ATM) return Categories.CASH
        for ((category, words) in rules) {
            if (words.any { matchesWord(haystack, it) }) return category
        }
        val personLike = isPersonVpa(txn.counterparty) || txn.channel == Channel.IMPS || txn.channel == Channel.NEFT
        return if (txn.type == TxnType.DEBIT) {
            if (personLike) Categories.TRANSFERS else Categories.OTHER
        } else {
            if (personLike || txn.channel == Channel.UPI) Categories.TRANSFERS_IN else Categories.OTHER_INCOME
        }
    }

    private fun matchesWord(haystack: String, word: String): Boolean {
        // Short words like "ola", "sip" or "emi" must stand alone, so "cola" or "premium" don't match them.
        if (word.length > 4) return haystack.contains(word)
        return Regex("""(?<![a-z])${Regex.escape(word)}(?![a-z])""").containsMatchIn(haystack)
    }

    private fun isPersonVpa(counterparty: String?): Boolean {
        if (counterparty == null || !counterparty.contains('@')) return false
        val user = counterparty.substringBefore('@')
        // Personal VPAs are usually a phone number or a name, merchants usually carry words like pay/merchant/store.
        val merchantHints = listOf("pay", "merchant", "store", "shop", "razorpay", "billdesk", "bharatpe", "paytmqr", "mswipe", "upiqr")
        return user.all { it.isDigit() } || merchantHints.none { user.contains(it) }
    }
}
