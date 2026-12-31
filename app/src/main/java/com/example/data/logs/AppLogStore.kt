package com.example.data.logs

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import com.example.BuildConfig
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

object AppLogStore {
    const val GENERAL_LIMIT_BYTES: Long = 1_048_576L // 1 MB
    const val IMPORTANT_LIMIT_BYTES: Long = 10_485_760L // 10 MiB
    // Android Binder clipboard limit is ~1 MB; UTF-16 Strings take 2 bytes per char.
    const val CLIPBOARD_MAX_CHARS: Int = 400_000
    internal const val MAX_ENTRY_CHARS: Int = 4_000
    private const val MAX_STACK_LINES: Int = 12
    private const val MAX_PENDING = 512
    private const val MAX_CRASH_CONTEXT_BYTES = 64 * 1024
    private const val CRASH_WAIT_MS = 350L

    enum class Level(val label: String, val important: Boolean) {
        INFO("INFO", false),
        IMPORTANT("IMPORTANT", true),
        WARN("WARN", true),
        ERROR("ERROR", true),
        CRITICAL("CRITICAL", true),
        CRASH("CRASH", true)
    }

    data class CopyPayload(
        val text: String,
        val truncated: Boolean,
        val entryCount: Int,
        val importantOnlyMode: Boolean
    )

    private val crashHandlerInstalled = AtomicBoolean(false)
    private val crashCaptureStarted = AtomicBoolean(false)
    private val installLock = Any()
    private val pendingLock = Any()
    internal data class Pending(val level: Level, val line: String)
    internal class PendingBuffer(
        private val limit: Int = MAX_PENDING,
        private val duplicateWindowNanos: Long = TimeUnit.SECONDS.toNanos(30),
        private val maxRecent: Int = 128
    ) {
        private data class Recent(val key: String, val entry: Pending, var since: Long, var repeats: Long = 0)
        private val entries = ArrayDeque<Pending>()
        private val omitted = LongArray(Level.values().size)
        private val recent = LinkedHashMap<String, Recent>()
        val size: Int get() = entries.size

        private val tagPattern by lazy { Regex("""^\S+ \[[^\]]+\] \[([^\]]+)\]""") }
        private val threadPattern by lazy { Regex(""" \[t=[^\]]+\]""") }

        fun offer(entry: Pending, now: Long = System.nanoTime()) {
            val tag = tagPattern.find(entry.line)?.groupValues?.get(1) ?: "app"
            val key = entry.line.substringAfter(' ').replaceFirst(threadPattern, "")
            val previous = recent[tag]
            val duplicateCandidate = entry.level == Level.WARN || entry.level == Level.ERROR
            if (previous != null) {
                if (duplicateCandidate && key == previous.key &&
                    now - previous.since in 0L until duplicateWindowNanos) {
                    previous.repeats++
                    return
                }
                // Never hide a recurrence after a different state/milestone
                // on the same tag. Flush its counter before the transition.
                emitRepeat(previous)
                recent.remove(tag)
            }
            if (duplicateCandidate) {
                if (recent.size >= maxRecent && recent.isNotEmpty()) {
                    val iterator = recent.entries.iterator()
                    emitRepeat(iterator.next().value)
                    iterator.remove()
                }
                recent[tag] = Recent(key, entry, now)
            }
            enqueue(entry)
        }

        private fun emitRepeat(record: Recent) {
            if (record.repeats == 0L) return
            val timestamp = utcFormat.get()?.format(Date()) ?: "unknown"
            enqueue(Pending(record.entry.level,
                "$timestamp ${record.entry.line.substringAfter(' ').trimEnd()} | Repetido mais ${record.repeats} vez(es)\n"))
            record.repeats = 0L
        }

        fun flushRepeats() {
            for (record in recent.values) emitRepeat(record)
        }

        fun retry(entry: Pending) = enqueue(entry, front = true)

        private fun enqueue(entry: Pending, front: Boolean = false) {
            if (entries.size >= limit) {
                var victim: Pending? = null
                for (candidate in entries) {
                    if (candidate.level.ordinal <= entry.level.ordinal &&
                        (victim == null || candidate.level.ordinal < victim.level.ordinal)) {
                        victim = candidate
                    }
                }
                if (victim == null) {
                    omitted[entry.level.ordinal]++
                    return
                }
                entries.removeFirstOccurrence(victim)
                omitted[victim.level.ordinal]++
            }
            if (front) entries.addFirst(entry) else entries.addLast(entry)
        }

        fun poll(): Pending? {
            val next = entries.pollFirst()
            if (next != null) return next
            if (omitted.all { it == 0L }) return null
            val summary = Level.values().filter { omitted[it.ordinal] != 0L }
                .joinToString(", ") { "${it.label}=${omitted[it.ordinal]}" }
            omitted.fill(0L)
            return Pending(Level.WARN, formatLine(
                Level.WARN, "logs", "Fila local cheia; eventos anteriores omitidos: $summary"
            ))
        }

        fun crashContext(): List<String> {
            val selected = ArrayDeque<String>()
            var bytes = 0
            val iterator = entries.descendingIterator()
            while (iterator.hasNext()) {
                val entry = iterator.next().line
                val size = entry.toByteArray(StandardCharsets.UTF_8).size
                if (bytes + size > MAX_CRASH_CONTEXT_BYTES) break
                selected.addFirst(entry)
                bytes += size
            }
            return selected.toList()
        }
    }

