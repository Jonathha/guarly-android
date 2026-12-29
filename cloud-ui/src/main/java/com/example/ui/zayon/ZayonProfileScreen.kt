package com.example.ui.zayon

import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.cloud.features.cloudContext
import com.example.license.CreditsClient
import com.example.data.logs.AppLogStore
import com.example.data.shizuku.ShizukuStatus
import com.example.ui.navigation.AppScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ProfileRead(
    val wallet: CreditsClient.Result? = null,
    val deviceId: String = "",
    val identity: Pair<Long,GuarlyIdentityProgress> = -1L to GuarlyIdentityProgress()
)

/** The native profile content is loaded from Nuvem; the installed app keeps the same navigation. */
@Composable
fun ZayonProfileScreen(
    accessConfirmed: Boolean,
    onNavigate: (AppScreen) -> Unit,
    onOpenActivation: () -> Unit,
    onContentViewReady: ((View) -> Unit)? = null,
    modifier: Modifier = Modifier,
    shizukuStatus: ShizukuStatus = ShizukuStatus.UNAVAILABLE
) {
    val context = cloudContext()
    val configuration = LocalConfiguration.current
    val localeTag = configuration.locales.toLanguageTags()
    val resourceContext = remember(context, localeTag) {
        if (context.resources.configuration.locales.toLanguageTags() == localeTag) context
        else context.createConfigurationContext(configuration)
    }
    val strings = remember(resourceContext) { GuarlyProfileStrings.from(resourceContext) }
    val store = remember(context.applicationContext) { GuarlyIdentityStore(context) }
    val scope = rememberCoroutineScope()
    val creditsRevision by CreditsClient.cacheUpdates.collectAsStateWithLifecycle()
    val profile by produceState(ProfileRead(), context, creditsRevision) {
        value = withContext(Dispatchers.IO) {
            val credits = CreditsClient.readCached(context)
            val account = credits?.accountId
            ProfileRead(credits, if (account == null) ZayonPlayerId.deviceFingerprint(context) else "", store.loadVersioned(account))
        }
    }
    val cachedCredits = profile.wallet
    val accountId = cachedCredits?.accountId
    // The initial account-specific appearance is read together with its wallet on IO. A subsequent
    // server sync updates the existing View instead of replacing it, preserving scroll and draft.
    var appliedIdentity by remember(store, accountId) { mutableStateOf(profile.identity) }
    val identity = appliedIdentity.second
    val identityRevision by store.revisions.collectAsStateWithLifecycle()
    fun applyLatest(snapshot: Pair<Long,GuarlyIdentityProgress>) {
        if (snapshot.first == store.revisions.value && snapshot.first >= appliedIdentity.first) {
            appliedIdentity = snapshot
        }
    }
    suspend fun afterCommit(saved: Pair<Long,GuarlyIdentityProgress>?): GuarlyIdentityProgress? {
        if (saved == null) return null
        if (saved.first == store.revisions.value) applyLatest(saved)
        else profileOperation { withContext(Dispatchers.IO) { store.loadVersioned(accountId) } }?.let(::applyLatest)
        // An even later sync may have arrived during IO; the revision collector will get it.
        // Return the latest accepted UI snapshot rather than overwriting it with an earlier commit.
        return appliedIdentity.second
    }
    LaunchedEffect(store, accountId, accessConfirmed) {
        if (accessConfirmed) store.requestSync(accountId)
    }
    LaunchedEffect(store, accountId, identityRevision) {
        val loaded = withContext(Dispatchers.IO) { store.loadVersioned(accountId) }
        applyLatest(loaded)
    }
    // A timed plan can expire while this screen is visible without another wallet event.
    val deadline = cachedCredits?.planEndsAt
    var deadlinePassed by remember(deadline) { mutableStateOf(false) }
    LaunchedEffect(deadline) {
        val delayMs = deadline?.minus(System.currentTimeMillis()) ?: return@LaunchedEffect
        if (delayMs > 0) delay(delayMs)
        deadlinePassed = true
    }
    val data = remember(resourceContext, cachedCredits, profile.deviceId, accessConfirmed, deadlinePassed, identity) {
        GuarlyProfileData.from(resourceContext, cachedCredits, profile.deviceId, accessConfirmed = accessConfirmed, identity = identity)
    }
    key(localeTag) {
        AndroidView(
            modifier = modifier.fillMaxSize().safeDrawingPadding(),
            factory = { hostContext ->
                GuarlyProfileView(hostContext, strings).apply { onContentViewReady?.invoke(this) }
            },
            update = { root ->
                root.updateActivationStatus(shizukuStatus)
                root.bind(data, identity,
                    onSettings = { onNavigate(AppScreen.SETTINGS) },
                    onActivation = onOpenActivation,
                    onSaveIdentity = { baseline, draft, complete -> scope.launch {
                        val saved = profileOperation { store.saveIdentity(accountId,baseline,draft) }
                        complete(afterCommit(saved))
                    } },
                    onSelectMedal = { medal, complete -> scope.launch {
                        val saved = profileOperation { store.selectMedal(accountId,medal) }
                        complete(afterCommit(saved))
                    } },
                    onSaveName = { name, result -> scope.launch {
                        // Only the canonical D1 response may make a newly assigned name visible.
                        val canonical = profileOperation { store.saveDisplayName(accountId, name) }
                        result(canonical)
                    } })
            }
        )
    }
}

private suspend fun <T> profileOperation(block: suspend () -> T?): T? = try {
    block()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (failure: Exception) {
    AppLogStore.warn("profile", "Operação de identidade não concluída (${failure.javaClass.simpleName})")
    null
}
