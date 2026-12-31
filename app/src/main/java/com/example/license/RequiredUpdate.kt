package com.example.license

import com.example.data.net.BoundedJsonResponse

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.basepatch.StartupPresentation
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

internal class UpdateState : ViewModel() {
    private var lastCheck: Long? = null
    private var installedVersionBlocked = false
    var checking by mutableStateOf(false)
        private set
    var checked by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var temporaryFailure by mutableStateOf(false)
        private set
    var lastAllowed by mutableStateOf(false)
        private set
    var unavailable by mutableStateOf(false)
    var required by mutableStateOf<RequiredUpdate?>(null)
    private var transfer by mutableStateOf<Deferred<Intent>?>(null)
    val downloading get() = transfer != null

    var percent by mutableStateOf<Int?>(null)
        private set

    fun refresh(context: Context, resumed: Boolean, install: Boolean = false, foregroundOnly: Boolean = false) {
        if (foregroundOnly && !ProcessForegroundEntries.isForeground()) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (checking || downloading || (resumed && lastCheck?.let { now - it < 30_000L } == true)) return
        val previousCheck = lastCheck
        lastCheck = now
        checking = true
        com.example.data.logs.AppLogStore.diagnostic("startup", "UpdateState.refresh", "Consulta de versão iniciada")
        val app = context.applicationContext
        viewModelScope.launch {
            var requestStarted = false
            try {
                val target = withContext(Dispatchers.IO) {
                    if (foregroundOnly && !ProcessForegroundEntries.isForeground())
                        throw kotlinx.coroutines.CancellationException("Process entered background")
                    requestStarted = true
                    try {
                        RequiredUpdate.checkPolicy(app).also { if (it != null) blockInstalledVersion(app) }
                    } catch (unavailable: UpdateUnavailable) {
                        blockInstalledVersion(app)
                        throw unavailable
                    }
                }
                required = target
                lastAllowed = target == null
                if (target == null) installedVersionBlocked = false
                if (install && target != null) {
                    percent = null
                    transfer = viewModelScope.async(Dispatchers.IO) {
                        target.verifiedInstaller(app) { percent = it }
                    }
                }
                unavailable = false
                failed = false
                temporaryFailure = false
                com.example.data.logs.AppLogStore.diagnostic("startup", "UpdateState.refresh",
                    if (target != null) "Atualização obrigatória confirmada" else "Nenhuma atualização obrigatória exigida",
                    android.os.SystemClock.elapsedRealtime() - now)
            } catch (_: UpdateUnavailable) {
                com.example.data.logs.AppLogStore.warn("update", "Atualização obrigatória indisponível após ${android.os.SystemClock.elapsedRealtime() - now}ms")
                required = null
                unavailable = true
                failed = false
                temporaryFailure = false
                lastAllowed = false
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                com.example.data.logs.AppLogStore.error("update", "Falha ao consultar atualização obrigatória após ${android.os.SystemClock.elapsedRealtime() - now}ms", failure)
                failed = true
                temporaryFailure = RequiredUpdate.temporaryFailure(failure)
                if (!temporaryFailure) lastAllowed = false
            } finally {
                if (requestStarted) checked = true else lastCheck = previousCheck
                checking = false
            }
        }
    }

    private fun blockInstalledVersion(context: Context, reason: String = "Esta versão precisa ser atualizada.") {
        // Definitive policy verdict outlives the Activity that requested it.
        // Revoke the process CAS revision even before an in-flight authorization
        // saves a grant. One transition is enough; never erase the saved KEY.
        if (installedVersionBlocked && !GameSpaceSession.confirmed()) return
        LicenseStorage.invalidateSession(context, reason)
        CreditsClient.clearConfirmation()
        installedVersionBlocked = true
    }

    suspend fun awaitInstaller(): Intent? {
        val task = transfer ?: return null
        try {
            val intent = task.await()
            if (task !== transfer) return null
            transfer = null
            return intent
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (task === transfer) transfer = null
            throw error
        }
    }
}

internal class UpdateUnavailable : Exception()
internal class UpdatePolicyHttpFailure(val status: Int) : java.io.IOException("HTTP $status")
internal class UpdatePolicyTransportFailure(cause: java.io.IOException) : java.io.IOException("Falha de comunicação durante consulta", cause)

internal data class RequiredUpdate(val source: String, val code: Int, val size: Long, val hash: String) {
    companion object {
        // File.createTempFile used a numeric suffix before the cache was keyed by SHA-256.
        private val legacyName = Regex("release-[-0-9]+[.]apk")

        private fun <T> request(source: String, download: String?, read: (InputStream) -> T): T {
            val url = URL(BuildConfig.LICENSE_API_BASE_URL.trimEnd('/') + "/api/ff-updates")
            val connection = url.openConnection() as HttpsURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 5000
                connection.readTimeout = if (download == null) 6000 else 30000
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                val body = JSONObject().put("code", BuildConfig.VERSION_CODE).put("hash", source)
                    .put("updater", 1).put("download", download)
                connection.outputStream.use { it.write(body.toString().toByteArray()) }
                val status=connection.responseCode
                if (status != 200) throw UpdatePolicyHttpFailure(status)
                return connection.inputStream.use(read)
            } finally {
                connection.disconnect()
            }
        }

