package org.lumina.ledger.core.recurring

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.lumina.ledger.LuminaLedgerApp

/**
 * Handles scheduled recurring-entry alarms, device boot completion,
 * and system clock/timezone adjustments to keep monthly entries reliable offline.
 */
class RecurringAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val app = context.applicationContext as? LuminaLedgerApp ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                RecurringTransactionScheduler.processDueAndReschedule(app, app.database)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val SUPPORTED_ACTIONS = setOf(
            RecurringTransactionScheduler.ACTION_PROCESS_RECURRING,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED
        )
    }
}
