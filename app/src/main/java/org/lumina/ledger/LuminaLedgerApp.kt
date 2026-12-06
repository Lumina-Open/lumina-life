package org.lumina.ledger

import android.app.Application
import org.lumina.ledger.core.recurring.RecurringTransactionScheduler
import org.lumina.ledger.data.db.LedgerDatabase
import org.lumina.ledger.data.preferences.AppPreferences
import org.lumina.ledger.data.repository.LedgerRepository

class LuminaLedgerApp : Application() {

    lateinit var database: LedgerDatabase
        private set

    lateinit var repository: LedgerRepository
        private set

    lateinit var preferences: AppPreferences
        private set

    override fun onCreate() {
        super.onCreate()
        database = LedgerDatabase(this)
        repository = LedgerRepository(database)
        preferences = AppPreferences(this)
        RecurringTransactionScheduler.triggerAsync(this, database)
    }
}
