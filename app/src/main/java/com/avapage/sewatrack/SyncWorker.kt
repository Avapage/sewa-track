package com.avapage.sewatrack

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Background continuous sync. Runs roughly every 15 minutes when the phone
 * has network, even with the app closed, so a second phone's changes land
 * here and this phone's changes reach the server without opening the app.
 */
class SyncWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val file = File(applicationContext.filesDir, "sewatrack-data.json")
        if (!file.exists()) return Result.success()
        val data = try {
            Json.dataFromJson(JSONObject(file.readText()))
        } catch (e: Exception) {
            return Result.success()
        }
        if (data.settings.workspaceCode.isBlank() || data.settings.syncKey.isBlank()) {
            return Result.success()
        }
        return try {
            val (merged, _) = Sync.syncData(data)
            val tmp = File(applicationContext.filesDir, "sewatrack-data.tmp")
            tmp.writeText(Json.dataToJson(merged).toString())
            tmp.renameTo(file)
            Reminders.reschedule(applicationContext, merged)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        fun enqueue(context: Context) {
            val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "sewatrack-sync",
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
