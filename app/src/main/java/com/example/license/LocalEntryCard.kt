package com.example.license

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Part of the existing opening/error UI, never an alternate protected Home. */
@Composable
internal fun LocalEntryCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val invalidation by GameSpaceSession.invalidation.collectAsState()
    var preview by remember { mutableStateOf<LocalEntryPreview?>(null) }
    LaunchedEffect(invalidation.revision) {
        preview = null
        val revision = invalidation.revision
        val local = withContext(Dispatchers.IO) { LocalEntryPreview.read(context.applicationContext) }
        if (local != null && revision == GameSpaceSession.revision() && local.deadline.remainingMs() > 0) {
            preview = local
            com.example.data.logs.AppLogStore.diagnostic("startup", "LicenseGate.localPreview",
                "Dados locais disponíveis durante a confirmação online")
            while (local.deadline.remainingMs() > 0)
                delay(minOf(local.deadline.remainingMs().coerceAtLeast(1L), 1_000L))
            preview = null
        }
    }
    val data = preview ?: return
    Column(
        modifier.fillMaxWidth()
            .background(colorResource(R.color.zy_accent).copy(alpha = 0.07f), RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(stringResource(R.string.local_entry_playtime),
            color = colorResource(R.color.zy_text_soft),
            style = MaterialTheme.typography.labelLarge)
        Text(stringResource(R.string.local_entry_minutes, data.totalMinutes),
            color = colorResource(R.color.zy_text_hi),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold)
        data.games.forEach { game ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(game.name, Modifier.weight(1f),
                    color = colorResource(R.color.zy_text_hi),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.local_entry_minutes, game.minutes),
                    color = colorResource(R.color.zy_accent))
            }
        }
        Text(stringResource(R.string.local_entry_pending),
            color = colorResource(R.color.zy_text_soft),
            style = MaterialTheme.typography.bodySmall)
    }
}
