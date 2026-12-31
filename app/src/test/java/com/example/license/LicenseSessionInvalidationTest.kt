package com.example.license

import android.app.Activity
import android.app.Application
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.os.Looper
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.startup.InitializationProvider
import java.time.Duration
import kotlinx.coroutines.async
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LicenseSessionInvalidationTest {
    @After fun cleanup() {
        GameSpaceSession.onGrantChanged = null
        GameSpaceSession.set(null)
    }

    private fun deadline() = LicenseClient.GrantDeadline(
        System.currentTimeMillis() + 60_000L,
        SystemClock.elapsedRealtime() + 60_000L
    )

    @Test fun negotiatedProvisionalStartsCloudButNeverPublishesGameSpaceGrant() = kotlinx.coroutines.runBlocking {
        val gate=LicenseGateState()
        val revision=GameSpaceSession.revision()
        val now=System.currentTimeMillis()
        val pending=LicenseClient.GrantDeadline(now+60_000L,SystemClock.elapsedRealtime()+60_000L).withSession(
            requireNotNull(SessionLeaseContract.create(2,"provisional","a".repeat(64),
                "00000000-0000-4000-8000-000000000001",now,now+SessionLeaseContract.RENEW_MS,now+60_000L)))
        val old=deadline()
        assertTrue(GameSpaceSession.publish(old,revision))
        gate.published=old
        gate.grantRevision=revision
        gate.authorized=true
        gate.remoteConfirmed=true
        val result=LicenseClient.ActivationResult(true,"fixture",grant=pending,cloudKeyFingerprint="test",
            commercialAccess=CommercialAccess.ACTIVE)
        var acceptedCloud=false
        assertTrue(gate.acceptFresh(result,pending,revision,{true}) { acceptedCloud=true;true })
        assertTrue(acceptedCloud)
        assertTrue(gate.authorized) // Base presentation can be shown.
        assertFalse(gate.remoteConfirmed)
        org.junit.Assert.assertNull(gate.published)
        assertFalse(GameSpaceSession.confirmed())
        assertFalse(GameSpaceSession.publish(pending,revision))
        assertFalse(GameSpaceSession.activityAccess(revision))
    }

    @Test fun denialClearsLiveGrantAndRejectsLatePublish() {
        val revision = GameSpaceSession.revision()
        var callbacks = 0
        GameSpaceSession.onGrantChanged = Runnable { callbacks++ }
        val old = deadline()
        assertTrue(GameSpaceSession.publish(old, revision))
        assertTrue(GameSpaceSession.confirmed())
        assertTrue(GameSpaceSession.invalidate(revision, "Sessão recusada"))
        assertEquals(2, callbacks)
        assertFalse(GameSpaceSession.confirmed())
        assertEquals(0L, GameSpaceSession.remainingMs())
        assertEquals(revision + 1L, GameSpaceSession.revision())
        assertFalse(GameSpaceSession.publish(deadline(), revision))
        assertFalse(GameSpaceSession.invalidate(revision, "recusa atrasada"))
        assertFalse(GameSpaceSession.confirmed())
        assertEquals(2, callbacks)
        // A later online validation of the current revision may authorize again.
        assertTrue(GameSpaceSession.publish(deadline(), GameSpaceSession.revision()))
        assertTrue(GameSpaceSession.confirmed())
    }

    @Test fun activityFinishDoesNotDiscardProcessModelButFreshOwnerHasNoAuthority() {
        val owner=ProcessLicenseModels()
        val factory=androidx.lifecycle.ViewModelProvider(owner)
        val gate=factory[LicenseGateState::class.java]
        val update=factory[UpdateState::class.java]
        val revision=GameSpaceSession.revision()
        val grant=deadline()
        Robolectric.buildActivity(Activity::class.java).setup().use { first ->
            assertTrue(GameSpaceSession.publish(grant,revision))
            gate.authorized=true
            gate.remoteConfirmed=true
            gate.grantDeadline=grant
            gate.published=grant
            gate.grantRevision=revision
            first.get().finish()
        }
        Robolectric.buildActivity(Activity::class.java).setup().use {
            val reopened=androidx.lifecycle.ViewModelProvider(owner)
            org.junit.Assert.assertSame(gate,reopened[LicenseGateState::class.java])
            org.junit.Assert.assertSame(update,reopened[UpdateState::class.java])
            assertTrue(GameSpaceSession.ownsCurrent(gate.published,gate.grantRevision))
            val newProcess=ProcessLicenseModels()
            val fresh=androidx.lifecycle.ViewModelProvider(newProcess)[LicenseGateState::class.java]
            assertFalse(fresh.authorized)
            assertFalse(GameSpaceSession.ownsCurrent(fresh.published,fresh.grantRevision))
            newProcess.viewModelStore.clear()
            assertTrue(GameSpaceSession.ownsCurrent(grant,revision))
        }
        owner.viewModelStore.clear()
        assertFalse(GameSpaceSession.confirmed())
    }

    @Test fun onlyExactPublishedGrantMayRetainInteractionAcrossConcurrentRevocation() {
        val revision=GameSpaceSession.revision()
        val old=deadline()
        assertTrue(GameSpaceSession.publish(old,revision))
        assertFalse(GameSpaceSession.ownsCurrent(old.copy(),revision))
        assertTrue(GameSpaceSession.ownsCurrent(old,revision))
        val fresh=deadline()
        assertTrue(GameSpaceSession.publish(fresh,revision))
        assertFalse(GameSpaceSession.ownsCurrent(old,revision))
        assertFalse(GameSpaceSession.clear(old))
        assertTrue(GameSpaceSession.ownsCurrent(fresh,revision))
        assertTrue(GameSpaceSession.invalidate(revision,"Licença revogada"))
        assertFalse(GameSpaceSession.ownsCurrent(fresh,revision))
        assertFalse(GameSpaceSession.publish(old,revision))
        val expired=LicenseClient.GrantDeadline(System.currentTimeMillis()-1,SystemClock.elapsedRealtime()-1)
        assertTrue(GameSpaceSession.publish(expired,GameSpaceSession.revision()))
        assertFalse(GameSpaceSession.ownsCurrent(expired,GameSpaceSession.revision()))
    }

    @Test fun freshGrantPublishesOnlyAfterCloudAcceptanceAndCurrentPolicy() = kotlinx.coroutines.runBlocking {
        val gate=LicenseGateState()
        val revision=GameSpaceSession.revision()
        val old=deadline()
        assertTrue(GameSpaceSession.publish(old,revision))
        gate.authorized=true
        gate.remoteConfirmed=true
        gate.grantDeadline=old
        gate.published=old
        gate.grantRevision=revision
        gate.grantKeyFingerprint="old-test-fingerprint"
        gate.publishedKeyFingerprint=gate.grantKeyFingerprint
        val fresh=old.copy() // Equal values, distinct exact publication identity.
        val result=LicenseClient.ActivationResult(true,"fixture signed result",grant=fresh,cloudKeyFingerprint="test-fingerprint", commercialAccess=CommercialAccess.ACTIVE)
        var policy=true
        val entered=kotlinx.coroutines.CompletableDeferred<Unit>()
        val resume=kotlinx.coroutines.CompletableDeferred<Boolean>()
        val pending=async {
            gate.acceptFresh(result,fresh,revision,{policy}) { entered.complete(Unit); resume.await() }
        }
        entered.await()
        org.junit.Assert.assertSame(old,gate.published)
        assertTrue(GameSpaceSession.ownsCurrent(old,revision))
        assertFalse(GameSpaceSession.ownsCurrent(fresh,revision))
        policy=false
        resume.complete(true)
        assertFalse(pending.await())
        org.junit.Assert.assertSame(old,gate.published)
        assertTrue(GameSpaceSession.ownsCurrent(old,revision))
        policy=true
        assertFalse(gate.acceptFresh(result,fresh,revision,{policy}) { false })
        assertTrue(GameSpaceSession.ownsCurrent(old,revision))
        assertTrue(gate.acceptFresh(result,fresh,revision,{policy}) { true })
        org.junit.Assert.assertSame(fresh,gate.published)
        assertTrue(GameSpaceSession.ownsCurrent(fresh,revision))
        assertFalse(GameSpaceSession.ownsCurrent(old,revision))
        val replacement=deadline()
        val replacementResult=result.copy(grant=replacement)
        val enteredAgain=kotlinx.coroutines.CompletableDeferred<Unit>()
        val resumeAgain=kotlinx.coroutines.CompletableDeferred<Boolean>()
        val late=async {
            gate.acceptFresh(replacementResult,replacement,revision,{policy}) { enteredAgain.complete(Unit); resumeAgain.await() }
        }
        enteredAgain.await()
        assertTrue(GameSpaceSession.invalidate(revision,"Atualização obrigatória ou KEY recusada"))
        resumeAgain.complete(true)
        assertFalse(late.await())
        assertFalse(GameSpaceSession.confirmed())
        assertFalse(GameSpaceSession.ownsCurrent(replacement,revision))
        gate.clearPublished()
    }

    @Test fun commercialSuspensionNeverCallsCloudAuthorizerAndRenewalReusesSameRevision() = kotlinx.coroutines.runBlocking {
        val gate = LicenseGateState()
        val revision = GameSpaceSession.revision()
        val old = deadline()
        val active = LicenseClient.ActivationResult(true, "", grant = old, cloudKeyFingerprint = "same-key",
            commercialAccess = CommercialAccess.ACTIVE)
        assertTrue(gate.acceptFresh(active, old, revision, { true }) { true })
        assertTrue(GameSpaceSession.confirmed())
        var starts = 0
        var stops = 0
        val blocked = active.copy(grant = deadline(), commercialAccess = CommercialAccess.TRIAL_EXHAUSTED)
        assertTrue(gate.acceptFresh(blocked, blocked.grant!!, revision, { false },
            suspendCloud = { stops++; true }) { starts++; true })
        assertEquals(0, starts)
        assertEquals(1, stops)
        assertTrue(gate.authorized) // KEY, not Game Space.
        assertEquals(CommercialAccess.TRIAL_EXHAUSTED, gate.commercialAccess)
        assertFalse(GameSpaceSession.confirmed())
        assertFalse(GameSpaceSession.activityAccess(revision))
        assertEquals(revision, GameSpaceSession.revision())
        assertEquals("same-key", gate.grantKeyFingerprint)
        val renewed = active.copy(grant = deadline())
        assertTrue(gate.acceptFresh(renewed, renewed.grant!!, revision, { true }) { starts++; true })
        assertEquals(1, starts)
        assertTrue(GameSpaceSession.confirmed())
        assertEquals(CommercialAccess.ACTIVE, gate.commercialAccess)
        gate.clearPublished()
    }

    @Test fun missingSignedCommercialAccessIsRetryNotPurchaseOrFeatureGrant() = kotlinx.coroutines.runBlocking {
        val gate = LicenseGateState()
        val revision = GameSpaceSession.revision()
        val grant = deadline()
        val unknown = LicenseClient.ActivationResult(true, "", grant = grant, cloudKeyFingerprint = "same-key")
        assertTrue(gate.acceptFresh(unknown, grant, revision, { true }, suspendCloud = { true }) {
            throw AssertionError("Unknown commercial access reached cloud authorizer")
        })
        assertTrue(gate.authorized)
        assertFalse(gate.commercialAccess.requiresPurchase)
        assertFalse(GameSpaceSession.confirmed())
        assertTrue(gate.sessionRetryMessage.isNotBlank())
        gate.clearPublished()
    }

    @Test fun confirmedGameContinuationNeverExtendsOriginalGrantOrAllowsASecondActivity() = kotlinx.coroutines.runBlocking {
        val gate = LicenseGateState()
        val revision = GameSpaceSession.revision()
        val old = deadline()
        val active = LicenseClient.ActivationResult(true, "", grant = old, cloudKeyFingerprint = "same-key",
            commercialAccess = CommercialAccess.ACTIVE)
        assertTrue(gate.acceptFresh(active, old, revision, { true }) { true })
        ProcessForegroundEntries.onStop(ProcessLifecycleOwner.get())
        GameSpaceSession.noteGameOpened(revision, "com.example.game")
        GameSpaceSession.deferCommercialCheck(revision)
        val newer = old.copy(wallMs = old.wallMs + 120_000L, elapsedMs = old.elapsedMs + 120_000L)
        val trialEnded = active.copy(grant = newer, commercialAccess = CommercialAccess.TRIAL_EXHAUSTED)
        assertTrue(gate.acceptFresh(trialEnded, newer, revision, { true },
            allowGameContinuation = { true }, suspendCloud = { true }) {
            throw AssertionError("Blocked account reached cloud authorizer")
        })
        assertTrue(GameSpaceSession.ownsCurrent(old, revision))
        assertFalse(GameSpaceSession.ownsCurrent(newer, revision))
        assertFalse(GameSpaceSession.activityAccess(revision))
        assertTrue(GameSpaceSession.confirmed()) // Existing overlay only.
        assertTrue(GameSpaceSession.continuationAccessForGame(revision, "com.example.game"))
        assertFalse(GameSpaceSession.continuationAccessForGame(revision, "com.example.other"))
        GameSpaceSession.onProcessForeground()
        assertFalse(GameSpaceSession.confirmed())
        assertFalse(GameSpaceSession.activityAccess(revision))
        gate.clearPublished()
    }

    @Test fun signedTemporaryCommercialFailurePreservesOnlyExistingGameAndNotNewActivities() = kotlinx.coroutines.runBlocking {
        val gate = LicenseGateState()
        val revision = GameSpaceSession.revision()
        val old = deadline()
        val active = LicenseClient.ActivationResult(true, "", grant = old, cloudKeyFingerprint = "same-key",
            commercialAccess = CommercialAccess.ACTIVE)
        assertTrue(gate.acceptFresh(active, old, revision, { true }) { true })
        ProcessForegroundEntries.onStop(ProcessLifecycleOwner.get())
        GameSpaceSession.noteGameOpened(revision, "com.example.game")
        val newer = old.copy(wallMs = old.wallMs + 120_000L, elapsedMs = old.elapsedMs + 120_000L)
        val unavailable = active.copy(grant = newer, commercialAccess = CommercialAccess.UNAVAILABLE)
        assertTrue(gate.acceptFresh(unavailable, newer, revision, { true }, allowGameContinuation = { true },
            suspendCloud = { true }) { throw AssertionError("Unknown access authorized cloud") })
        assertFalse(gate.commercialAccess.requiresPurchase)
        assertTrue(GameSpaceSession.ownsCurrent(old, revision))
        assertFalse(GameSpaceSession.ownsCurrent(newer, revision))
        assertFalse(GameSpaceSession.activityAccess(revision))
        assertTrue(GameSpaceSession.continuationAccessForGame(revision, "com.example.game"))
        GameSpaceSession.onProcessForeground()
        assertFalse(GameSpaceSession.confirmed())
        gate.clearPublished()
    }

    @Test fun cloudDenialRetainsOnlyAlreadyOpenedOriginalGrantUntilReturnAndRejectsStaleGrant() {
        val revision = GameSpaceSession.revision()
        val old = deadline()
        val newer = deadline()
        assertTrue(GameSpaceSession.publish(old, revision))
        ProcessForegroundEntries.onStop(ProcessLifecycleOwner.get())
        assertFalse(GameSpaceSession.retainForCommercialRecheck(old, revision)) // no confirmed game
        GameSpaceSession.noteGameOpened(revision, "com.example.game")
        assertFalse(GameSpaceSession.retainForCommercialRecheck(newer, revision)) // wrong exact lease
        assertTrue(GameSpaceSession.retainForCommercialRecheck(old, revision))
        assertTrue(GameSpaceSession.commercialCheckOnReturn.value)
        assertTrue(GameSpaceSession.ownsCurrent(old, revision))
        assertTrue(GameSpaceSession.continuationAccessForGame(revision, "com.example.game"))
        assertFalse(GameSpaceSession.activityAccess(revision))
        // Settlement of the same already-open game cannot extend the interval.
        GameSpaceSession.deferCommercialCheck(revision)
        assertTrue(GameSpaceSession.ownsCurrent(old, revision))
        GameSpaceSession.onProcessForeground()
        assertEquals(revision + 1L, GameSpaceSession.revision())
        assertFalse(GameSpaceSession.confirmed())
        assertTrue(GameSpaceSession.invalidation.value.commercialCheck)
        assertFalse(GameSpaceSession.retainForCommercialRecheck(old, revision))
    }

    @Test fun commercialHintAtNextForegroundInvalidatesAuthorizationWithoutKeyDenial() {
        val revision = GameSpaceSession.revision()
        assertTrue(GameSpaceSession.publish(deadline(), revision))
        GameSpaceSession.deferCommercialCheck(revision)
        assertTrue(GameSpaceSession.confirmed()) // Do not stop the first game at settlement.
        GameSpaceSession.onProcessForeground()
        assertFalse(GameSpaceSession.confirmed())
        assertEquals(revision + 1L, GameSpaceSession.revision())
        assertTrue(GameSpaceSession.invalidation.value.commercialCheck)
        assertFalse(GameSpaceSession.publish(deadline(), revision))
    }

    @Test fun localPersistenceFailureDoesNotRetainLiveSession() {
        val revision = GameSpaceSession.revision()
        assertTrue(GameSpaceSession.publish(deadline(), revision))
        val context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences =
                throw IllegalStateException("fixture: local storage unavailable")
        }
        LicenseStorage.invalidateSession(context, "Sessão recusada")
        assertEquals(revision + 1L, GameSpaceSession.revision())
        assertFalse(GameSpaceSession.confirmed())
        assertFalse(GameSpaceSession.publish(deadline(), revision))
    }

    @Test fun staleCloudDenialCannotCloseLaterGrantGeneration() {
        val context = RuntimeEnvironment.getApplication() as Application
        LicenseStorage.clearGrant(context) // storage generation is now strictly greater than zero
        val rev = GameSpaceSession.revision()
        assertTrue(GameSpaceSession.publish(deadline(),rev))
        assertFalse(LicenseStorage.invalidateGrantForGeneration(context,"old-key",rev,0L,"stale denial"))
        assertEquals(rev,GameSpaceSession.revision())
        assertTrue(GameSpaceSession.confirmed())
    }

    @Test fun anotherActivityDuringForegroundDoesNotStartAnotherEntry() {
        val process = ProcessLifecycleOwner.get().lifecycle
        // With a plain fixture Application Robolectric may not run the manifest's
        // AndroidX Startup provider. Initialize that actual provider if absent,
        // rather than synthesizing foreground events or calling our tracker.
        if (process.currentState == Lifecycle.State.INITIALIZED) {
            Robolectric.setupContentProvider(InitializationProvider::class.java)
        }
        assertEquals("AndroidX Startup initialized process owner", Lifecycle.State.CREATED, process.currentState)
        ProcessForegroundEntries.register()
        Robolectric.buildActivity(Activity::class.java).setup().use { first ->
            assertEquals("Real first Activity resumed process", Lifecycle.State.RESUMED, process.currentState)
            val entry = ProcessForegroundEntries.entry.value
            first.pause()
            Robolectric.buildActivity(Activity::class.java).setup().use { second ->
                first.stop()
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1000))
                assertEquals("Real second Activity keeps process resumed", Lifecycle.State.RESUMED, process.currentState)
                assertEquals("Internal navigation cannot start a license entry", entry, ProcessForegroundEntries.entry.value)
                second.pause().stop()
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1000))
                assertEquals("All activities stopped", Lifecycle.State.CREATED, process.currentState)
                first.restart().start().resume()
                assertEquals("Returning Activity resumes process", Lifecycle.State.RESUMED, process.currentState)
                assertEquals("A real process background/foreground starts one entry", entry + 1L, ProcessForegroundEntries.entry.value)
                assertTrue(GameSpaceSession.revision() >= 0L)
            }
        }
    }

    @Test fun visibleFeatureObservesDenialWithoutTakingOverOverlayListener() {
        val revision = GameSpaceSession.revision()
        val grant = deadline()
        var overlay = 0
        GameSpaceSession.onGrantChanged = Runnable { overlay++ }
        assertTrue(GameSpaceSession.publish(grant, revision))
        Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup().use { a ->
            var closed = 0
            GameSpaceSession.watchActivityAccess(a.get(), revision, java.util.function.BooleanSupplier {
                closed++
                a.get().finish()
                true
            })
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(0, closed)
            assertTrue(GameSpaceSession.invalidate(revision, "Licença revogada"))
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, closed)
            assertTrue(a.get().isFinishing)
            assertEquals(2, overlay)
        }
    }

    @Test fun visibleFeatureWaitsForRenewedDeadlineThenClosesWithoutFurtherNetworkCheck() {
        val revision = GameSpaceSession.revision()
        fun after(ms: Long) = LicenseClient.GrantDeadline(
            System.currentTimeMillis() + ms, SystemClock.elapsedRealtime() + ms
        )
        assertTrue(GameSpaceSession.publish(after(1_000), revision))
        Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup().use { a ->
            var closed = 0
            GameSpaceSession.watchActivityAccess(a.get(), revision, java.util.function.BooleanSupplier {
                closed++
                a.get().finish()
                true
            })
            shadowOf(Looper.getMainLooper()).idle()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
            assertTrue(GameSpaceSession.publish(after(5_000), revision))
            shadowOf(Looper.getMainLooper()).idle()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(650))
            assertEquals(0, closed)
            assertTrue(GameSpaceSession.confirmed())
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(5_000))
            assertFalse(GameSpaceSession.confirmed())
            assertEquals(1, closed)
        }
    }

    @Test fun stoppedFeatureCollectorDoesNotCloseUntilVisibleAgain() {
        val revision = GameSpaceSession.revision()
        assertTrue(GameSpaceSession.publish(deadline(), revision))
        Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup().use { a ->
            var closed = 0
            GameSpaceSession.watchActivityAccess(a.get(), revision, java.util.function.BooleanSupplier {
                closed++
                a.get().finish()
                true
            })
            shadowOf(Looper.getMainLooper()).idle()
            a.pause().stop()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(GameSpaceSession.invalidate(revision, "Sessão encerrada"))
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(0, closed)
            a.restart().start().resume()
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, closed)
        }
    }

    @Test fun revokedFeatureCannotSurviveAReplacementGrantBeforeCollectorRuns() {
        val revision = GameSpaceSession.revision()
        assertTrue(GameSpaceSession.publish(deadline(), revision))
        Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup().use { a ->
            var closed = 0
            GameSpaceSession.watchActivityAccess(a.get(), revision, java.util.function.BooleanSupplier {
                closed++
                a.get().finish()
                true
            })
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(GameSpaceSession.invalidate(revision, "Sessão encerrada"))
            assertTrue(GameSpaceSession.publish(deadline(), GameSpaceSession.revision()))
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(GameSpaceSession.confirmed())
            assertFalse(GameSpaceSession.activityAccess(revision))
            assertEquals(1, closed)
        }
    }
}
