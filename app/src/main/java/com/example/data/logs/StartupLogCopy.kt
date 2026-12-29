package com.example.data.logs

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Access to the same local, sanitized diagnostic export when Settings is inaccessible. */
@Composable
internal fun StartupLogCopy(diagnosticStyle: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var copying by remember { mutableStateOf(false) }
    var copyFeedback by remember { mutableStateOf<Int?>(null) }

    fun copy() {
        if (copying) return
        copying = true
        copyFeedback = null
        scope.launch {
            try {
                val payload = withContext(Dispatchers.IO) {
                    AppLogStore.buildCopyPayload(context.applicationContext)
                }
                val message = if (payload.text.isEmpty()) {
                    R.string.st_logs_empty
                } else {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                        ?: throw IllegalStateException("Clipboard indisponível")
                    clipboard.setPrimaryClip(ClipData.newPlainText("Guarly Logs", payload.text))
                    if (payload.truncated) R.string.st_logs_copied_truncated else R.string.st_logs_copied
                }
                if (diagnosticStyle) copyFeedback = message
                else Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                AppLogStore.error("logs", "Falha ao copiar diagnósticos na inicialização", failure)
                if (diagnosticStyle) copyFeedback = R.string.st_logs_copy_failed
                else Toast.makeText(context, R.string.st_logs_copy_failed, Toast.LENGTH_SHORT).show()
            } finally {
                copying = false
            }
        }
    }

    if (!diagnosticStyle) {
        // Keep existing, non-diagnostic call sites and their layout unchanged.
        TextButton(enabled = !copying, onClick = ::copy) {
            Text(stringResource(R.string.startup_copy_logs))
        }
        return
    }

    val accentFill = colorResource(R.color.zy_accent_fill)
    val onAccent = colorResource(R.color.zy_on_accent)
    val secondary = colorResource(R.color.zy_text_soft)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Button(
            onClick = ::copy,
            enabled = !copying,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = accentFill,
                contentColor = onAccent,
                disabledContainerColor = accentFill,
                disabledContentColor = onAccent
            ),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 54.dp)
        ) {
            if (copying) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = onAccent,
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(
                    if (copying) R.string.integrity_diagnostic_copying
                    else R.string.startup_copy_logs
                ),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleSmall
            )
        }
        copyFeedback?.let { result ->
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(result),
                color = secondary,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }
}
