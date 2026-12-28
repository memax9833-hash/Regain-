package com.regain.focus

import android.app.Application
import com.regain.focus.data.local.AppDatabase
import com.regain.focus.receiver.ScheduleAlarmScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class RegainApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        ScheduleAlarmScheduler.ensurePeriodicWorker(this)

        appScope.launch {
            val db = AppDatabase.getInstance(this@RegainApplication)
            db.syncRuntimePolicy(this@RegainApplication)
            val enabledSchedules = db.scheduleDao().getEnabled()
            ScheduleAlarmScheduler.scheduleNextBoundary(this@RegainApplication, enabledSchedules)
        }
    }
}
