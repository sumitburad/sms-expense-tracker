package com.sumitburad.expensetracker.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.sumitburad.expensetracker.parse.Channel
import com.sumitburad.expensetracker.parse.TxnType

/** Everything is stored in a private database on the phone. Nothing is uploaded. */
class Db(context: Context) : SQLiteOpenHelper(context, "expenses.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE txns (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                ts INTEGER NOT NULL,
                type TEXT NOT NULL,
                amount INTEGER NOT NULL,
                account TEXT,
                bank TEXT,
                channel TEXT NOT NULL,
                counterparty TEXT,
                merchant_key TEXT,
                ref_no TEXT,
                balance INTEGER,
                category TEXT NOT NULL,
                note TEXT,
                excluded INTEGER NOT NULL DEFAULT 0,
                source TEXT NOT NULL,
                sms_body TEXT,
                sms_sender TEXT,
                sms_key TEXT UNIQUE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_txns_ts ON txns(ts)")
        db.execSQL("CREATE INDEX idx_txns_merchant ON txns(merchant_key)")
        db.execSQL("CREATE TABLE merchant_rules (merchant_key TEXT PRIMARY KEY, category TEXT NOT NULL)")
        db.execSQL("CREATE TABLE budgets (category TEXT PRIMARY KEY, amount INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun allTxns(): List<Txn> = readableDatabase.rawQuery("SELECT * FROM txns ORDER BY ts DESC", null).use { c ->
        buildList { while (c.moveToNext()) add(c.toTxn()) }
    }

    /** Finds a stored transaction that is the same money movement reported by a second SMS. */
    fun findDuplicate(t: Txn): Long? {
        val window = 15 * 60 * 1000L
        if (t.refNo != null) {
            readableDatabase.rawQuery(
                "SELECT id FROM txns WHERE ref_no = ? AND amount = ? AND type = ? LIMIT 1",
                arrayOf(t.refNo, t.amountPaise.toString(), t.type.name)
            ).use { if (it.moveToFirst()) return it.getLong(0) }
        }
        readableDatabase.rawQuery(
            """SELECT id, account, ref_no FROM txns
               WHERE amount = ? AND type = ? AND ts BETWEEN ? AND ? AND source = 'SMS'""",
            arrayOf(t.amountPaise.toString(), t.type.name, (t.timestamp - window).toString(), (t.timestamp + window).toString())
        ).use { c ->
            while (c.moveToNext()) {
                val acc = if (c.isNull(1)) null else c.getString(1)
                val ref = if (c.isNull(2)) null else c.getString(2)
                val refsDiffer = ref != null && t.refNo != null && ref != t.refNo
                val accountsDiffer = acc != null && t.account != null && acc != t.account
                if (!refsDiffer && !accountsDiffer) return c.getLong(0)
            }
        }
        return null
    }

    fun hasSmsKey(key: String): Boolean =
        readableDatabase.rawQuery("SELECT 1 FROM txns WHERE sms_key = ? LIMIT 1", arrayOf(key)).use { it.moveToFirst() }

    fun insert(t: Txn, smsKey: String?): Long {
        val v = t.toValues()
        v.put("sms_key", smsKey)
        return writableDatabase.insertWithOnConflict("txns", null, v, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun update(t: Txn) {
        writableDatabase.update("txns", t.toValues(), "id = ?", arrayOf(t.id.toString()))
    }

    fun delete(id: Long) {
        writableDatabase.delete("txns", "id = ?", arrayOf(id.toString()))
    }

    fun setCategoryForMerchant(merchantKey: String, category: String) {
        val db = writableDatabase
        db.insertWithOnConflict(
            "merchant_rules", null,
            ContentValues().apply { put("merchant_key", merchantKey); put("category", category) },
            SQLiteDatabase.CONFLICT_REPLACE
        )
        db.update("txns", ContentValues().apply { put("category", category) }, "merchant_key = ?", arrayOf(merchantKey))
    }

    fun learnedRules(): Map<String, String> =
        readableDatabase.rawQuery("SELECT merchant_key, category FROM merchant_rules", null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), c.getString(1)) }
        }

    fun budgets(): Map<String, Long> =
        readableDatabase.rawQuery("SELECT category, amount FROM budgets", null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), c.getLong(1)) }
        }

    fun setBudget(category: String, amountPaise: Long?) {
        if (amountPaise == null || amountPaise <= 0) {
            writableDatabase.delete("budgets", "category = ?", arrayOf(category))
        } else {
            writableDatabase.insertWithOnConflict(
                "budgets", null,
                ContentValues().apply { put("category", category); put("amount", amountPaise) },
                SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }

    private fun Txn.toValues() = ContentValues().apply {
        put("ts", timestamp)
        put("type", type.name)
        put("amount", amountPaise)
        put("account", account)
        put("bank", bank)
        put("channel", channel.name)
        put("counterparty", counterparty)
        put("merchant_key", merchantKey)
        put("ref_no", refNo)
        put("balance", balancePaise)
        put("category", category)
        put("note", note)
        put("excluded", if (excluded) 1 else 0)
        put("source", source.name)
        put("sms_body", smsBody)
        put("sms_sender", smsSender)
    }

    private fun Cursor.str(name: String): String? {
        val i = getColumnIndexOrThrow(name)
        return if (isNull(i)) null else getString(i)
    }

    private fun Cursor.lng(name: String): Long? {
        val i = getColumnIndexOrThrow(name)
        return if (isNull(i)) null else getLong(i)
    }

    private fun Cursor.toTxn() = Txn(
        id = lng("id")!!,
        timestamp = lng("ts")!!,
        type = TxnType.valueOf(str("type")!!),
        amountPaise = lng("amount")!!,
        account = str("account"),
        bank = str("bank"),
        channel = runCatching { Channel.valueOf(str("channel")!!) }.getOrDefault(Channel.BANK),
        counterparty = str("counterparty"),
        merchantKey = str("merchant_key"),
        refNo = str("ref_no"),
        balancePaise = lng("balance"),
        category = str("category")!!,
        note = str("note"),
        excluded = lng("excluded") == 1L,
        source = Source.valueOf(str("source")!!),
        smsBody = str("sms_body"),
        smsSender = str("sms_sender"),
    )
}
