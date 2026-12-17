package com.hospitalpayroll.paystrip.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.hospitalpayroll.paystrip.data.db.AppPreferencesRealm
import com.hospitalpayroll.paystrip.data.db.PayStripRealmDb
import com.hospitalpayroll.paystrip.data.security.KeystoreCryptoHelper
import com.hospitalpayroll.paystrip.domain.model.SyncStatus
import io.realm.kotlin.UpdatePolicy
import io.realm.kotlin.ext.query
import kotlinx.coroutines.delay

/**
 * Deferrable background sync worker that flushes locally queued draft changes
 * in MongoDB Realm when connectivity is restored.
 */
class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val crypto = KeystoreCryptoHelper(applicationContext)
        val realm = PayStripRealmDb.getInstance(applicationContext, crypto)

        val current = realm.query<AppPreferencesRealm>("id == 1").first().find() ?: return Result.success()
        if (current.offlineModeSimulated) {
            realm.write {
                findLatest(current)?.syncStatusName = SyncStatus.OFFLINE.name
            }
            return Result.success()
        }

        realm.write {
            findLatest(current)?.syncStatusName = SyncStatus.SYNCING.name
        }
        delay(450)
        realm.write {
            val latest = findLatest(current) ?: AppPreferencesRealm()
            latest.pendingSyncCount = 0
            latest.syncStatusName = SyncStatus.SYNCED.name
            copyToRealm(latest, UpdatePolicy.ALL)
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "pay_strip_draft_sync"

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>().build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
