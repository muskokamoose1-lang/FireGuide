package com.fireguide.tv.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.fireguide.tv.data.Prefs
import com.fireguide.tv.data.PrefsStore
import com.fireguide.tv.data.Repository
import java.util.concurrent.TimeUnit

object Updates {
    private const val HOUR = 60L * 60 * 1000

    /**
     * @param every  -1 = each time the app opens, 0 = manual only, n = when older than n hours
     * @param onLaunch true when called while the app is opening
     */
    fun due(every: Int, last: Long, now: Long, onLaunch: Boolean): Boolean = when {
        every == 0 -> false
        every < 0 -> onLaunch
        else -> last == 0L || now - last >= every * HOUR
    }
}

object Scheduler {
    private const val NAME = "fireguide-auto-update"

    fun schedule(ctx: Context, p: Prefs) {
        val wm = WorkManager.getInstance(ctx)
        val wantsBackground = p.hasAccount && p.backgroundUpdates &&
            (p.playlistEveryHours > 0 || p.epgEveryHours > 0)
        if (!wantsBackground) {
            wm.cancelUniqueWork(NAME)
            return
        }
        val req = PeriodicWorkRequestBuilder<UpdateWorker>(6, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
    }
}

/** Runs about every 6 hours and only does work for parts whose interval has elapsed. */
class UpdateWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val p = PrefsStore.load(applicationContext)
        if (!p.hasAccount || !p.backgroundUpdates) return Result.success()
        val repo = Repository(applicationContext)
        val meta = repo.loadMeta()
        val now = System.currentTimeMillis()
        val playlist = Updates.due(p.playlistEveryHours, meta.playlistUpdated, now, false)
        val epg = Updates.due(p.epgEveryHours, meta.epgUpdated, now, false)
        if (playlist || epg) repo.sync(p, playlist, epg) { }
        return Result.success()
    }
}
