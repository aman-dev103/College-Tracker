package com.collegemanager.app

import android.app.Application
import com.collegemanager.app.data.AppDatabase
import com.collegemanager.app.data.AppRepository
import com.collegemanager.app.notifications.AutoMuteScheduler
import com.collegemanager.app.notifications.DailyReminderScheduler
import com.collegemanager.app.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CollegeManagerApp : Application() {
    val repository by lazy {
        AppRepository(AppDatabase.getInstance(this), this)
    }
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        AppSettings.init(this)
        // (Re)schedule class reminders and auto-mute alarms on process start.
        // Fully guarded: a notification/alarm failure must never crash first launch.
        appScope.launch {
            try {
                DailyReminderScheduler.scheduleAll(this@CollegeManagerApp)
                AutoMuteScheduler.sync(this@CollegeManagerApp)
            } catch (e: Exception) { /* ignore */ }
        }
        // Remove leftover update APKs so old downloads never waste storage.
        appScope.launch(Dispatchers.IO) {
            try {
                com.collegemanager.app.updater.AppUpdater.cleanupOldApks(this@CollegeManagerApp)
            } catch (e: Exception) { /* ignore */ }
        }
    }
}
