package com.sumitburad.expensetracker.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.sumitburad.expensetracker.data.Repository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Adds a transaction as soon as a bank SMS arrives, so the list stays current without a rescan. */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (messages.isEmpty()) return
        // Long messages arrive in parts; join the parts from each sender.
        val bySender = messages.groupBy { it.displayOriginatingAddress ?: it.originatingAddress ?: "" }
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repo = Repository.get(context)
                for ((sender, parts) in bySender) {
                    if (sender.isBlank()) continue
                    val body = parts.joinToString("") { it.displayMessageBody ?: it.messageBody ?: "" }
                    val time = parts.first().timestampMillis
                    repo.onSmsReceived(sender, body, time)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
