package com.bontecou.whereday.platform.myself

import android.content.Context
import androidx.work.*
import com.bontecou.whereday.platform.AppGraph
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/**
 * Sends "Also send history" in the background after connecting, a chunk of days per run on any network, and enqueues the
 * next chunk until it is done. Progress is kept per day, so a stopped worker resumes where it left off.
 */
class MyselfSendWorker(context:Context,parameters:WorkerParameters):CoroutineWorker(context,parameters) {
    override suspend fun doWork():Result {
        val graph=AppGraph.from(applicationContext)
        return try {
            graph.journalClear.awaitReady()
            val account=graph.myself
            val run=account.sendHistory(CHUNK_DAYS)
            when {
                run==null->Result.success()
                run.failure==MyselfRunFailure.network->Result.retry()
                // The person has to act (sign in, storage, plan, consent); the Archive shows it, and Send now resumes.
                run.failure!=null->Result.success()
                else->{if(account.sendState.value.historyPending) enqueue(applicationContext);Result.success()}
            }
        } catch(e:Exception) {
            if(e is CancellationException) throw e
            Result.retry()
        }
    }

    companion object {
        const val CHUNK_DAYS=30
        private const val NAME="whereday-myselfmd-history"

        fun enqueue(context:Context) {
            val request=OneTimeWorkRequestBuilder<MyselfSendWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,1,TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME,ExistingWorkPolicy.APPEND_OR_REPLACE,request)
        }

        fun cancel(context:Context) {WorkManager.getInstance(context).cancelUniqueWork(NAME)}
    }
}
