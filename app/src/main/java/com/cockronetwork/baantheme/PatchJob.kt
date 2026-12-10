package com.cockronetwork.baantheme

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/**
 * Daily background check for the content patch (new themes / pictures), so phones get them
 * even when the user only uses the widgets and never opens the app.
 * Runs about once a day when the phone has internet and the battery isn't low.
 */
class PatchJob : JobService() {
    @Volatile private var thread: Thread? = null

    override fun onStartJob(params: JobParameters): Boolean {
        thread = Thread {
            try { ContentPatch.syncNow(applicationContext) } catch (_: Throwable) {}
            jobFinished(params, false)
        }.also { it.start() }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = true // try again later

    companion object {
        private const val JOB_ID = 7301
        private const val DAY_MS = 24L * 60 * 60 * 1000

        fun schedule(c: Context) {
            try {
                val js = c.getSystemService(JobScheduler::class.java) ?: return
                if (js.getPendingJob(JOB_ID) != null) return // already scheduled
                val job = JobInfo.Builder(JOB_ID, ComponentName(c, PatchJob::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setRequiresBatteryNotLow(true)
                    .setPeriodic(DAY_MS)
                    .setPersisted(true) // survives a phone restart
                    .build()
                js.schedule(job)
            } catch (_: Exception) {}
        }
    }
}
