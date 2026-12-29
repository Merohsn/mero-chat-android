package com.wa.beastclient.domain.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/** Writes the scheduled backup into the folder the person picked. */
class MeroBackupWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val prefs = MeroBackupManager.prefs(context)
        if (!prefs.getBoolean(MeroBackupManager.KEY_AUTO, false)) return Result.success()
        if (prefs.getString(MeroBackupManager.KEY_FOLDER_URI, null).isNullOrBlank()) {
            return Result.success()
        }
        return try {
            MeroBackupManager.backupToFolder(context)
            Result.success()
        } catch (t: Throwable) {
            prefs.edit()
                .putBoolean(MeroBackupManager.KEY_LAST_OK, false)
                .putString(MeroBackupManager.KEY_LAST_ERROR, t.message ?: t.javaClass.simpleName)
                .apply()
            Result.retry()
        }
    }
}
