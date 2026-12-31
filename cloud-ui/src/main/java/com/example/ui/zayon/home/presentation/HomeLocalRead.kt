package com.example.ui.zayon

/** Initial local data is independent of whether the verified Home can render.
 * A failed observation is not an observed empty library or zero balance. */
internal enum class HomeLocalReadStatus { PENDING, RESOLVED, UNAVAILABLE }

@ConsistentCopyVisibility
internal data class HomeLocalRead<T> private constructor(
    val status: HomeLocalReadStatus,
    val value: T?
) {
    fun resolved(result: T) = HomeLocalRead(HomeLocalReadStatus.RESOLVED, result)

    /** Preserve a previously observed result during a transient refresh failure. */
    fun unavailable(fallback: T? = null) =
        HomeLocalRead(HomeLocalReadStatus.UNAVAILABLE, value ?: fallback)

    /** Start the first local library read during composition, not only RESUMED.
     * Subsequent reads follow the existing foreground refresh policy. */
    fun shouldReadLibrary(resumed: Boolean) = status == HomeLocalReadStatus.PENDING || resumed

    companion object {
        fun <T> pending(): HomeLocalRead<T> = HomeLocalRead(HomeLocalReadStatus.PENDING, null)
    }
}

/** Wallet observations must never survive a cache authorization revision.
 * Unlike library refreshes, an account failure cannot keep a previous wallet:
 * a failed local read cannot establish that it belongs to the current KEY. */
@ConsistentCopyVisibility
internal data class HomeAccountRead<T> private constructor(
    val revision: Long,
    private val result: HomeLocalRead<T>
) {
    fun visibleValue(currentRevision: Long): T? =
        result.value.takeIf { revision == currentRevision }

    fun resolved(value: T) = HomeAccountRead(revision, result.resolved(value))

    fun unavailable(neutral: T) =
        HomeAccountRead(revision, HomeLocalRead.pending<T>().unavailable(neutral))

    companion object {
        fun <T> pending(revision: Long): HomeAccountRead<T> =
            HomeAccountRead(revision, HomeLocalRead.pending())
    }
}

/** AndroidView.update may run repeatedly before and after the actual first draw.
 * Report its initial binding once per physical View, with no data-read gate. */
internal class HomeInitialBinding<T : Any> {
    private var reported: T? = null
    fun claim(view: T): Boolean {
        if (reported === view) return false
        reported = view
        return true
    }
    fun release(view: T) {
        if (reported === view) reported = null
    }
}
