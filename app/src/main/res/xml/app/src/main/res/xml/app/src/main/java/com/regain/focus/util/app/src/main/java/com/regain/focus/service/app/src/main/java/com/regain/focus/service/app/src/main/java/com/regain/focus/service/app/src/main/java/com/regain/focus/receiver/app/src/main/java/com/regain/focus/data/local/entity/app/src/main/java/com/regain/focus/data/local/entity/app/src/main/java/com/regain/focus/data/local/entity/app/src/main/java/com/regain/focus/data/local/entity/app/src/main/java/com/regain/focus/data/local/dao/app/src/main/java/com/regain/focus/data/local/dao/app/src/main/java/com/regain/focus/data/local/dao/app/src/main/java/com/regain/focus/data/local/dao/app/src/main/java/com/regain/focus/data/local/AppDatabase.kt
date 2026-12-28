package com.regain.focus.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.regain.focus.data.local.dao.BlockedAppDao
import com.regain.focus.data.local.dao.FocusSessionDao
import com.regain.focus.data.local.dao.ScheduleDao
import com.regain.focus.data.local.dao.UserStatsDao
import com.regain.focus.data.local.entity.BlockedAppEntity
import com.regain.focus.data.local.entity.FocusSessionEntity
import com.regain.focus.data.local.entity.ScheduleEntity
import com.regain.focus.data.local.entity.UserStatsEntity
import com.regain.focus.service.BlockingPolicyStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

@Database(
    entities = [
        BlockedAppEntity::class,
        FocusSessionEntity::class,
        ScheduleEntity::class,
        UserStatsEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun blockedAppDao(): BlockedAppDao
    abstract fun focusSessionDao(): FocusSessionDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun userStatsDao(): UserStatsDao

    /**
     * Pushes latest Room rules, schedules, and stats into the hot-path BlockingPolicyStore
     * while reconciling any Focus Coins earned directly inside the Mindful Pause overlay.
     */
    suspend fun syncRuntimePolicy(context: Context) {
        val policyStore = BlockingPolicyStore.getInstance(context)
        val stats = userStatsDao().getStats() ?: UserStatsEntity().also {
            userStatsDao().upsert(it)
        }

        // Preserve any coins earned via Mindful Pause overlay while UI was closed
        val runtimeCoins = policyStore.current.focusCoins
        val reconciledCoins = if (runtimeCoins > stats.totalCoins) {
            userStatsDao().updateTotalCoins(runtimeCoins)
            runtimeCoins
        } else {
            policyStore.setFocusCoins(stats.totalCoins)
            stats.totalCoins
        }

        val allApps = blockedAppDao().getAll()
        val blockedPackages = allApps
            .filter { it.isBlocked }
            .map { it.packageName }
            .toSet()

        val dailyLimits = allApps
            .filter { it.dailyLimitMinutes > 0 }
            .associate { it.packageName to it.dailyLimitMinutes }

        val nowCalendar = Calendar.getInstance()
        val activeSchedules = scheduleDao().getEnabled().filter { it.isActiveAt(nowCalendar) }
        val activeSchedulePackages = buildSet {
            for (schedule in activeSchedules) {
                val targets = schedule.parsedTargetPackages()
                if (targets.isEmpty()) {
                    addAll(blockedPackages)
                } else {
                    addAll(targets)
                }
            }
        }

        policyStore.setStrictMode(stats.isStrictModeActive)
        policyStore.setBlockedPackages(blockedPackages)
        policyStore.setDailyLimits(dailyLimits)
        policyStore.setActiveSchedulePackages(activeSchedulePackages)
        policyStore.setFocusCoins(reconciledCoins)
    }

    companion object {
        private const val DATABASE_NAME = "regain_focus.db"

        @Volatile
        private var instance: AppDatabase? = null

        private val seedScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: buildDatabase(context.applicationContext).also { instance = it }
            }
        }

        private fun buildDatabase(appContext: Context): AppDatabase {
            return Room.databaseBuilder(
                appContext,
                AppDatabase::class.java,
                DATABASE_NAME
            )
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        seedScope.launch {
                            val database = getInstance(appContext)
                            database.userStatsDao().upsert(UserStatsEntity())
                            database.scheduleDao().insertAll(
                                listOf(
                                    ScheduleEntity(
                                        title = "Study Hours",
                                        startTimeHour = 9,
                                        startTimeMinute = 0,
                                        endTimeHour = 13,
                                        endTimeMinute = 0,
                                        daysOfWeek = "1,2,3,4,5",
                                        isEnabled = false
                                    ),
                                    ScheduleEntity(
                                        title = "Sleep Mode",
                                        startTimeHour = 23,
                                        startTimeMinute = 0,
                                        endTimeHour = 7,
                                        endTimeMinute = 0,
                                        daysOfWeek = "1,2,3,4,5,6,7",
                                        isEnabled = false
                                    )
                                )
                            )
                        }
                    }
                })
                .fallbackToDestructiveMigration()
                .build()
        }
    }
}
