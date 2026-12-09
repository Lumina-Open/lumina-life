package org.lumina.ledger.core.recurring

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.lumina.ledger.data.db.LedgerDatabase
import java.time.LocalDateTime

/**
 * Coordinates catch-up execution of due monthly recurring transactions
 * and schedules the next offline AlarmManager wakeup.
 */
object RecurringTransactionScheduler {

    const val ACTION_PROCESS_RECURRING = "org.lumina.ledger.ACTION_PROCESS_RECURRING"
    private const val ALARM_REQUEST_CODE = 7101

    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun processDueAndReschedule(context: Context, database: LedgerDatabase): Int {
        return withContext(Dispatchers.IO) {
            mutex.withLock {
                val appContext = context.applicationContext
                val now = LocalDateTime.now()
                val rules = database.queryRecurringTransactions()
                var executedCount = 0

                for (rule in rules) {
                    if (!rule.isEnabled) continue
                    val pendingList = RecurringScheduleCalculator.calculatePendingExecutions(rule, now)
                    for (pending in pendingList) {
                        val scheduledMillis = RecurringScheduleCalculator.toEpochMillis(pending.scheduledDateTime)
                        val insertedId = database.executeRecurringForDate(
                            ruleId = rule.id,
                            occurrenceDate = pending.occurrenceDate.toString(),
                            scheduledTimestamp = scheduledMillis
                        )
                        if (insertedId != null) {
                            executedCount++
                        }
                    }
                }

                val refreshedNow = LocalDateTime.now()
                val refreshedRules = database.queryRecurringTransactions()
                val earliestNext = refreshedRules
                    .asSequence()
                    .filter { it.isEnabled }
                    .mapNotNull { RecurringScheduleCalculator.calculateNextTriggerDateTime(it, refreshedNow) }
                    .minOrNull()

                scheduleNextAlarm(appContext, earliestNext)
                executedCount
            }
        }
    }

    private fun scheduleNextAlarm(context: Context, nextDateTime: LocalDateTime?) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, RecurringAlarmReceiver::class.java).apply {
            action = ACTION_PROCESS_RECURRING
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (nextDateTime == null) {
            alarmManager.cancel(pendingIntent)
            return
        }

        val triggerAtMillis = RecurringScheduleCalculator.toEpochMillis(nextDateTime)
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent
        )
    }

    fun triggerAsync(context: Context, database: LedgerDatabase) {
        val appContext = context.applicationContext
        scope.launch {
            processDueAndReschedule(appContext, database)
        }
    }
}
