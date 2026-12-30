package com.example.cloud

data class CloudUpdateState(
    val active: CloudActiveRevision? = null,
    val busy: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0,
    val bytes: Long = 0,
    val totalBytes: Long = 0,
    val message: String = "",
    val finalValidation: Boolean = false,
    val cachedValidation: Boolean = false,
    val hasFailure: Boolean = false
) {
    companion object {
        /** This choice affects only the opening presentation, not access. */
        internal fun securityPreparation(readyCache: Boolean): CloudUpdateState =
            CloudUpdateState(busy = true, finalValidation = !readyCache, cachedValidation = readyCache)
    }
}

internal fun cloudTransferState(
    active: CloudActiveRevision?,
    progress: CloudTransferProgress,
    busy: Boolean,
    message: String
): CloudUpdateState =
    CloudUpdateState(active, busy, progress.completed, progress.total, progress.bytes,
        progress.totalBytes, message, cachedValidation = progress.total > 0 && progress.completed == progress.total)
