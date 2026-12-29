package com.example.cloud.features

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.example.cloud.ui.CloudResources

/** Project resources are module-owned; Compose/AndroidX retain their installed
 * runtime context. Do not make the isolated resource table the global host context. */
val LocalCloudResourceContext = staticCompositionLocalOf<Context?> { null }

@Composable
fun cloudContext(): Context {
    val existing = LocalCloudResourceContext.current
    val host = LocalContext.current
    return existing ?: remember(host) { CloudResources.wrap(host) }
}

@Composable
fun cloudColorResource(id: Int): Color = Color(cloudContext().getColor(id))

@Composable
fun cloudStringResource(id: Int): String = cloudContext().getString(id)
