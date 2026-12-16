package com.sumitburad.expensetracker.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Messages below are made up, in the style Indian banks use. */
class SmsParserTest {

    private fun parse(sender: String, body: String) = SmsParser.parse(sender, body)

    @Test
    fun upiDebitToMerchantVpa() {
        val t = parse(
            "VM-HDFCBK-S",
            "Sent Rs.450.00 From HDFC Bank A/C x1234 To SWIGGY On 14/12/26 Ref 634512345678 Not You? Call 18002586161/SMS BLOCK UPI to 7308080808"
        )
        assertNotNull(t)
        t!!
        assertEquals(TxnType.DEBIT, t.type)
        assertEquals(45000L, t.amountPaise)
        assertEquals("1234", t.account)
        assertEquals("HDFC Bank", t.bank)
        assertEquals("634512345678", t.refNo)
        assertEquals("Swiggy", t.counterparty)
        assertEquals(Categories.FOOD, Categorizer.categorize(t, "Sent Rs.450.00 To SWIGGY"))
    }

    @Test
    fun sbiStyleUpiDebitWithVpa() {
        val t = parse(
            "AD-SBIUPI-S",
            "Dear UPI user A/C X5678 debited by 1,250.50 on date 13Dec26 trf to ZOMATO LTD Refno 512345678901. If not u? call 1800111109. -SBI"
        )
        // No currency sign in this one, so it is skipped rather than guessed.
        assertNull(t)
    }

    @Test
    fun cardSpendAtMerchant() {
        val body = "Rs 2,499.00 spent on your SBI Credit Card ending 4321 at AMAZON PAY INDIA on 12/12/26. Avl Lmt Rs 1,20,000.00. Not you? SMS BLOCK 4321 to 5676791"
        val t = parse("JD-SBICRD-T", body)!!
        assertEquals(TxnType.DEBIT, t.type)
        assertEquals(249900L, t.amountPaise)
        assertEquals("4321", t.account)
        assertEquals(Channel.CARD, t.channel)
        assertEquals("Amazon Pay India", t.counterparty)
        assertEquals(Categories.SHOPPING, Categorizer.categorize(t, body))
    }

    @Test
    fun salaryCredit() {
        val body = "Your A/c XX9876 is credited with INR 1,85,000.00 on 01-12-2026 by NEFT-SALARY ACME TECH PVT LTD. Avl Bal INR 2,10,450.25 -ICICI Bank"
        val t = parse("VK-ICICIB", body)!!
        assertEquals(TxnType.CREDIT, t.type)
        assertEquals(18500000L, t.amountPaise)
        assertEquals("9876", t.account)
        assertEquals(21045025L, t.balancePaise)
        assertEquals(Categories.SALARY, Categorizer.categorize(t, body))
    }

    @Test
    fun upiCreditFromPerson() {
        val body = "Rs.500.00 credited to A/c XX1234 by VPA rahul.k@okaxis on 10-12-26 (UPI Ref No 698765432109). -Axis Bank"
        val t = parse("AX-AXISBK", body)!!
        assertEquals(TxnType.CREDIT, t.type)
        assertEquals(50000L, t.amountPaise)
        assertEquals("rahul.k@okaxis", t.counterparty)
        assertEquals("698765432109", t.refNo)
        assertEquals(Categories.TRANSFERS_IN, Categorizer.categorize(t, body))
    }

    @Test
    fun atmWithdrawal() {
        val body = "Rs.5000 withdrawn at ATM S1AW012345 from A/c XX1234 on 11Dec. Avl bal Rs.45,000.00"
        val t = parse("BP-KOTAKB", body)!!
        assertEquals(TxnType.DEBIT, t.type)
        assertEquals(500000L, t.amountPaise)
        assertEquals(Channel.ATM, t.channel)
        assertEquals(Categories.CASH, Categorizer.categorize(t, body))
    }

    @Test
    fun rejectsOtp() {
        assertNull(parse("VM-HDFCBK", "123456 is your OTP for txn of Rs 2,000 at AMAZON on card xx1234. Do not share."))
    }

    @Test
    fun rejectsBillReminder() {
        assertNull(parse("VM-SBICRD", "Total Amount Due of Rs 12,345 on your SBI Credit Card xx4321 is due on 20-Dec-26."))
    }

    @Test
    fun rejectsFutureDebit() {
        assertNull(parse("VM-HDFCBK", "Rs 999 will be debited from your A/c XX1234 on 05-01-27 towards NETFLIX mandate."))
    }

    @Test
    fun rejectsPersonalSender() {
        assertNull(parse("+919812345678", "Sent you Rs 500 on UPI, check your a/c"))
    }

    @Test
    fun rejectsPromotional() {
        assertNull(parse("AD-HDFCBK-P", "Get cashback of Rs 500 credited on your card when you spend Rs 5000"))
    }

    @Test
    fun rejectsFailed() {
        assertNull(parse("VM-ICICIT", "Your UPI txn of Rs 300 to swiggy@icici failed. Amount if debited will be refunded."))
    }

    @Test
    fun refundIsIncome() {
        val body = "Refund of Rs 799.00 from FLIPKART has been credited to your A/c XX1234 on 09-Dec-26."
        val t = parse("VM-HDFCBK", body)!!
        assertEquals(TxnType.CREDIT, t.type)
        assertEquals(79900L, t.amountPaise)
        assertEquals(Categories.REFUND, Categorizer.categorize(t, body))
    }

    @Test
    fun creditCardWordDoesNotFlipDirection() {
        val body = "INR 1,200.00 spent on ICICI Bank Credit Card XX1111 on 08-Dec-26 at UBER INDIA. Avl Limit: INR 50,000.00"
        val t = parse("VM-ICICIT", body)!!
        assertEquals(TxnType.DEBIT, t.type)
        assertEquals(120000L, t.amountPaise)
        assertEquals(Categories.TRAVEL, Categorizer.categorize(t, body))
    }

    @Test
    fun learnedCategoryWins() {
        val body = "Sent Rs.200.00 From HDFC Bank A/C x1234 To RAMESH TEA STALL On 14/12/26 Ref 634512345999"
        val t = parse("VM-HDFCBK", body)!!
        assertEquals(Categories.FOOD, Categorizer.categorize(t, body, learned = Categories.FOOD))
    }

    @Test
    fun shortWordsNeedWordBoundary() {
        val body = "Rs 150 spent on card xx1111 at COCA COLA VENDING on 08-Dec-26"
        val t = parse("VM-ICICIT", body)!!
        // "ola" inside "cola" must not make this Travel.
        assertEquals(Categories.OTHER, Categorizer.categorize(t, body))
    }

    @Test
    fun merchantKeyDropsChangingNumbers() {
        assertEquals("swiggyorder@icici", SmsParser.merchantKey("swiggyorder.12345@icici"))
        assertEquals("ramesh tea stall", SmsParser.merchantKey("Ramesh Tea Stall"))
    }
}