        internal fun temporaryFailure(error: Exception): Boolean = when (error) {
            is UpdatePolicyHttpFailure -> SessionPolicy.temporary(error.status)
            is UpdatePolicyTransportFailure -> true
            else -> false
        }

        fun checkPolicy(context: Context): RequiredUpdate? {
            if (BuildConfig.DEBUG) return null
            val source = LicenseClient.apkSha256(context)
            val data = try {
                request(source, null) { JSONObject(BoundedJsonResponse.read(it, BoundedJsonResponse.SMALL_BYTES)) }
            } catch (failure: UpdatePolicyHttpFailure) {
                throw failure
            } catch (failure: javax.net.ssl.SSLException) {
                throw failure // TLS trust/identity failures are not offline permission.
            } catch (failure: java.io.IOException) {
                throw UpdatePolicyTransportFailure(failure)
            }
            val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            val current = "release-${data.optString("sha256")}.apk"
            File(context.cacheDir, "ff-updates").listFiles()?.forEach {
                if (it.name == current || it.lastModified() >= cutoff) return@forEach
                if (legacyName.matches(it.name) && it.length() == data.optLong("size", -1L)) return@forEach
                if (it.name.startsWith("release-") && (it.name.endsWith(".apk") || it.name.endsWith(".part"))) {
                    it.delete()
                }
            }
            if (!data.getBoolean("required")) return null
            if (!data.optBoolean("available", true)) throw UpdateUnavailable()
            // A server-confirmed mandatory update cannot become an optional
            // network error merely because its installer metadata is unusable.
            return try {
                require(data.getString("packageName") == context.packageName)
                require(data.getString("cert").equals(BuildConfig.RELEASE_CERT_SHA256, true))
                RequiredUpdate(source, data.getInt("code"), data.getLong("size"), data.getString("sha256")).also {
                    require(it.code > BuildConfig.VERSION_CODE && it.size in 1L..250000000L)
                    require(it.hash.matches(Regex("[a-f0-9]{64}")))
                }
            } catch (_: org.json.JSONException) { throw UpdateUnavailable() }
              catch (_: IllegalArgumentException) { throw UpdateUnavailable() }
        }
    }

    private fun matches(apk: File): Boolean {
        if (!apk.isFile || apk.length() != size) return false
        val digest = MessageDigest.getInstance("SHA-256")
        apk.inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().hex() == hash
    }

    private fun localApk(dir: File, progress: (Int?) -> Unit): File {
        val apk = File(dir, "release-$hash.apk")
        if (matches(apk)) return apk

        dir.listFiles()?.firstOrNull { legacyName.matches(it.name) && matches(it) }?.let {
            check(it.renameTo(apk))
            return apk
        }

        val partial = File.createTempFile("release-", ".part", dir)
        try {
            progress(0)
            var received = 0L
            request(source, hash) { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(65536)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        received += n
                        check(received <= size)
                        output.write(buffer, 0, n)
                        progress((received * 100 / size).toInt())
                    }
                }
            }
            progress(null)
            check(received == size && matches(partial))
            check(partial.renameTo(apk))
            return apk
        } finally {
            partial.delete()
        }
    }

    @Suppress("DEPRECATION")
    fun verifiedInstaller(context: Context, progress: (Int?) -> Unit): Intent {
        val dir = File(context.cacheDir, "ff-updates").apply { mkdirs() }
        val apk = localApk(dir, progress)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val modern = Build.VERSION.SDK_INT >= 28
            val flags = if (modern) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
            val info = checkNotNull(context.packageManager.getPackageArchiveInfo(apk.path, flags))
            val version = if (modern) info.longVersionCode else info.versionCode.toLong()
            check(info.packageName == context.packageName && version == code.toLong() && version > BuildConfig.VERSION_CODE)
            val signatures = if (modern) info.signingInfo?.apkContentsSigners else info.signatures
            val signer = checkNotNull(signatures?.singleOrNull())
            check(digest.digest(signer.toByteArray()).hex().equals(BuildConfig.RELEASE_CERT_SHA256, true))
        } catch (error: Exception) {
            apk.delete()
            throw error
        }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".updates", apk)
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
}