    private val pending = PendingBuffer()
    private var drainScheduled = false
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "guarly-local-logs").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY + 1
        }
    }

    @Volatile
    private var writer: LocalLogWriter? = null

    private val utcFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
    }

    // Keep ICU compilation out of the object's class initializer. If a
    // platform rejects a diagnostic pattern, the log call fails closed
    // (the existing catch drops that entry) rather than leaking raw data or
    // preventing the application from starting.
    // Explicit credential fields, including escaped quoted JSON values.
    private val kvSecretRegex by lazy { Regex(
        """(?i)\b(key|license_?key|api_?key|access_?token|refresh_?token|id_?token|token|permit|receipt|signature|proof_?signature|identity_?proof_?signature|nonce|secret|password|authorization|cookie|set-cookie|credential|session_?id|device_?id|account_?id|user_?id|android_?id|serial|imei|email|username|display_?name)\b(["']?\s*[:=]\s*)(?:"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|[^"',\s;}&]+)"""
    ) }
    private val bearerRegex by lazy { Regex("""(?i)\bBearer\s+[A-Za-z0-9\-._~+/]+=*""") }
    private val jwtRegex by lazy { Regex("""\beyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+(?:\.[A-Za-z0-9_-]+)?\b""") }
    private val licenseKeyRegex by lazy { Regex("""(?i:\b(?:KEY|LT|GRLY)(?:[-_][A-Z0-9]{2,})+\b)|\b[A-Z0-9]{2,8}(?:-[A-Z0-9]{4,}){2,}\b""") }
    private val urlRegex by lazy { Regex("""(?i)\b(?:https?|wss?|ftp)://[^\s"'<>]+""") }
    private val emailRegex by lazy { Regex("""(?i)\b[A-Z0-9._%+\-]+@[A-Z0-9.\-]+\.[A-Z]{2,}\b""") }
    private val uuidRegex by lazy { Regex("""(?i)\b[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\b""") }
    // Android's ICU treats "[:..." as a special character-set expression.
    // Capture the left boundary instead of using a lookbehind; keep that
    // delimiter on replacement and leave the right boundary unconsumed.
    private val macRegex by lazy { Regex("""(?i)(^|[^A-Z0-9_:])(?:[0-9a-f]{2}(?::|-)){5}[0-9a-f]{2}(?![A-Z0-9_:])""") }
    private val ipv4Regex by lazy { Regex("""(^|[^A-Za-z0-9_.])(?:[0-9]{1,3}\.){3}[0-9]{1,3}(?![A-Za-z0-9_.])""") }
    private val ipv6Regex by lazy { Regex("""(?i)(^|[^A-Z0-9_:])(?:(?:[0-9a-f]{1,4}:){7}[0-9a-f]{1,4}|(?:[0-9a-f]{1,4}:){0,7}[0-9a-f]{0,4}::(?:[0-9a-f]{1,4}:){0,7}[0-9a-f]{0,4})(?![A-Z0-9_:])""") }
    private val pathRegex by lazy { Regex("""(?i)(^|[^A-Z0-9_.])(?:/(?:data/(?:user(?:_de)?|data|local/tmp)|storage|sdcard|mnt|home|Users)/[^\s"'<>]+|[A-Z]:\\(?:Users|Documents and Settings)\\[^\s"'<>]+)""") }
    private val longBlobRegex by lazy { Regex("""(^|[^-A-Za-z0-9_])[-A-Za-z0-9_+/]{40,}={0,2}(?![-A-Za-z0-9_])""") }
    private val metadataRegex by lazy { Regex("""[^-A-Za-z0-9_.:$<>#]""") }

    @JvmStatic
    fun install(context: Context) {
        val app = context.applicationContext
        synchronized(installLock) {
            if (writer == null) {
                try {
                    val base = app.noBackupFilesDir ?: app.filesDir
                    writer = LocalLogWriter(File(base, "app_logs"))
                } catch (_: Throwable) {
                    // A later installation may still succeed.
                    return
                }
            }
            if (crashHandlerInstalled.compareAndSet(false, true)) {
                val previous = Thread.getDefaultUncaughtExceptionHandler()
                Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                    try {
                        if (crashCaptureStarted.compareAndSet(false, true)) {
                            captureCrash(thread, throwable)
                        }
                    } catch (_: Throwable) {
                        // Never mask the original crash.
                    } finally {
                        previous?.uncaughtException(thread, throwable)
                    }
                }
            }
        }
        // Maintenance and existing pending events run off the UI thread.
        scheduleDrain()
    }

    private fun captureCrash(thread: Thread, throwable: Throwable) {
        val target = writer ?: return
        val line = formatLine(
            level = Level.CRASH,
            tag = "crash",
            message = "Exceção não tratada",
            throwable = throwable,
            threadName = thread.name,
            source = resolveThrowableOrigin(throwable)
        )
        // Do not wait on the regular writer lock (which may be held by the
        // crashing thread or an unrelated slow I/O). A small independent file
        // survives a process exit and is merged on the next normal opening.
        val recent = synchronized(pendingLock) {
            pending.flushRepeats()
            pending.crashContext()
        }
        val completed = CountDownLatch(1)
        try {
            Thread({
                try { target.writeCrashSidecar(recent, line) }
                catch (_: Throwable) { }
                finally { completed.countDown() }
            }, "guarly-crash-log").apply { isDaemon = true }.start()
            completed.await(CRASH_WAIT_MS, TimeUnit.MILLISECONDS)
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (_: Throwable) {
            // Do not prevent Android's regular crash handling.
        }
    }

    // Java's uncaught exception handler cannot observe ANRs, native crashes or
    // Android killing the process. Keep the existing exit summary and, in a
    // separate background worker, a bounded symbolic main-thread ANR sample.
    // Never persist the system trace or description, process IDs or arguments.
    @Synchronized
    fun recordPreviousProcessExits(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val target = writer ?: return
        try {
            val prefs = context.getSharedPreferences("app_log_diagnostics", Context.MODE_PRIVATE)
            val last = prefs.getLong("last_exit_timestamp", 0L)
            val manager = context.getSystemService(ActivityManager::class.java) ?: return
            val history = manager.getHistoricalProcessExitReasons(context.packageName, 0, 16)
            val exits = history.filter { it.timestamp > last }.sortedBy { it.timestamp }
            for (exit in exits) {
                val reason = previousExitLabel(exit.reason) ?: continue
                target.appendSync(Level.WARN, formatLine(
                    level = Level.WARN,
                    tag = "process",
                    timestampMs = exit.timestamp,
                    message = "Encerramento anterior registrado pelo Android: $reason; status=${exit.status}; importance=${exit.importance}"
                ))
            }
            exits.lastOrNull()?.let {
                prefs.edit().putLong("last_exit_timestamp", it.timestamp).commit()
            }
            // The last ANR may have been recorded by an earlier version that
            // only exported the exit reason. Attempt it once if Android still
            // retains the trace, without replaying the rest of the history.
            history.filter { it.reason == ApplicationExitInfo.REASON_ANR }
                .maxByOrNull { it.timestamp }?.let { exit ->
                    if (exit.timestamp > prefs.getLong("last_anr_trace_timestamp", 0L)) {
                        scheduleAnrTrace(target, prefs, exit)
                    }
                }
        } catch (_: Exception) {
            // Diagnostics must never prevent startup.
        }
    }

    // Only one isolated ANR stream reader. A slow system trace must never
    // hold AppLogStore's monitor or the main/normal log-writing thread.
    private val anrTraceRunning = AtomicBoolean()
    private val anrTraceExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "guarly-anr-diagnostic").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY + 1
        }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.R)
    private fun scheduleAnrTrace(
        target: LocalLogWriter,
        prefs: android.content.SharedPreferences,
        exit: ApplicationExitInfo
    ) {
        if (!anrTraceRunning.compareAndSet(false, true)) return
        try {
            anrTraceExecutor.execute {
                try {
                    if (exit.timestamp <= prefs.getLong("last_anr_trace_timestamp", 0L)) return@execute
                    val summary = try {
                        exit.traceInputStream?.use { stream ->
                            AnrMainThreadTrace.summarize(stream, exit.pid, exit.processName)
                        }
                    } catch (_: Exception) { null }
                    target.appendSync(Level.WARN, formatLine(
                        level = Level.WARN,
                        tag = "process",
                        timestampMs = exit.timestamp,
                        message = summary?.let { "ANR: amostra da thread principal: $it" }
                            ?: "ANR: pilha da thread principal indisponível"
                    ))
                    prefs.edit().putLong("last_anr_trace_timestamp", exit.timestamp).commit()
                } catch (_: Exception) {
                    // No trace failure may interrupt normal logs or app startup.
                } finally {
                    anrTraceRunning.set(false)
                }
            }
        } catch (_: Exception) {
            anrTraceRunning.set(false)
        }
    }

    internal fun previousExitLabel(reason: Int): String? = when (reason) {
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
        ApplicationExitInfo.REASON_CRASH -> "CRASH"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INITIALIZATION_FAILURE"
        else -> null
    }

    @JvmStatic
    @JvmOverloads
    fun info(tag: String, message: String, throwable: Throwable? = null) =
        log(Level.INFO, tag, message, throwable)

    /** An explicit success/state transition worth keeping with diagnostics. */
    @JvmStatic
    @JvmOverloads
    fun milestone(tag: String, message: String, throwable: Throwable? = null) =
        log(Level.IMPORTANT, tag, message, throwable)

    /** Explicit retained diagnostic; stable semantic origin survives R8 obfuscation. */
    @JvmStatic
    @JvmOverloads
    fun diagnostic(tag: String, stage: String, message: String, elapsedMs: Long = -1L) {
        try { log(Level.IMPORTANT, tag, diagnosticMessage(stage, message, elapsedMs)) }
        catch (_: Throwable) { /* Diagnostics must not alter the application flow. */ }
    }

    internal fun diagnosticMessage(stage: String, message: String, elapsedMs: Long): String {
        val label = metadata(stage, 96, "unknown")
        val duration = if (elapsedMs >= 0L) "; elapsed=${elapsedMs}ms" else ""
        return "stage=$label; $message$duration"
    }

    @JvmStatic
    @JvmOverloads
    fun warn(tag: String, message: String, throwable: Throwable? = null) =
        log(Level.WARN, tag, message, throwable)

    @JvmStatic
    @JvmOverloads
    fun error(tag: String, message: String, throwable: Throwable? = null) =
        log(Level.ERROR, tag, message, throwable)

    @JvmStatic
    @JvmOverloads
    fun critical(tag: String, message: String, throwable: Throwable? = null) =
        log(Level.CRITICAL, tag, message, throwable)

    @JvmStatic
    fun log(level: Level, tag: String, message: String, throwable: Throwable? = null) {
        // Routine lifecycle/polling/telemetry is deliberately not persisted.
        if (!level.important) return
        try {
            val entry = Pending(level, formatLine(
                level = level,
                tag = tag,
                message = message,
                throwable = throwable,
                threadName = Thread.currentThread().name,
                source = resolveCaller()
            ))
            synchronized(pendingLock) { pending.offer(entry) }
            scheduleDrain()
        } catch (_: Throwable) {
            // Logging must never break app execution.
        }
    }

    private fun scheduleDrain() {
        synchronized(pendingLock) {
            val target = writer ?: return
            if (drainScheduled) return
            drainScheduled = true
            try {
                executor.execute { drain(target) }
            } catch (_: Throwable) {
                drainScheduled = false
            }
        }
    }

    private fun drain(target: LocalLogWriter) {
        try { target.prepare() }
        catch (_: Throwable) {
            synchronized(pendingLock) { drainScheduled = false }
            return
        }
        while (true) {
            val entry = synchronized(pendingLock) {
                val next = pending.poll()
                if (next == null) drainScheduled = false
                next
            } ?: return
            try {
                target.appendSync(entry.level, entry.line)
            } catch (_: Throwable) {
                // A full disk/temporary I/O failure must neither spin nor lose an
                // accepted event silently. A later log/export retries bounded state.
                synchronized(pendingLock) {
                    pending.retry(entry)
                    drainScheduled = false
                }
                return
            }
        }
    }

    @JvmStatic
    fun flush(timeoutMs: Long = 1_500L) {
        if (writer == null) return
        synchronized(pendingLock) { pending.flushRepeats() }
        scheduleDrain()
        try {
            executor.submit { }.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (_: Throwable) {
            // Copy returns the latest safely retained records if this budget expires.
        }
    }

    @JvmStatic
    fun buildCopyPayload(context: Context): CopyPayload {
        install(context)
        flush()
        val target = writer ?: return CopyPayload("", false, 0, false)
        val header = buildHeader()
        return target.buildCopyPayload(header)
    }

    private fun buildHeader(): String {
        val abi = Build.SUPPORTED_ABIS?.firstOrNull().orEmpty().ifEmpty { "unknown" }
        val pid = android.os.Process.myPid()
        return "Guarly Logs | v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}, ${BuildConfig.BUILD_TYPE}) | " +
            "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) | " +
            "${Build.MANUFACTURER} ${Build.MODEL} ($abi) | pid=$pid"
    }

    internal fun formatFrame(frame: StackTraceElement): String {
        val simpleClass = frame.className.substringAfterLast('.')
        val method = frame.methodName
        // A release map ID is not a file name. It can crowd out the method before export.
        val file = frame.fileName?.takeUnless { it.startsWith("r8-map-id-") || it == "SourceFile" }
        val line = frame.lineNumber
        return when {
            !file.isNullOrBlank() && line > 0 -> "$file:$line#$simpleClass.$method"
            !file.isNullOrBlank() -> "$file#$simpleClass.$method"
            line > 0 -> "$simpleClass.$method:$line"
            else -> "$simpleClass.$method"
        }
    }

    internal fun resolveCaller(stack: Array<StackTraceElement> = Throwable().stackTrace): String {
        val storeName = AppLogStore::class.java.name
        val frame = stack.firstOrNull { elem ->
            val cls = elem.className
            cls != storeName &&
                !cls.startsWith("$storeName$") &&
                cls != "java.lang.Thread" &&
                cls != "dalvik.system.VMStack"
        }
        return if (frame != null) formatFrame(frame) else "unknown"
    }

    internal fun resolveThrowableOrigin(throwable: Throwable): String {
        val frame = throwable.stackTrace.firstOrNull()
            ?: throwable.cause?.stackTrace?.firstOrNull()
        return if (frame != null) formatFrame(frame) else "unknown"
    }

    internal fun sanitize(raw: String): String {
        var text = raw
        text = urlRegex.replace(text, "[URL]")
        text = bearerRegex.replace(text, "Bearer [REDACTED]")
        text = jwtRegex.replace(text, "[REDACTED]")
        text = kvSecretRegex.replace(text) { match ->
            "${match.groupValues[1]}${match.groupValues[2]}[REDACTED]"
        }
        text = licenseKeyRegex.replace(text, "[KEY]")
        text = emailRegex.replace(text, "[EMAIL]")
        text = uuidRegex.replace(text, "[ID]")
        text = macRegex.replace(text) { it.groupValues[1] + "[ENDERECO]" }
        text = ipv4Regex.replace(text) { it.groupValues[1] + "[ENDERECO]" }
        text = ipv6Regex.replace(text) { it.groupValues[1] + "[ENDERECO]" }
        text = pathRegex.replace(text) { it.groupValues[1] + "[CAMINHO]" }
        text = longBlobRegex.replace(text) { it.groupValues[1] + "[REDACTED]" }
        return buildString(text.length) {
            for (char in text) append(if (Character.isISOControl(char) && char != '\r' && char != '\n') ' ' else char)
        }
    }

    private fun metadata(raw: String, max: Int, fallback: String): String =
        sanitize(raw).replace(metadataRegex, "_").take(max).ifEmpty { fallback }

    internal fun formatLine(
        level: Level,
        tag: String,
        message: String,
        throwable: Throwable? = null,
        timestampMs: Long = System.currentTimeMillis(),
        threadName: String? = null,
        source: String? = null
    ): String {
        val ts = utcFormat.get()?.format(Date(timestampMs)) ?: timestampMs.toString()
        val safeTag = metadata(tag, 24, "app")
        val meta = buildString {
            append(ts)
            append(" [").append(level.label).append(']')
            append(" [").append(safeTag).append(']')
            if (!threadName.isNullOrBlank()) {
                val safeThread = metadata(threadName, 32, "unknown")
                append(" [t=").append(safeThread).append(']')
            }
            if (!source.isNullOrBlank()) {
                val safeSource = metadata(source, 96, "unknown")
                append(" [").append(safeSource).append(']')
            }
        }
        val base = buildString {
            append(message.replace("\r", " ").replace("\n", " | ").trim())
            if (throwable != null) {
                append(" | ")
                append(summarizeThrowable(throwable))
            }
        }
        val sanitized = sanitize(base)
        val clipped = if (sanitized.length > MAX_ENTRY_CHARS) {
            val end = if (Character.isHighSurrogate(sanitized[MAX_ENTRY_CHARS - 1]))
                MAX_ENTRY_CHARS - 1 else MAX_ENTRY_CHARS
            sanitized.take(end) + "...[truncated]"
        } else {
            sanitized
        }
        return "$meta $clipped\n"
    }

    private fun summarizeThrowable(throwable: Throwable): String {
        // Throwable.message / printStackTrace include arbitrary request bodies,
        // file names, credentials and native command arguments. Keep type and
        // bounded source frames only; callers may supply a safe contextual text.
        return buildString {
            append("err=").append(throwable.javaClass.simpleName.ifEmpty { throwable.javaClass.name })
            append(" | origin=").append(resolveThrowableOrigin(throwable))
            val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Throwable, Boolean>())
            seen.add(throwable)
            var cause = throwable.cause
            var depth = 0
            while (cause != null && depth < 3) {
                val current = cause ?: break
                if (!seen.add(current)) break
                val suffix = if (depth == 0) "" else (depth + 1).toString()
                append(" | cause").append(suffix).append('=').append(current.javaClass.simpleName.ifEmpty { current.javaClass.name })
                append(" | causeOrigin").append(suffix).append('=').append(resolveThrowableOrigin(current))
                cause = current.cause
                depth++
            }
            val frames = throwable.stackTrace.take(MAX_STACK_LINES)
                .joinToString(" | ") { formatFrame(it) }
            if (frames.isNotEmpty()) append(" | ").append(frames)
        }
    }

    private val importantLineRegex by lazy { Regex(
        """^\d{4}-\d{2}-\d{2}T\S+ \[(?:IMPORTANT|WARN|ERROR|CRITICAL|CRASH)\] """
    ) }

    internal fun isImportantLine(line: String): Boolean =
        importantLineRegex.containsMatchIn(line)

    private val knownLineRegex by lazy { Regex(
        """^\d{4}-\d{2}-\d{2}T\S+ \[(?:INFO|IMPORTANT|WARN|ERROR|CRITICAL|CRASH)\] """
    ) }

    internal fun sanitizeHistoricalLine(line: String): String {
        val marker = line.indexOf(" | err=")
        val prefix = if (marker < 0) line else line.substring(0, marker)
        // These known old call sites copied arbitrary command arguments and
        // server code/path into the message. Remove that payload entirely
        // during migration; retain the action/HTTP status and safe metadata.
        val safePrefix = prefix
            .replace(Regex("""(\] )Erro ao executar comando via Shizuku:.*$"""),
                "$1Falha ao executar via Shizuku")
            .replace(Regex("""(\] )Requisição .*? HTTP (\d{3})(?:\s+.*)?$"""),
                "$1Requisição HTTP $2")
            .replace(Regex("""(\] )Game Space (prepare|dispatch) (expirado|recusado): HTTP (\d{3})(?:\s+.*)?$"""),
                "$1Game Space $2 $3: HTTP $4")
        // Older versions appended arbitrary Throwable.message and the full
        // stack trace. Retain the typed first exception and caller metadata;
        // do not interpret arbitrary old text as a trusted source field.
        val typed = if (marker < 0) null else
            Regex("""^err=([A-Za-z0-9_.$]{0,87}(?:Exception|Error|Throwable))(?=:|\s|$)""")
                .find(line.substring(marker + 3))?.groupValues?.get(1)
        val safe = if (typed == null) safePrefix else "$safePrefix | err=$typed"
        return sanitize(safe)
    }

    /**
     * Whole-record segmented journal. Only explicit milestones/errors are
     * appended; historical valid lines are migrated once, even old INFOs.
     * At most the configured total budget is retained in complete segments.
     */
    internal class LocalLogWriter(
        private val dir: File,
        private val generalLimitBytes: Long = GENERAL_LIMIT_BYTES,
        private val importantLimitBytes: Long = IMPORTANT_LIMIT_BYTES,
        private val maxCopyChars: Int = CLIPBOARD_MAX_CHARS,
        private val deleteSegment: (File) -> Boolean = { it.delete() }
    ) {
        private val lock = Any()
        private val legacyDir = File(dir, "legacy-journal")
        private val legacyStage = File(dir, ".legacy-stage")
        private val totalLimit = importantLimitBytes.coerceAtLeast(1L)
        // Reserve a bounded share for the independent crash writer. It never
        // has to delete or wait on the normal journal to retain the fatal event.
        private val crashReserve = minOf(totalLimit / 8, MAX_CRASH_CONTEXT_BYTES.toLong() * 4)
        private val journalLimit = (totalLimit - crashReserve).coerceAtLeast(1L)
        private val segmentLimit = minOf(generalLimitBytes, journalLimit).coerceAtLeast(1L)
        private val journalPattern by lazy { Regex("""^journal-(\d{18})\.log$""") }
        private val legacyPattern by lazy { Regex("""^legacy-(\d{18})\.log$""") }
        private val crashPattern by lazy { Regex("""^crash-[A-Za-z0-9-]+\.pending$""") }
        private val crashWritingPattern by lazy { Regex("""^crash-[A-Za-z0-9-]+\.writing$""") }
        private val crashFilesLock = Any()
        private var crashStage: File? = null
        private val maxRecordBytes = 32 * 1024
        private var prepared = false

        private fun ensureDir() {
            if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) {
                throw java.io.IOException("Local log directory unavailable")
            }
        }

        fun isImportantOnlyMode(): Boolean = true

        fun currentSizeBytes(): Long = synchronized(lock) {
            prepareLocked()
            (segmentsLocked() + crashSidecarsLocked()).sumOf { it.length() }
        }

        fun prepare() = synchronized(lock) {
            prepareLocked()
        }

        fun appendSync(level: Level, line: String) {
            if (!level.important) return
            synchronized(lock) {
                prepareLocked()
                val bytes = recordBytes(line)
                if (bytes.isEmpty()) return
                var target = liveSegmentsLocked().lastOrNull()
                if (target != null) repairTail(target)
                if (target == null || target.length() + bytes.size > segmentLimit) {
                    target = nextSegmentLocked()
                }
                // The stream is closed and synced before old segments are pruned.
                FileOutputStream(target, true).use {
                    it.write(bytes)
                    it.fd.sync()
                }
                // The record above is already confirmed. A cleanup failure
                // must not cause the caller to append it a second time.
                try { pruneLocked() } catch (_: java.io.IOException) {
                    // prepareLocked will retry pruning before any new write.
                }
            }
        }

        /**
         * Never split a surrogate or UTF-8 character, even when a test or
         * damaged legacy file contains an overlong record. Keep a complete
         * final newline. New formatLine records normally fit far below 32KiB.
         */
        private fun recordBytes(line: String, budget: Long = journalLimit): ByteArray {
            val cap = minOf(maxRecordBytes.toLong(), budget).coerceAtLeast(0L).toInt()
            if (cap < 2) return ByteArray(0)
            val clean = sanitize(line.trimEnd('\r', '\n').replace("\r", " ").replace("\n", " | "))
            val bytes = (clean + "\n").toByteArray(StandardCharsets.UTF_8)
            if (bytes.size <= cap) return bytes
            val marker = "...[truncated]\n"
            val markerSize = marker.toByteArray(StandardCharsets.UTF_8).size
            if (cap < markerSize + 1) return ByteArray(0)
            var size = 0
            var end = 0
            while (end < clean.length) {
                val cp = clean.codePointAt(end)
                val count = Character.charCount(cp)
                val encoded = clean.substring(end, end + count).toByteArray(StandardCharsets.UTF_8).size
                if (size + encoded + markerSize > cap) break
                end += count
                size += encoded
            }
            return (clean.substring(0, end) + marker).toByteArray(StandardCharsets.UTF_8)
        }

        private fun prepareLocked() {
            ensureDir()
            if (!prepared) {
                cleanupOrphanCrashWrites()
                migrateLegacyLocked()
                for (file in segmentsLocked()) repairTail(file)
                prepared = true
            }
            mergeCrashSidecarsLocked()
            pruneLocked()
        }

        private fun sortedFiles(parent: File, pattern: Regex): List<File> =
            parent.listFiles()?.filter { it.isFile && pattern.matches(it.name) }
                ?.sortedBy { it.name } ?: emptyList()

        private fun liveSegmentsLocked(): List<File> = sortedFiles(dir, journalPattern)
        private fun crashSidecarsLocked(): List<File> =
            sortedFiles(dir, crashPattern).sortedBy { it.lastModified() }

        private fun cleanupOrphanCrashWrites() = synchronized(crashFilesLock) {
            for (file in sortedFiles(dir, crashWritingPattern)) {
                if (file != crashStage) file.delete()
            }
        }

        private fun segmentsLocked(): List<File> =
            sortedFiles(legacyDir, legacyPattern) + liveSegmentsLocked()

        private fun nextSegmentLocked(): File {
            val last = liveSegmentsLocked().lastOrNull()?.name
                ?.removePrefix("journal-")?.removeSuffix(".log")?.toLongOrNull() ?: 0L
            // Monotonic segment order, independent of the wall clock.
            return File(dir, "journal-${(last + 1).toString().padStart(18, '0')}.log")
        }

        /**
         * Migrate old storage without deleting the only copy. Build a sanitized
         * staged directory, fsync every complete record segment, then atomically
         * rename the directory. A killed process before rename leaves original
         * logs intact; after rename the marker directory prevents duplicate import.
         */
        private fun migrateLegacyLocked() {
            val general = File(dir, "general.log")
            val important = File(dir, "important.log")
            // Interrupted old compaction can leave complete extra records in
            // its temp files. Merge valid unique records, without preferring a
            // temp over the authoritative old files.
            val temporary = File(dir, "important.log.tmp")
            val oldTrim = File(dir, "trim.log.tmp")
            val inputs = listOf(general, important, temporary, oldTrim).filter { it.isFile }
            if (legacyDir.isDirectory) {
                for (file in inputs) file.delete()
                if (legacyStage.exists()) legacyStage.deleteRecursively()
                return
            }
            if (inputs.isEmpty()) return
            if (legacyStage.exists() && !legacyStage.deleteRecursively())
                throw java.io.IOException("Local migration staging unavailable")
            if (!legacyStage.mkdir()) throw java.io.IOException("Local migration staging unavailable")
            // A normal old general.log was bounded at 1MiB; interrupted
            // compaction may duplicate its error lines in important.log.
            val duplicateIndex = HashSet<String>()
            val dedupeNeeded = inputs.size > 1
            var stageIndex = 0L
            var current: File? = null
            var stream: FileOutputStream? = null
            var size = 0L
            fun closeSegment() {
                val out = stream ?: return
                stream = null
                try { out.fd.sync() } finally { out.close() }
            }
            try {
                for (file in inputs) {
                    readCompleteLines(file) { line ->
                        if (!knownLineRegex.containsMatchIn(line)) return@readCompleteLines
                        val safe = sanitizeHistoricalLine(line)
                        if (dedupeNeeded) {
                            if (duplicateIndex.contains(safe)) return@readCompleteLines
                            // A corrupt/very large legacy file must not expand an
                            // unbounded in-memory index. Beyond this cap preserve
                            // the record even if that may retain a duplicate.
                            if (duplicateIndex.size < 16_384) duplicateIndex.add(safe)
                        }
                        val bytes = recordBytes(safe)
                        if (bytes.isEmpty()) return@readCompleteLines
                        if (current == null || size + bytes.size > segmentLimit) {
                            closeSegment()
                            stageIndex++
                            current = File(legacyStage, "legacy-${stageIndex.toString().padStart(18, '0')}.log")
                            stream = FileOutputStream(current, false)
                            size = 0L
                        }
                        stream?.write(bytes)
                        size += bytes.size
                    }
                }
                closeSegment()
                // Publish only after all staged data is complete. Never delete
                // a destination as a fallback for an unsuccessful rename.
                if (!legacyStage.renameTo(legacyDir))
                    throw java.io.IOException("Local log migration not published")
                for (file in inputs) file.delete()
            } finally {
                stream?.close()
            }
        }

        /** Ignore a partial tail left by process death or an interrupted write. */
        private fun repairTail(file: File) {
            if (file.length() == 0L) return
            RandomAccessFile(file, "rw").use { raf ->
                val buffer = ByteArray(4096)
                var end = raf.length()
                while (end > 0) {
                    val start = maxOf(0L, end - buffer.size)
                    val count = (end - start).toInt()
                    raf.seek(start)
                    raf.readFully(buffer, 0, count)
                    for (i in count - 1 downTo 0) {
                        if (buffer[i] == '\n'.code.toByte()) {
                            val length = start + i + 1
                            if (length != raf.length()) raf.setLength(length)
                            return
                        }
                    }
                    end = start
                }
                raf.setLength(0L)
            }
        }

        /** Stream bounded whole records without retaining the complete 5MiB file. */
        private fun readCompleteLines(file: File, reader: (String) -> Unit) {
            FileInputStream(file).buffered().use { input ->
                val line = ByteArrayOutputStream(256)
                var oversized = false
                while (true) {
                    val value = input.read()
                    if (value == -1) break
                    if (value == '\n'.code) {
                        if (!oversized && line.size() != 0) {
                            try {
                                val decoded = StandardCharsets.UTF_8.newDecoder()
                                    .decode(java.nio.ByteBuffer.wrap(line.toByteArray())).toString()
                                reader(decoded.trimEnd('\r'))
                            } catch (_: java.nio.charset.CharacterCodingException) {
                                // Do not retain malformed bytes as a fake record.
                            }
                        }
                        line.reset()
                        oversized = false
                    } else if (!oversized) {
                        if (line.size() < maxRecordBytes) line.write(value) else oversized = true
                    }
                }
                // No newline means a write was interrupted; do not export it.
            }
        }

        /**
         * Uncaught handler writes independently of the normal lock. Bound the
         * waiting caller separately. Completed sidecars are atomically moved
         * into the regular journal, never copied then deleted (no duplicate merge).
         */
        fun writeCrashSidecar(context: List<String>, crash: String) {
            ensureDir()
            val selected = ArrayDeque<ByteArray>()
            val budget = minOf(crashReserve, MAX_CRASH_CONTEXT_BYTES.toLong())
            val crashBytes = recordBytes(crash, budget)
            var used = crashBytes.size.toLong()
            if (used == 0L) return
            for (line in context.asReversed()) {
                val bytes = recordBytes(line, budget)
                if (bytes.isEmpty() || used + bytes.size > budget) break
                selected.addFirst(bytes)
                used += bytes.size
            }
            selected.addLast(crashBytes)
            val stage = synchronized(crashFilesLock) {
                cleanupOrphanCrashWrites()
                File.createTempFile("crash-", ".writing", dir).also { crashStage = it }
            }
            try {
                FileOutputStream(stage, false).use { out ->
                    for (bytes in selected) out.write(bytes)
                    out.fd.sync()
                }
                val published = File(dir, stage.name.removeSuffix(".writing") + ".pending")
                if (!stage.renameTo(published)) return
                // A repeated fatal-start loop before journal initialization
                // must not accumulate arbitrarily many independent files.
                val complete = crashSidecarsLocked()
                var bytes = complete.sumOf { it.length() }
                for (file in complete) {
                    if (bytes <= crashReserve) break
                    if (file == published) continue
                    val length = file.length()
                    if (file.delete()) bytes -= length
                }
            } finally {
                // If published, stage no longer exists. Never expose partial text.
                synchronized(crashFilesLock) {
                    if (stage.exists()) stage.delete()
                    if (crashStage == stage) crashStage = null
                }
            }
        }

        private fun mergeCrashSidecarsLocked() {
            val pending = crashSidecarsLocked()
            for (file in pending) {
                if (!file.exists()) continue
                // A published sidecar is complete; move it atomically as its
                // own segment. If rename fails, retain it for the next attempt.
                val target = nextSegmentLocked()
                if (!file.renameTo(target)) continue
            }
        }

        private fun pruneLocked() {
            val files = segmentsLocked()
            var bytes = files.sumOf { it.length() }
            for (file in files) {
                if (bytes <= journalLimit) break
                val length = file.length()
                if (!deleteSegment(file) && file.exists()) break
                bytes -= length
            }
            if (bytes > journalLimit) throw java.io.IOException("Local log retention unavailable")
        }

        fun buildCopyPayload(header: String): CopyPayload = synchronized(lock) {
            // If an atomic migration or disk cleanup cannot finish, the
            // already persisted original records can still be copied safely.
            try { prepareLocked() } catch (_: java.io.IOException) { }
            val modeLine = "${sanitize(header.replace("\r", " ").replace("\n", " "))} | mode=important_only\n"
            val notice = "[...logs anteriores omitidos pelo limite do clipboard...]\n"
            if (modeLine.length > maxCopyChars) return@synchronized CopyPayload("", true, 0, true)
            val budget = (maxCopyChars - modeLine.length - notice.length).coerceAtLeast(0)
            val selected = ArrayDeque<String>()
            var used = 0
            var seen = false
            var truncated = false
            val old = if (legacyDir.isDirectory) emptyList() else
                listOf("general.log", "important.log", "important.log.tmp", "trim.log.tmp")
                    .map { File(dir, it) }.filter { it.isFile }
            for (file in old + segmentsLocked() + crashSidecarsLocked()) {
                readCompleteLines(file) { line ->
                    if (line.isBlank() || (file in old && !knownLineRegex.containsMatchIn(line)))
                        return@readCompleteLines
                    seen = true
                    val safe = if (file in old) sanitizeHistoricalLine(line) else sanitize(line)
                    val cost = safe.length + 1
                    if (cost > budget) {
                        selected.clear()
                        used = 0
                        truncated = true
                        return@readCompleteLines
                    }
                    while (used + cost > budget && selected.isNotEmpty()) {
                        used -= selected.removeFirst().length + 1
                        truncated = true
                    }
                    selected.addLast(safe)
                    used += cost
                }
            }
            if (!seen) return@synchronized CopyPayload("", false, 0, true)
            val text = buildString {
                append(modeLine)
                if (truncated && modeLine.length + notice.length <= maxCopyChars) append(notice)
                for (line in selected) append(line).append('\n')
            }
            CopyPayload(text, truncated, selected.size, true)
        }

        fun readAllForTest(): String = synchronized(lock) {
            prepareLocked()
            buildString {
                for (file in segmentsLocked()) {
                    readCompleteLines(file) { append(it).append('\n') }
                }
            }
        }
    }
}
