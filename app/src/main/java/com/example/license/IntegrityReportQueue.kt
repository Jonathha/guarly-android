package com.example.license

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.example.BuildConfig
import com.example.data.logs.AppLogStore
import com.example.data.net.BoundedJsonResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

/** Event-driven immediate delivery plus one network-constrained JobScheduler
 * job for durable recovery after the process is killed. Never renews a lease,
 * launches UI, or schedules periodic work. The vault is the only payload source. */
internal object IntegrityReportQueue {
    private const val JOB_ID = 0x47555249
    private val scope = CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val registered = AtomicBoolean(false)
    private val draining = AtomicBoolean(false)
    private val requested = AtomicBoolean(false)
    private val network = java.util.concurrent.atomic.AtomicReference<Network?>()
    private val mutex = kotlinx.coroutines.sync.Mutex()
    internal enum class Delivery { ACCEPTED, REJECTED, RETRY }

    fun start(context: Context) {
        val app=context.applicationContext
        // This is independent of opening/KEY validation. Do not read the
        // encrypted vault or talk to JobScheduler on the UI startup path.
        scope.launch { startInBackground(app) }
    }

    private fun startInBackground(app: Context) {
        if (registered.compareAndSet(false,true)) {
            val manager = app.getSystemService(ConnectivityManager::class.java)
            try {
                checkNotNull(manager).registerDefaultNetworkCallback(object: ConnectivityManager.NetworkCallback() {
                    override fun onCapabilitiesChanged(current: Network, caps: NetworkCapabilities) {
                        if (current != manager.activeNetwork) return
                        if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                            if (network.getAndSet(current) != current) scope.launch { requestDelivery(app) }
                        } else network.compareAndSet(current,null)
                    }
                    override fun onLost(current: Network) { network.compareAndSet(current,null) }
                })
            } catch (_: Exception) { registered.set(false) }
        }
        LicenseStorage.reconsiderUnavailableIntegrityReports(app)
        requestDelivery(app)
    }

    fun enqueue(context: Context, id: String, body: String) {
        if (!LicenseStorage.enqueueIntegrityReport(context,id,body)) {
            AppLogStore.error("integrity","Não foi possível guardar o relatório de integridade")
            return
        }
        requestDelivery(context.applicationContext)
    }

    internal fun jobInfo(context: Context) = android.app.job.JobInfo.Builder(JOB_ID,
        android.content.ComponentName(context, IntegrityReportDeliveryJob::class.java))
        .setRequiredNetworkType(android.app.job.JobInfo.NETWORK_TYPE_ANY)
        .setBackoffCriteria(30_000L,android.app.job.JobInfo.BACKOFF_POLICY_EXPONENTIAL)
        .setPersisted(true) // Existing RECEIVE_BOOT_COMPLETED permission; only queued evidence.
        .build()

    @Synchronized private fun ensureScheduled(context: Context) {
        if (!LicenseStorage.hasDeliverableIntegrityReports(context)) return
        runCatching {
            val jobs = checkNotNull(context.getSystemService(android.app.job.JobScheduler::class.java))
            if (jobs.getPendingJob(JOB_ID) == null)
                check(jobs.schedule(jobInfo(context)) == android.app.job.JobScheduler.RESULT_SUCCESS)
        }.onFailure { AppLogStore.warn("integrity", "Entrega de relatório aguardará reabertura ou conectividade") }
    }

    private fun validatedNetwork(context: Context): Boolean {
        val manager=context.getSystemService(ConnectivityManager::class.java) ?: return false
        return manager.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)==true
    }

    private fun requestDelivery(context: Context) {
        if (!LicenseStorage.hasDeliverableIntegrityReports(context)) return
        // Schedule before attempting IO; the job can resume a committed record if
        // Android kills this process. A direct attempt avoids initial job delay.
        ensureScheduled(context)
        requested.set(true)
        if (!draining.compareAndSet(false,true)) return
        scope.launch {
            try {
                while(requested.getAndSet(false)) drainOnce(context)
            } finally {
                draining.set(false)
                if(requested.get()) requestDelivery(context)
            }
        }
    }

    /** Return true only when there is deliverable evidence needing another try. */
    internal suspend fun drainOnce(context: Context): Boolean = mutex.withLock {
        if (!validatedNetwork(context)) return@withLock LicenseStorage.hasDeliverableIntegrityReports(context)
        val reports=LicenseStorage.pendingIntegrityReports(context)
        drainBatch(reports,{ validatedNetwork(context) },::send,
            { entry -> LicenseStorage.acknowledgeIntegrityReport(context,entry) },
            { entry -> LicenseStorage.markIntegrityReportRejected(context,entry) })
        LicenseStorage.hasDeliverableIntegrityReports(context)
    }

    // The actual delivery transaction is exercised with local, synthetic
    // evidence in unit tests; no test sends a request to the production Worker.
    internal fun drainBatch(reports: List<Pair<String,String>>, online: () -> Boolean,
        transmit: (String) -> Delivery, acknowledge: (String) -> Boolean, reject: (String) -> Boolean): Boolean {
        for ((entry,body) in reports) {
            if (!online()) return false
            when(transmit(body)) {
                Delivery.ACCEPTED -> if(!acknowledge(entry)) return false
                Delivery.REJECTED -> {
                    if(!reject(entry)) return false
                }
                Delivery.RETRY -> return false
            }
        }
        return true
    }

    internal fun classify(status: Int, reply: JSONObject?): Delivery = when {
        status in 200..299 && reply?.opt("success")==true && reply.opt("accepted")==true -> Delivery.ACCEPTED
        status in setOf(400,403,409,413) || (status==429 && reply?.optString("code")=="INTEGRITY_REPORT_LIMIT") -> Delivery.REJECTED
        else -> Delivery.RETRY
    }

    private fun send(body: String): Delivery = runCatching {
        val endpoint = URL(BuildConfig.LICENSE_API_BASE_URL.trimEnd('/')+"/api/cloud-update/integrity-report")
        require(endpoint.protocol == "https")
        val data = body.toByteArray(Charsets.UTF_8)
        require(data.size <= 8192)
        val connection=(endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod="POST"; instanceFollowRedirects=false; doOutput=true; useCaches=false
            connectTimeout=12_000; readTimeout=12_000
            setRequestProperty("Content-Type","application/json"); setFixedLengthStreamingMode(data.size)
        }
        try {
            connection.outputStream.use { it.write(data) }
            val status=connection.responseCode
            val stream=if(status in 200..299)connection.inputStream else connection.errorStream
            val reply=runCatching{JSONObject(BoundedJsonResponse.read(stream,BoundedJsonResponse.SMALL_BYTES))}.getOrNull()
            classify(status,reply)
        } finally { connection.disconnect() }
    }.getOrDefault(Delivery.RETRY)
}