@Composable
internal fun UpdateNotice(state: UpdateState, retry: () -> Unit) {
    val context = LocalContext.current
    val presentation = remember { StartupPresentation.current(context) }
    val update = state.required
    val busy = state.downloading
    var error by remember(update) { mutableStateOf("") }
    LaunchedEffect(busy, update) {
        if (busy) try {
            state.awaitInstaller()?.let { if (state.required == update && !state.unavailable) context.startActivity(it) }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            com.example.data.logs.AppLogStore.error("update", "Não foi possível baixar, verificar ou abrir a atualização: ${failure.javaClass.simpleName}")
            error = "Falha ao baixar, verificar ou abrir o APK. Confira a conexão e tente novamente."
        }
    }
    val working = busy || state.checking
    val percent = state.percent.takeIf { busy }
    val accent = colorResource(R.color.zy_accent)
    // Same installed fonts unless the startup-selected generation contains
    // valid corrections; do not change typography on an update in progress.
    val heading = remember { BasePatchFonts.heading() }
    val body = remember { BasePatchFonts.body() }
    Surface(Modifier.fillMaxSize(), color = colorResource(R.color.zy_bg_0)) {
        BoxWithConstraints(Modifier.safeDrawingPadding().padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center) {
            val logoSize = (maxHeight * 0.25f).coerceIn(88.dp, 176.dp)
            val actionGap = (maxHeight * 0.08f).coerceIn(20.dp, 60.dp)
            Column(
                Modifier.widthIn(max = presentation.updateWidthDp.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null,
                    modifier = Modifier.size(logoSize))
                Text("Atualize o Guarly", color = colorResource(R.color.zy_text_hi),
                    style = MaterialTheme.typography.headlineMedium, fontFamily = heading,
                    textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Text(when {
                    state.unavailable -> "A atualização obrigatória está indisponível no momento."
                    state.failed || update == null -> "Não foi possível consultar as atualizações."
                    else -> "A versão ${update.code} é necessária para continuar."
                }, color = colorResource(R.color.zy_text_soft), fontFamily = body,
                    style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                if (error.isNotEmpty()) {
                    Text(error, Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(actionGap))
                if (update != null) {
                    val fill = colorResource(R.color.zy_accent_fill)
                    val ink = colorResource(R.color.zy_on_accent)
                    val progressInfo = if (percent != null) Modifier.progressSemantics(percent / 100f) else Modifier
                    Button(enabled = !working, modifier = Modifier.fillMaxWidth().then(progressInfo),
                        contentPadding = PaddingValues(0.dp),
                        shape = RoundedCornerShape(presentation.updateButtonRadiusDp.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = fill, contentColor = ink,
                            disabledContainerColor = fill, disabledContentColor = ink
                        ),
                        onClick = {
                            error = ""
                            if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
                                error = "Permita a instalação e toque em Atualizar novamente."
                                try {
                                    context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                        Uri.parse("package:" + context.packageName)))
                                } catch (failure: RuntimeException) {
                                    com.example.data.logs.AppLogStore.warn("permissions", "Não foi possível abrir a permissão de instalação: ${failure.javaClass.simpleName}")
                                    error = "Não foi possível abrir as permissões de instalação."
                                }
                            } else state.refresh(context, resumed = false, install = true)
                        }) {
                        val action = when {
                            state.checking -> "Consultando versão…"
                            percent != null -> "Baixando"
                            busy -> "Verificando APK…"
                            else -> null
                        }
                        AnimatedContent(
                            targetState = action to percent,
                            contentKey = { it.first },
                            contentAlignment = Alignment.Center,
                            transitionSpec = {
                                fadeIn(tween(presentation.updateFadeInMs, delayMillis = presentation.updateFadeDelayMs)) togetherWith
                                    fadeOut(tween(presentation.updateFadeOutMs))
                            },
                            label = "Etapa da atualização"
                        ) { (stage, progress) ->
                            val style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = heading, textAlign = TextAlign.Center)
                            val area = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            if (progress != null) {
                                val fraction by animateFloatAsState(
                                    progress / 100f, visibilityThreshold = 0.001f, label = "Download")
                                // Keep the text legible on both sides of the moving fill.
                                fun split(done: Color, remaining: Color) = Brush.horizontalGradient(
                                    0f to done, fraction to done, fraction to remaining, 1f to remaining)
                                BasicText("$stage · $progress%",
                                    modifier = area
                                        .background(split(fill, colorResource(R.color.zy_card_gs_0)))
                                        .wrapContentHeight().padding(vertical = 12.dp),
                                    style = style.copy(brush = split(ink, colorResource(R.color.zy_text_hi))))
                            } else {
                                Row(area.padding(12.dp), horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically) {
                                    if (stage != null) {
                                        CircularProgressIndicator(Modifier.size(18.dp), color = ink, strokeWidth = 2.dp)
                                        Spacer(Modifier.width(10.dp))
                                    }
                                    Text(stage ?: "Atualizar", style = style)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                TextButton(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    enabled = !working, onClick = {
                        error = ""
                        retry()
                    }) {
                    if (update == null && working) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = accent, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                    }
                    Text("Consultar novamente", color = if (working) colorResource(R.color.zy_text_dim) else accent,
                        fontFamily = body, textAlign = TextAlign.Center)
                }
                if (!working && (state.failed || state.unavailable || error.isNotEmpty())) {
                    com.example.data.logs.StartupLogCopy()
                }
            }
        }
    }
}
