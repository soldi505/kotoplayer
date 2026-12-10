package com.kotoplay.app.data.repository

import androidx.room.withTransaction
import com.kotoplay.app.data.db.DailyStatsEntity
import com.kotoplay.app.data.db.KotoDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class StudyTotals(
    val totalWatchSeconds: Long = 0L,
    val totalLookups: Int = 0,
    val totalSaved: Int = 0,
    val totalVideos: Int = 0,
    val activeDays: Int = 0,
    val streakDays: Int = 0
) {
    val totalWatchMinutes: Long get() = totalWatchSeconds / 60L
}

class StatsRepository(private val db: KotoDatabase) {

    val recentFlow: Flow<List<DailyStatsEntity>> = db.dailyStatsDao().observeRecent()

    fun todayKey(): String = dateKey(System.currentTimeMillis())

    fun dateKey(epochMs: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return fmt.format(java.util.Date(epochMs))
    }

    private fun isActiveDay(e: DailyStatsEntity): Boolean =
        e.watchSeconds >= 30L || e.wordsLookedUp > 0 || e.wordsSaved > 0

    suspend fun recordWatchSeconds(seconds: Long) = withContext(Dispatchers.IO) {
        if (seconds <= 0) return@withContext
        db.withTransaction {
        val today = todayKey()
        val cur = db.dailyStatsDao().findByDate(today)
        db.dailyStatsDao().upsert(
            (cur ?: DailyStatsEntity(date = today)).copy(
                watchSeconds = (cur?.watchSeconds ?: 0L) + seconds,
                lastActiveAt = System.currentTimeMillis()
            )
        )
        }
    }

    suspend fun recordLookup() = withContext(Dispatchers.IO) {
        db.withTransaction {
        val today = todayKey()
        val cur = db.dailyStatsDao().findByDate(today)
        db.dailyStatsDao().upsert(
            (cur ?: DailyStatsEntity(date = today)).copy(
                wordsLookedUp = (cur?.wordsLookedUp ?: 0) + 1,
                lastActiveAt = System.currentTimeMillis()
            )
        )
        }
    }

    suspend fun recordSaved() = withContext(Dispatchers.IO) {
        db.withTransaction {
        val today = todayKey()
        val cur = db.dailyStatsDao().findByDate(today)
        db.dailyStatsDao().upsert(
            (cur ?: DailyStatsEntity(date = today)).copy(
                wordsSaved = (cur?.wordsSaved ?: 0) + 1,
                lastActiveAt = System.currentTimeMillis()
            )
        )
        }
    }

    suspend fun recordVideoWatched() = withContext(Dispatchers.IO) {
        db.withTransaction {
        val today = todayKey()
        val cur = db.dailyStatsDao().findByDate(today)
        db.dailyStatsDao().upsert(
            (cur ?: DailyStatsEntity(date = today)).copy(
                videosWatched = (cur?.videosWatched ?: 0) + 1,
                lastActiveAt = System.currentTimeMillis()
            )
        )
        }
    }

    /** Sequência de dias consecutivos com atividade (conta a partir de hoje ou ontem). */
    suspend fun currentStreak(): Int = withContext(Dispatchers.IO) {
        val recent = db.dailyStatsDao().getRecent()
        if (recent.isEmpty()) return@withContext 0
        val activeDates = recent.filter(::isActiveDay).map { it.date }.toSet()
        val cal = Calendar.getInstance()
        // Se hoje ainda não teve atividade, a sequência pode começar de ontem
        var cursor = dateKey(cal.timeInMillis)
        if (cursor !in activeDates) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
            cursor = dateKey(cal.timeInMillis)
            if (cursor !in activeDates) return@withContext 0
        }
        var streak = 0
        while (cursor in activeDates) {
            streak++
            cal.add(Calendar.DAY_OF_YEAR, -1)
            cursor = dateKey(cal.timeInMillis)
        }
        streak
    }

    suspend fun totals(): StudyTotals = withContext(Dispatchers.IO) {
        StudyTotals(
            totalWatchSeconds = db.dailyStatsDao().totalWatchSeconds(),
            totalLookups = db.dailyStatsDao().totalLookups(),
            totalSaved = db.dailyStatsDao().totalSaved(),
            totalVideos = db.dailyStatsDao().totalVideos(),
            activeDays = db.dailyStatsDao().activeDaysCount(),
            streakDays = currentStreak()
        )
    }

    /** Últimos N dias (incluindo dias zerados) para o gráfico semanal. */
    suspend fun lastNDays(n: Int = 7): List<DailyStatsEntity> = withContext(Dispatchers.IO) {
        val byDate = db.dailyStatsDao().getRecent().associateBy { it.date }
        val cal = Calendar.getInstance()
        val out = ArrayList<DailyStatsEntity>(n)
        repeat(n) {
            val key = dateKey(cal.timeInMillis)
            out.add(byDate[key] ?: DailyStatsEntity(date = key))
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        out.reverse()
        out
    }
}
