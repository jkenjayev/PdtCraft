package uz.bellissimo.pdfcraft.data.notion

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import uz.bellissimo.pdfcraft.PdfCraftApp
import uz.bellissimo.pdfcraft.domain.NotionSchedule

/**
 * The background Notion check: one quiet sync, run by Android's JobScheduler only with a network
 * connection. Asks to be run again later when offline or when Notion is busy.
 */
class NotionSyncJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as? PdfCraftApp ?: return false
        running = scope.launch {
            val done = app.container.notion.syncInBackground()
            jobFinished(params, !done)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        return true
    }

    override fun onDestroy() {
        scope.coroutineContext[Job]?.cancel()
        super.onDestroy()
    }
}

/** Plans [NotionSyncJob] with the platform JobScheduler (no extra library); kept across restarts. */
class JobNotionScheduler(context: Context) : NotionScheduler {
    private val app = context.applicationContext
    private val jobs = app.getSystemService(JobScheduler::class.java)

    override fun apply(schedule: NotionSchedule) {
        if (schedule == NotionSchedule.OFF) {
            jobs.cancel(JOB_ID)
            return
        }
        val every = schedule.minutes * 60_000L
        // Same schedule already planned: keep it, so opening the app does not push it back.
        if (jobs.getPendingJob(JOB_ID)?.intervalMillis == every) return
        val job = JobInfo.Builder(JOB_ID, ComponentName(app, NotionSyncJob::class.java))
            .setPeriodic(every)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true)
            .build()
        jobs.schedule(job)
    }

    private companion object {
        const val JOB_ID = 4201
    }
}
