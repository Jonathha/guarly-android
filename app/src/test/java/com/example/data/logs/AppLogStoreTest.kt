package com.example.data.logs

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLogStoreTest {
    private fun withTempDir(block: (File) -> Unit) {
        val dir = Files.createTempDirectory("guarly-applog-test").toFile()
        try {
            block(dir)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun previousExitDiagnosticsIncludeCrashAndAnrButNotNormalTermination() {
        assertEquals("ANR", AppLogStore.previousExitLabel(android.app.ApplicationExitInfo.REASON_ANR))
        assertEquals("CRASH_NATIVE", AppLogStore.previousExitLabel(android.app.ApplicationExitInfo.REASON_CRASH_NATIVE))
        assertEquals("CRASH", AppLogStore.previousExitLabel(android.app.ApplicationExitInfo.REASON_CRASH))
        assertEquals("LOW_MEMORY", AppLogStore.previousExitLabel(android.app.ApplicationExitInfo.REASON_LOW_MEMORY))
        assertEquals("SIGNALED", AppLogStore.previousExitLabel(android.app.ApplicationExitInfo.REASON_SIGNALED))
        assertEquals("INITIALIZATION_FAILURE", AppLogStore.previousExitLabel(android.app.ApplicationExitInfo.REASON_INITIALIZATION_FAILURE))
        assertEquals(null, AppLogStore.previousExitLabel(android.app.ApplicationExitInfo.REASON_EXIT_SELF))
        assertEquals(null, AppLogStore.previousExitLabel(android.app.ApplicationExitInfo.REASON_USER_REQUESTED))
    }

    @Test
    fun retainedDiagnosticKeepsStableStageAndElapsedDuration() {
        val message = AppLogStore.diagnosticMessage("MainActivity.localPreparation", "Concluída", 125L)
        val line = AppLogStore.formatLine(AppLogStore.Level.IMPORTANT, "startup", message)
        assertTrue(line.contains("stage=MainActivity.localPreparation"))
        assertTrue(line.contains("elapsed=125ms"))
        assertFalse(AppLogStore.diagnosticMessage("MainActivity.onCreate", "Iniciada", -1).contains("elapsed="))
    }

    @Test
    fun chainedErrorKeepsOriginsAndNeverRawMessages() {
        val error = IllegalStateException("outer sensitive", IllegalArgumentException("middle sensitive",
            java.net.UnknownHostException("inner sensitive")))
        val line = AppLogStore.formatLine(AppLogStore.Level.ERROR, "startup", "Falha", error)
        assertTrue(line.contains("cause=IllegalArgumentException"))
        assertTrue(line.contains("cause2=UnknownHostException"))
        assertTrue(line.contains("causeOrigin2="))
        assertFalse(line.contains("sensitive"))
    }

    @Test
    fun storesMilestonesAndErrorsButNotRoutineInfo() = withTempDir { dir ->
        val writer = AppLogStore.LocalLogWriter(
            dir = dir,
            generalLimitBytes = 1024L,
            importantLimitBytes = 4096L
        )
        writer.appendSync(
            AppLogStore.Level.INFO,
            AppLogStore.formatLine(AppLogStore.Level.INFO, "app", "opened", timestampMs = 1_700_000_000_000L)
        )
        writer.appendSync(
            AppLogStore.Level.IMPORTANT,
            AppLogStore.formatLine(AppLogStore.Level.IMPORTANT, "app", "verified startup", timestampMs = 1_700_000_000_500L)
        )
        writer.appendSync(
            AppLogStore.Level.ERROR,
            AppLogStore.formatLine(AppLogStore.Level.ERROR, "billing", "failed", timestampMs = 1_700_000_001_000L)
        )

        assertTrue(writer.isImportantOnlyMode())
        val content = writer.readAllForTest()
        assertFalse(content.contains("[INFO] [app] opened"))
        assertTrue(content.contains("[IMPORTANT] [app] verified startup"))
        assertTrue(content.contains("[ERROR] [billing] failed"))
    }

    @Test
    fun milestonesContinueAcrossSegmentRotation() = withTempDir { dir ->
        val writer = AppLogStore.LocalLogWriter(dir, generalLimitBytes = 160L, importantLimitBytes = 2048L)
        for (i in 1..7) {
            writer.appendSync(AppLogStore.Level.IMPORTANT,
                AppLogStore.formatLine(AppLogStore.Level.IMPORTANT, "app", "verified event $i"))
            writer.appendSync(AppLogStore.Level.INFO,
                AppLogStore.formatLine(AppLogStore.Level.INFO, "app", "routine tick $i"))
        }
        assertTrue(dir.listFiles()!!.count { it.name.startsWith("journal-") } > 1)
        val content = AppLogStore.LocalLogWriter(dir, 160L, 2048L).readAllForTest()
        assertTrue(content.contains("verified event 1"))
        assertTrue(content.contains("verified event 7"))
        assertFalse(content.contains("routine tick"))
        assertFalse(content.contains("[INFO]"))
    }

    @Test
    fun trimsOldestCompleteLinesWhenImportantLimitExceeded() = withTempDir { dir ->
        val writer = AppLogStore.LocalLogWriter(
            dir = dir,
            generalLimitBytes = 100L,
            importantLimitBytes = 250L
        )
        for (i in 1..10) {
            val idx = i.toString().padStart(2, '0')
            writer.appendSync(
                AppLogStore.Level.ERROR,
                AppLogStore.formatLine(
                    AppLogStore.Level.ERROR,
                    "t",
                    "err-$idx xxxxxxxxxxxxxxx",
                    timestampMs = 1_700_000_000_000L + i * 1_000L
                )
            )
        }

        assertTrue(writer.isImportantOnlyMode())
        assertTrue(writer.currentSizeBytes() <= 250L)
        val content = writer.readAllForTest()
        assertFalse(content.contains("err-01"))
        assertTrue(content.contains("err-10"))
        val linePattern = Regex("""^\d{4}-\d{2}-\d{2}T.*\[ERROR] \[t] err-\d{2} x+$""")
        val lines = content.lineSequence().filter { it.isNotEmpty() }.toList()
        assertTrue(lines.isNotEmpty())
        assertTrue(lines.all { linePattern.matches(it) })
    }

    @Test
    fun expandedJournalRetainsMoreThanOldLimitAndCopyRemainsBounded() = withTempDir { dir ->
        val writer = AppLogStore.LocalLogWriter(dir = dir)
        // More than 5 MiB, with non-secret, complete entries retained on disk.
        val body = "registro de inicialização ".repeat(120)
        for (i in 1..2100) {
            writer.appendSync(AppLogStore.Level.IMPORTANT,
                AppLogStore.formatLine(AppLogStore.Level.IMPORTANT, "startup", "evento-$i $body"))
        }
        val reopened = AppLogStore.LocalLogWriter(dir = dir)
        assertTrue(reopened.currentSizeBytes() > 5L * 1024 * 1024)
        assertTrue(reopened.currentSizeBytes() <= AppLogStore.IMPORTANT_LIMIT_BYTES)
        val payload = reopened.buildCopyPayload("H")
        assertTrue(payload.truncated)
        assertTrue(payload.text.length <= AppLogStore.CLIPBOARD_MAX_CHARS)
        assertTrue(payload.text.contains("evento-2100 "))
        assertFalse(payload.text.contains("evento-1 "))
        val journal = reopened.readAllForTest()
        assertTrue(journal.contains("evento-1 "))
        assertTrue(journal.contains("evento-2100 "))
    }

    @Test
    fun sanitizesSecretsAndKeys() {
        val raw = "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.abcdef1234567890 " +
            "license_key=LT-1234-ABCD-9999 GRLY-ABCD-1234-EFGH " +
            "permit=secretPermitValue receipt=rcpt123 signature=sig123 nonce=nonce123 " +
            "blob=ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        val sanitized = AppLogStore.sanitize(raw)

        assertFalse(sanitized.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(sanitized.contains("abcdef1234567890"))
        assertFalse(sanitized.contains("LT-1234-ABCD-9999"))
        assertFalse(sanitized.contains("GRLY-ABCD-1234-EFGH"))
        assertFalse(sanitized.contains("secretPermitValue"))
        assertFalse(sanitized.contains("rcpt123"))
        assertFalse(sanitized.contains("sig123"))
        assertFalse(sanitized.contains("nonce123"))
        assertFalse(sanitized.contains("ABCDEFGHIJKLMNOPQRSTUVWXYZ"))
        assertTrue(sanitized.contains("[REDACTED]"))
        assertTrue(sanitized.contains("[KEY]"))
    }

    @Test
    fun buildCopyPayloadReturnsEmptyWhenNoLogsAndNewestWhenTruncated() = withTempDir { dir ->
        val writer = AppLogStore.LocalLogWriter(
            dir = dir,
            generalLimitBytes = 4096L,
            importantLimitBytes = 8192L,
            maxCopyChars = 220
        )
        val empty = writer.buildCopyPayload("H")
        assertEquals("", empty.text)
        assertFalse(empty.truncated)
        assertEquals(0, empty.entryCount)

        for (i in 1..4) {
            writer.appendSync(
                AppLogStore.Level.IMPORTANT,
                AppLogStore.formatLine(AppLogStore.Level.IMPORTANT, "app", "entry-$i", timestampMs = 1_700_000_000_000L + i * 1_000L)
            )
        }
        val payload = writer.buildCopyPayload("H")
        assertTrue(payload.truncated)
        assertEquals(2, payload.entryCount)
        assertTrue(payload.text.contains("mode=important_only"))
        assertTrue(payload.text.length <= 220)
        assertTrue(payload.text.contains("entry-3"))
        assertTrue(payload.text.contains("entry-4"))
        assertFalse(payload.text.contains("entry-1"))
        assertFalse(payload.text.contains("entry-2"))
    }

    @Test
    fun isImportantLineMatchesOnlyImportantLevels() {
        assertFalse(AppLogStore.isImportantLine("2026-01-01T00:00:00.000Z [INFO] [app] ok"))
        assertFalse(AppLogStore.isImportantLine("2026-01-01T00:00:00.000Z [INFO] [app] embedded [ERROR] text"))
        assertTrue(AppLogStore.isImportantLine("2026-01-01T00:00:00.000Z [IMPORTANT] [app] verified"))
        assertTrue(AppLogStore.isImportantLine("2026-01-01T00:00:00.000Z [WARN] [app] warn"))
        assertTrue(AppLogStore.isImportantLine("2026-01-01T00:00:00.000Z [ERROR] [app] err"))
        assertTrue(AppLogStore.isImportantLine("2026-01-01T00:00:00.000Z [CRITICAL] [app] crit"))
        assertTrue(AppLogStore.isImportantLine("2026-01-01T00:00:00.000Z [CRASH] [crash] boom"))
    }

    @Test
    fun resolvesCallerFileLineAndMethodSkippingStoreFrames() {
        val stack = arrayOf(
            StackTraceElement("com.example.data.logs.AppLogStore", "resolveCaller", "AppLogStore.kt", 180),
            StackTraceElement("com.example.data.logs.AppLogStore", "log", "AppLogStore.kt", 130),
            StackTraceElement("com.example.data.logs.AppLogStore\$Companion", "info", "AppLogStore.kt", 105),
            StackTraceElement("com.example.license.CreditsClient", "postJson", "CreditsClient.kt", 348)
        )
        assertEquals("CreditsClient.kt:348#CreditsClient.postJson", AppLogStore.resolveCaller(stack))

        val noFile = arrayOf(
            StackTraceElement("com.example.license.CreditsClient", "postJson", null, 348)
        )
        assertEquals("CreditsClient.postJson:348", AppLogStore.resolveCaller(noFile))
    }

    @Test
    fun copiedReleaseLogKeepsCallerAndThrownLocationWithoutMapId() = withTempDir { dir ->
        val map = "r8-map-id-" + "a".repeat(64)
        val source = AppLogStore.formatFrame(StackTraceElement("com.example.MainActivity", "onCreate", map, 21))
        val error = SecurityException("token=hidden").apply {
            stackTrace = arrayOf(StackTraceElement("android.app.ContextImpl", "startServiceCommon", "ContextImpl.java", 75))
        }
        val writer = AppLogStore.LocalLogWriter(dir)
        writer.appendSync(AppLogStore.Level.ERROR, AppLogStore.formatLine(
            AppLogStore.Level.ERROR, "overlay", "PanelAttempt.start", error, source = source
        ))
        val copy = writer.buildCopyPayload("Guarly").text
        assertTrue(copy, copy.contains("[MainActivity.onCreate:21]"))
        assertTrue(copy, copy.contains("origin=ContextImpl.java:75#ContextImpl.startServiceCommon"))
        assertFalse(copy.contains("hidden"))
        assertFalse(copy.contains("r8-map-id"))
    }

    @Test
    fun formatLineIncludesThreadSourceAndExceptionCause() {
        val root = IllegalArgumentException("token invalid").apply {
            stackTrace = arrayOf(StackTraceElement("Client", "parse", "Client.kt", 34))
        }
        val error = IllegalStateException("request failed", root)
        val line = AppLogStore.formatLine(
            level = AppLogStore.Level.ERROR,
            tag = "billing",
            message = "Falha na requisição",
            throwable = error,
            timestampMs = 1_700_000_000_000L,
            threadName = "worker-1",
            source = "CreditsClient.kt:396#CreditsClient.request"
        )
        assertTrue(line.contains("[ERROR] [billing] [t=worker-1] [CreditsClient.kt:396#CreditsClient.request]"))
        assertTrue(line.contains("err=IllegalStateException"))
        assertTrue(line.contains("cause=IllegalArgumentException"))
        assertFalse(line.contains("request failed"))
        assertFalse(line.contains("token invalid"))
        assertTrue(line.contains("causeOrigin=Client.kt:34#Client.parse"))
        assertTrue(AppLogStore.isImportantLine(line))
    }

    @Test
    fun sanitizesQuotedSecretsAndPersonalIdentifiersIncludingMetadata() {
        val raw = """{"api_key":"quoted secret \" with spaces","deviceId":"private-device-id","password":"another secret"} KEY-a1b2
            https://private.example/path?key=query-secret user@example.test
            123e4567-e89b-12d3-a456-426614174000 aa:bb:cc:dd:ee:ff 192.168.1.2 2001:db8::1
            /data/user/0/private.app/files/private-token HTTP 403 APK_VERSION_NOT_LISTED""".trimIndent()
        val sanitized = AppLogStore.sanitize(raw)
        for (secret in listOf("quoted secret", "with spaces", "private-device-id", "another secret",
            "KEY-a1b2", "private.example", "query-secret", "user@example.test",
            "123e4567", "aa:bb", "192.168.1.2", "2001:db8::1", "private-token")) {
            assertFalse("$secret remained: $sanitized", sanitized.contains(secret))
        }
        assertTrue(sanitized.contains("HTTP 403 APK_VERSION_NOT_LISTED"))
        val line = AppLogStore.formatLine(AppLogStore.Level.ERROR, "user@example.test",
            "HTTP 403", IllegalStateException("arbitrary unlabelled secret"),
            threadName = "KEY-a1b2", source = "user@example.test")
        assertFalse(line.contains("user@example.test"))
        assertFalse(line.contains("KEY-a1b2"))
        assertFalse(line.contains("arbitrary unlabelled secret"))
        assertTrue(line.contains("HTTP 403"))
        assertTrue(line.contains("err=IllegalStateException"))
    }

    @Test
    fun migratesLegacyWholeRecordsWithRedactionAndNoDuplicateImport() = withTempDir { dir ->
        val general = File(dir, "general.log")
        val important = File(dir, "important.log")
        val head = AppLogStore.formatLine(AppLogStore.Level.INFO, "app", "old verified context")
        val error = AppLogStore.formatLine(AppLogStore.Level.ERROR, "app", "old error token=private123")
        val another = "2026-01-01T00:00:00.000Z [ERROR] [app] legacy exception | err=IllegalStateException: arbitrary hidden words | origin=Source.java:1#method | at raw private path\n"
        val oldCommand = "2026-01-01T00:00:00.000Z [ERROR] [shizuku] [ShizukuProcessHelper.kt:1#execute] Erro ao executar comando via Shizuku: input text hiddenShortValue | err=IllegalStateException: hidden rest\n"
        val oldRequest = "2026-01-01T00:00:00.000Z [WARN] [billing] Requisição /private/action HTTP 403 unknownShortPayload\n"
        general.writeText(head + error + oldCommand + oldRequest + "partial-untouched-no-newline")
        important.writeText(error + another)
        val writer = AppLogStore.LocalLogWriter(dir)
        val copy = writer.buildCopyPayload("H").text
        assertTrue(copy.contains("old verified context"))
        assertEquals(1, Regex("old error").findAll(copy).count())
        assertFalse(copy.contains("private123"))
        assertFalse(copy.contains("arbitrary hidden words"))
        assertFalse(copy.contains("raw private path"))
        assertFalse(copy.contains("partial-untouched"))
        assertFalse(copy.contains("hiddenShortValue"))
        assertFalse(copy.contains("unknownShortPayload"))
        assertFalse(copy.contains("/private/action"))
        assertTrue(copy.contains("Falha ao executar via Shizuku"))
        assertTrue(copy.contains("Requisição HTTP 403"))
        assertTrue(copy.contains("err=IllegalStateException"))
        assertFalse(general.exists())
        assertFalse(important.exists())
        assertTrue(File(dir, "legacy-journal").isDirectory)
        val reopened = AppLogStore.LocalLogWriter(dir).buildCopyPayload("H").text
        assertEquals(copy, reopened)
    }

    @Test
    fun failedLegacyPublishKeepsOriginalAndCanStillCopySafely() = withTempDir { dir ->
        val old = File(dir, "general.log")
        old.writeText("unknown raw hidden data\n2026-01-01T00:00:00.000Z [ERROR] [app] key=private123 recover me\n")
        val blocker = File(dir, "legacy-journal")
        blocker.writeText("blocked target")
        val writer = AppLogStore.LocalLogWriter(dir)
        val fallback = writer.buildCopyPayload("H").text
        assertTrue(old.exists())
        assertTrue(fallback.contains("recover me"))
        assertFalse(fallback.contains("private123"))
        assertFalse(fallback.contains("unknown raw hidden data"))
        blocker.delete()
        writer.prepare()
        assertFalse(old.exists())
        assertTrue(writer.readAllForTest().contains("recover me"))
    }

    @Test
    fun repairsInterruptedTailAndClipsUtf8WithoutSplittingUnicode() = withTempDir { dir ->
        val writer = AppLogStore.LocalLogWriter(dir, 180L, 1024L)
        writer.appendSync(AppLogStore.Level.ERROR, AppLogStore.formatLine(AppLogStore.Level.ERROR, "app", "first"))
        val segment = dir.listFiles()!!.single { it.name.startsWith("journal-") }
        segment.appendBytes(byteArrayOf(0xE2.toByte(), 0x82.toByte()))
        val restarted = AppLogStore.LocalLogWriter(dir, 180L, 1024L)
        restarted.appendSync(AppLogStore.Level.ERROR, AppLogStore.formatLine(AppLogStore.Level.ERROR, "app", "next"))
        restarted.appendSync(AppLogStore.Level.ERROR,
            AppLogStore.formatLine(AppLogStore.Level.ERROR, "app", "large " + "😀".repeat(2000)))
        val content = restarted.readAllForTest()
        assertTrue(content.contains("large"))
        assertTrue(content.contains("...[truncated]"))
        assertFalse(content.contains("\uFFFD"))
        for (file in dir.listFiles()!!.filter { it.name.startsWith("journal-") }) {
            val bytes = file.readBytes()
            assertTrue(bytes.last() == '\n'.code.toByte())
            java.nio.charset.StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes))
        }
    }

    @Test
    fun crashSidecarSurvivesWriterReopenAndDoesNotImportTwice() = withTempDir { dir ->
        val writer = AppLogStore.LocalLogWriter(dir, 4096L, 131072L)
        val orphan = File(dir, "crash-orphan.writing")
        orphan.writeText("incomplete")
        val fatal = AppLogStore.formatLine(AppLogStore.Level.CRASH, "crash", "fatal event")
        writer.writeCrashSidecar(listOf(
            AppLogStore.formatLine(AppLogStore.Level.WARN, "app", "pending context key=secretABC")
        ), fatal)
        assertFalse(orphan.exists())
        assertEquals(1, dir.listFiles()!!.count { it.name.endsWith(".pending") })
        val reopened = AppLogStore.LocalLogWriter(dir, 4096L, 131072L)
        val content = reopened.readAllForTest()
        assertTrue(content.contains("pending context"))
        assertFalse(content.contains("secretABC"))
        assertEquals(1, Regex("fatal event").findAll(content).count())
        assertEquals(0, dir.listFiles()!!.count { it.name.endsWith(".pending") })
        assertEquals(content, AppLogStore.LocalLogWriter(dir, 4096L, 131072L).readAllForTest())
    }

    @Test
    fun crashSidecarsAreBoundedAndRetainNewest() = withTempDir { dir ->
        val writer = AppLogStore.LocalLogWriter(dir, 4096L, 131072L)
        repeat(30) { i ->
            writer.writeCrashSidecar(emptyList(), AppLogStore.formatLine(
                AppLogStore.Level.CRASH, "crash", "fatal-$i " + "aá".repeat(1000)))
        }
        val sidecars = dir.listFiles()!!.filter { it.name.endsWith(".pending") }
        assertTrue(sidecars.sumOf { it.length() } <= 131072L / 8L)
        assertTrue(sidecars.any { it.readText().contains("fatal-29") })
        val reopened = AppLogStore.LocalLogWriter(dir, 4096L, 131072L)
        assertTrue(reopened.readAllForTest().contains("fatal-29"))
        assertTrue(reopened.currentSizeBytes() <= 131072L)
    }

    @Test
    fun failurePruningAfterConfirmedWriteDoesNotDuplicateOrContinueWriting() = withTempDir { dir ->
        var deletionAllowed = false
        val writer = AppLogStore.LocalLogWriter(dir, 80L, 205L, deleteSegment = {
            deletionAllowed && it.delete()
        })
        fun append(i: Int) = writer.appendSync(AppLogStore.Level.ERROR,
            AppLogStore.formatLine(AppLogStore.Level.ERROR, "app", "entry-$i xyzxyzxyzxyzxyz"))
        append(1); append(2); append(3)
        val written = dir.listFiles()!!.filter { it.name.startsWith("journal-") }.joinToString("") { it.readText() }
        assertEquals(1, Regex("entry-3").findAll(written).count())
        try {
            append(4)
            throw AssertionError("expected retention failure before append")
        } catch (_: java.io.IOException) {}
        val blocked = dir.listFiles()!!.filter { it.name.startsWith("journal-") }.joinToString("") { it.readText() }
        assertFalse(blocked.contains("entry-4"))
        deletionAllowed = true
        append(4)
        val final = writer.readAllForTest()
        assertEquals(1, Regex("entry-4").findAll(final).count())
        assertTrue(Regex("entry-3").findAll(final).count() <= 1)
    }

    @Test
    fun concurrentWritersPreserveCompleteRecords() = withTempDir { dir ->
        val writer = AppLogStore.LocalLogWriter(dir, 1024L, 262144L)
        val threads = (0..3).map { worker ->
            Thread {
                repeat(25) { index ->
                    writer.appendSync(AppLogStore.Level.WARN, AppLogStore.formatLine(
                        AppLogStore.Level.WARN, "test", "worker-$worker event-$index"))
                }
            }.apply { start() }
        }
        threads.forEach { it.join() }
        val lines = writer.readAllForTest().lineSequence().filter { it.isNotBlank() }.toList()
        assertEquals(100, lines.size)
        assertTrue(lines.all { AppLogStore.isImportantLine(it) })
        assertTrue(writer.buildCopyPayload("H").text.length <= AppLogStore.CLIPBOARD_MAX_CHARS)
    }

    @Test
    fun boundedQueuePrioritizesErrorsAndReportsDroppedEvents() {
        val q = AppLogStore.PendingBuffer(limit = 3)
        fun offer(level: AppLogStore.Level, text: String) = q.offer(AppLogStore.Pending(level,
            AppLogStore.formatLine(level,"test",text)))
        offer(AppLogStore.Level.IMPORTANT, "first milestone")
        offer(AppLogStore.Level.ERROR, "actual error")
        offer(AppLogStore.Level.IMPORTANT, "second milestone")
        offer(AppLogStore.Level.CRITICAL, "critical error")
        offer(AppLogStore.Level.ERROR, "second actual error")
        assertEquals(3, q.size)
        val messages = generateSequence { q.poll()?.line }.toList()
        assertTrue(messages.any { it.contains("actual error") })
        assertTrue(messages.any { it.contains("critical error") })
        assertTrue(messages.any { it.contains("IMPORTANT=2") })
        assertFalse(messages.any { it.contains("first milestone") })
    }

    @Test
    fun deduplicatesExactWarningsOnlyAndPreservesRecoveryStateTransitions() {
        val q = AppLogStore.PendingBuffer(limit = 20, duplicateWindowNanos = 100)
        fun warn(ts: Long, thread: String = "worker-1") = AppLogStore.Pending(AppLogStore.Level.WARN,
            AppLogStore.formatLine(AppLogStore.Level.WARN, "ping", "indisponível",
                timestampMs = 1_700_000_000_000L + ts, threadName = thread, source = "Ping.java:1#check"))
        q.offer(warn(1), now = 1)
        q.offer(warn(2, "worker-2"), now = 2)
        q.offer(warn(3), now = 3)
        q.offer(AppLogStore.Pending(AppLogStore.Level.IMPORTANT, AppLogStore.formatLine(
            AppLogStore.Level.IMPORTANT, "ping", "restabelecido")), now = 4)
        q.offer(warn(5), now = 5)
        q.offer(warn(6), now = 6)
        q.flushRepeats()
        val messages = generateSequence { q.poll()?.line }.toList()
        assertEquals(5, messages.size)
        assertTrue(messages[0].contains("indisponível"))
        assertTrue(messages[1].contains("Repetido mais 2"))
        assertTrue(messages[2].contains("restabelecido"))
        assertTrue(messages[3].contains("indisponível"))
        assertTrue(messages[4].contains("Repetido mais 1"))
        q.offer(warn(10), now = 10)
        q.offer(warn(200), now = 200)
        assertTrue(generateSequence { q.poll()?.line }.count() >= 2)
    }

    @Test
    fun asciiBoundaryRedactionPreservesAdjacentDelimitersAndTimestamp() {
        val raw = "2026-01-01T12:34:56.789Z " +
            "(01:23:45:67:89:ab,ab-cd-ef-12-34-56) " +
            "10.0.0.1,192.168.0.2 [2001:db8::1] [::1] [2001:db8:1:2:3:4:5:6] " +
            "file=/data/user/0/private.app/files/local-secret " +
            "windows=C:\\Users\\private-user\\document.txt " +
            "blob1=" + "aB".repeat(24) + ",blob2=" + "cD".repeat(24) + " HTTP 403"
        val safe = AppLogStore.sanitize(raw)
        assertTrue(safe, safe.contains("2026-01-01T12:34:56.789Z"))
        assertTrue(safe, safe.contains("([ENDERECO],[ENDERECO])"))
        assertTrue(safe, safe.contains("[ENDERECO],[ENDERECO]"))
        assertTrue(safe, safe.contains("[[ENDERECO]] [[ENDERECO]] [[ENDERECO]]"))
        assertTrue(safe, safe.contains("file=[CAMINHO]"))
        assertTrue(safe, safe.contains("windows=[CAMINHO]"))
        assertTrue(safe, safe.contains("blob1=[REDACTED],blob2=[REDACTED] HTTP 403"))
        assertFalse(safe.contains("local-secret"))
        assertFalse(safe.contains("private-user"))
        assertEquals("safe value\nnext", AppLogStore.sanitize("safe\u0001value\nnext"))
    }
}
