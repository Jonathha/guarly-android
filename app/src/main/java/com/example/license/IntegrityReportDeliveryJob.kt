package com.example.license

import android.app.job.JobParameters
import android.app.job.JobService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** One OS-managed delivery attempt for existing encrypted reports, never a
 * license synchronization or app/overlay restart. Bound by BIND_JOB_SERVICE. */
class IntegrityReportDeliveryJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob()+Dispatchers.Main)
    private var running: Job? = null
    override fun onStartJob(params: JobParameters): Boolean {
        val app=applicationContext
        running=scope.launch {
            val retry=try {
                kotlinx.coroutines.withContext(Dispatchers.IO) { IntegrityReportQueue.drainOnce(app) }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { LicenseStorage.hasDeliverableIntegrityReports(app) }
            running=null
            jobFinished(params,retry)
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        running=null
        return LicenseStorage.hasDeliverableIntegrityReports(applicationContext)
    }
    override fun onDestroy() { running?.cancel(); running=null; super.onDestroy() }
}
