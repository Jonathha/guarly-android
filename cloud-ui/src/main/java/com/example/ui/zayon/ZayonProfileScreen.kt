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
import androidx.compose.runtime.rememberUpdatedState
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
    val scope: Any? = null,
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
    val currentAccess by rememberUpdatedState(accessConfirmed)
    val creditsRevision by CreditsClient.cacheUpdates.collectAsStateWithLifecycle()
    val readRevision = creditsRevision
    val readScope = remember(context, readRevision, accessConfirmed) { Any() }
    val latestScope by rememberUpdatedState(readScope)
    val profile by produceState(ProfileRead(), readScope) {
        if (!accessConfirmed) {
            value = ProfileRead()
            return@produceState
        }
        value = profileOperation {
            withContext(Dispatchers.IO) {
                val credits = CreditsClient.readCached(context)
                val account = credits?.accountId
                ProfileRead(readScope, credits, if (account == null) ZayonPlayerId.deviceFingerprint(context) else "", store.loadVersioned(account))
            }
        } ?: ProfileRead()
    }
    // Never expose a previous confirmed wallet or identifier during a new
    // unconfirmed session, even before the asynchronous reader resets.
    val visibleProfile = profileForCurrentScope(accessConfirmed && CreditsClient.cacheUpdates.value == readRevision, profile.scope, readScope, profile)
    val cachedCredits = visibleProfile?.wallet
    val visibleDeviceId = visibleProfile?.deviceId.orEmpty()
    fun current(scope: Any) = profileScopeMatches(currentAccess && CreditsClient.cacheUpdates.value == readRevision, scope, latestScope)
    val accountId = cachedCredits?.accountId
    // The initial account-specific appearance is read together with its wallet on IO. A subsequent
    // server sync updates the existing View instead of replacing it, preserving scroll and draft.
    var appliedIdentity by remember(store, accountId, readScope) {
        mutableStateOf(visibleProfile?.identity ?: (-1L to GuarlyIdentityProgress()))
    }
    val identity = if (visibleProfile != null) appliedIdentity.second else GuarlyIdentityProgress()
    val identityRevision by store.revisions.collectAsStateWithLifecycle()
    fun applyLatest(snapshot: Pair<Long,GuarlyIdentityProgress>, scopeToken: Any) {
        if (current(scopeToken) && snapshot.first == store.revisions.value && snapshot.first >= appliedIdentity.first) {
            appliedIdentity = snapshot
        }
    }
    suspend fun afterCommit(saved: Pair<Long,GuarlyIdentityProgress>?, scopeToken: Any): GuarlyIdentityProgress? {
        if (!current(scopeToken) || saved == null) return null
        if (saved.first == store.revisions.value) applyLatest(saved, scopeToken)
        else profileOperation { withContext(Dispatchers.IO) { store.loadVersioned(accountId) } }
            ?.let { applyLatest(it, scopeToken) }
        // An even later sync may have arrived during IO; the revision collector will get it.
        // Return the latest accepted UI snapshot rather than overwriting it with an earlier commit.
        return if (current(scopeToken)) appliedIdentity.second else null
    }
    LaunchedEffect(store, accountId, readScope, visibleProfile != null) {
        if (visibleProfile != null && current(readScope)) store.requestSync(accountId)
    }
    LaunchedEffect(store, accountId, identityRevision, readScope, visibleProfile != null) {
        if (visibleProfile == null || !current(readScope)) return@LaunchedEffect
        val loaded = profileOperation { withContext(Dispatchers.IO) { store.loadVersioned(accountId) } }
        loaded?.let { applyLatest(it, readScope) }
    }
    // A timed plan can expire while this screen is visible without another wallet event.
    val deadline = cachedCredits?.planEndsAt
    var deadlinePassed by remember(deadline) { mutableStateOf(false) }
    LaunchedEffect(deadline) {
        val delayMs = deadline?.minus(System.currentTimeMillis()) ?: return@LaunchedEffect
        if (delayMs > 0) delay(delayMs)
        deadlinePassed = true
    }
    val data = remember(resourceContext, cachedCredits, visibleDeviceId, accessConfirmed, deadlinePassed, identity) {
        GuarlyProfileDataFactory.from(resourceContext, cachedCredits, visibleDeviceId, accessConfirmed = accessConfirmed, identity = identity)
    }
    key(localeTag) {
        AndroidView(
            modifier = modifier.fillMaxSize().safeDrawingPadding(),
            factory = { hostContext ->
                GuarlyProfileView(hostContext, strings).apply { onContentViewReady?.invoke(this) }
            },
            update = { root ->
                root.updateActivationDetails {
                    if (!currentAccess) GuarlyActivationState(ShizukuStatus.UNAVAILABLE, false, false, false)
                    else {
                        val manager = PrivilegeManager.m
                        GuarlyActivationState(
                            shizukuStatus, manager?.i == 4, manager?.g?.h == true,
                            context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api") != null
                        )
                    }
                }
                root.bind(data, identity,
                    onSettings = { onNavigate(AppScreen.SETTINGS) },
                    onActivation = onOpenActivation,
                    onSaveIdentity = { baseline, draft, complete -> scope.launch {
                        val saved = if (visibleProfile != null && current(readScope)) profileOperation { store.saveIdentity(accountId,baseline,draft) } else null
                        complete(afterCommit(saved,readScope))
                    } },
                    onSelectMedal = { medal, complete -> scope.launch {
                        val saved = if (visibleProfile != null && current(readScope)) profileOperation { store.selectMedal(accountId,medal) } else null
                        complete(afterCommit(saved,readScope))
                    } },
                    onSaveName = { name, result -> scope.launch {
                        // Only the canonical D1 response may make a newly assigned name visible.
                        val canonical = if (visibleProfile != null && current(readScope)) profileOperation { store.saveDisplayName(accountId, name) } else null
                        result(canonical.takeIf { current(readScope) })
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
