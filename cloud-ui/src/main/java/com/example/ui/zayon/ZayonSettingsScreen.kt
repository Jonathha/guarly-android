package com.example.ui.zayon

import android.app.Activity
import android.app.LocaleManager
import android.app.UiModeManager
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.LocaleList
import android.os.PersistableBundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.res.ResourcesCompat
import com.example.guarly.cloud.resources.R
import com.example.data.logs.AppLogStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private val settingsLanguages = listOf(
    "id" to "Indonesia", "en" to "English", "pt" to "Português", "es" to "Español",
    "ar" to "العربية", "hi" to "हिन्दी", "th" to "ไทย", "tr" to "Türkçe",
    "vi" to "Tiếng Việt", "zh-CN" to "简体中文"
)
private fun settingsPrefs(c: Context) = c.getSharedPreferences("ff_zayon_settings", Context.MODE_PRIVATE)


private fun updateAppearance(a: Activity, dark: Boolean) {
    if (Build.VERSION.SDK_INT >= 31) {
        a.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(if (dark) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_NO)
    } else {
        settingsPrefs(a).edit().putBoolean("night", dark).apply()
        a.recreate()
    }
}

private fun updateLanguage(a: Activity, tag: String) {
    if (Build.VERSION.SDK_INT >= 33) {
        a.getSystemService(LocaleManager::class.java)?.applicationLocales = LocaleList.forLanguageTags(tag)
    } else {
        settingsPrefs(a).edit().putString("locale", tag).apply()
        a.recreate()
    }
}

// Retain the logs page's saved value; the former colour page (3)
// is no longer a destination.
private val settingsPages = mapOf(
    0 to R.id.set_page_main,
    1 to R.id.set_page_lang,
    2 to R.id.set_page_theme,
    4 to R.id.set_page_logs
)

@Composable
fun ZayonSettingsScreen(
    activity: Activity,
    wrapResources: (Context) -> Context,
    scrim: androidx.compose.ui.graphics.Color,
    onContentViewReady: ((View) -> Unit)? = null,
    onClose: () -> Unit
) {
    var page by rememberSaveable { mutableStateOf(0) }
    val activePage = if (page in settingsPages) page else 0
    LaunchedEffect(page) { if (page != activePage) page = activePage }
    val closeDescription = stringResource(android.R.string.cancel)
    var panel by remember { mutableStateOf<ScrollView?>(null) }
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    var copyingLogs by remember { mutableStateOf(false) }
    var copyLogStatus by remember { mutableStateOf<String?>(null) }
    val dismiss = { closing = true }
    LaunchedEffect(closing, panel) {
        val view = panel
        view?.animate()?.cancel()
        if (closing) {
            if (view != null) view.animate().alpha(0f).translationY(6f * view.resources.displayMetrics.density)
                .setDuration(150L).start()
            delay(150)
            onClose()
        } else {
            view?.animate()?.alpha(1f)?.translationY(0f)?.setDuration(230L)?.start()
        }
    }
    val back: () -> Unit = { if (activePage != 0) page = 0 else dismiss() }
    Dialog(onDismissRequest = back, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(window) {
            window?.apply {
                setDimAmount(0f)
                // The scrim belongs to this full-window dialog; do not let
                // an opaque window background show through at system edges.
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                statusBarColor = Color.TRANSPARENT
                navigationBarColor = Color.TRANSPARENT
                if (Build.VERSION.SDK_INT >= 28) navigationBarDividerColor = Color.TRANSPARENT
            }
        }
        BoxWithConstraints(
            Modifier.fillMaxSize().background(scrim),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.fillMaxSize().clickable(onClickLabel = closeDescription, onClick = dismiss))
            // The modifier's padding makes the card's center the center of
            // the usable viewport. Consume safe insets exactly once here;
            // the native layout has only ordinary content padding.
            AndroidView(modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .widthIn(max = 560.dp).fillMaxWidth()
                .heightIn(max = maxHeight), factory = { hostContext ->
                val context = wrapResources(hostContext)
                ScrollView(context).apply {
                    isFillViewport = false
                    isVerticalScrollBarEnabled = false
                    isClickable = true
                    val dp = resources.displayMetrics.density
                    // Only this centered modal has four rounded corners.
                    // Other bottom sheets still use their original panel.
                    background = GradientDrawable().apply {
                        cornerRadius = 28f * dp
                        setColor(context.getColor(R.color.zy_panel_bg))
                        setStroke(dp.toInt().coerceAtLeast(1), context.getColor(R.color.zy_accent_18))
                    }
                    clipToOutline = true
                    addView(LayoutInflater.from(context).inflate(R.layout.settings_sheet, this, false))
                    com.example.cloud.features.CloudLiveLabels.bindSettings(getChildAt(0))
                    alpha = .90f
                    translationY = 6f * dp
                    panel = this
                    onContentViewReady?.invoke(this)
                }
            }, update = { host ->
                val c = host.context
                val root = host.getChildAt(0)
                fun view(id: Int) = root.findViewById<View>(id)
                fun label(id: Int) = root.findViewById<TextView>(id)
                val config = c.resources.configuration
                val dark = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                val locale = config.locales[0] ?: Locale.getDefault()
                val selected = settingsLanguages.indexOfFirst { Locale.forLanguageTag(it.first).language == locale.language }
                label(R.id.set_theme_value).setText(if (dark) R.string.st_theme_dark else R.string.st_theme_light)
                label(R.id.set_lang_value).text = settingsLanguages.getOrNull(selected)?.second ?: locale.getDisplayLanguage(locale)
                settingsPages.forEach { (index, id) ->
                    view(id).visibility = if (activePage == index) View.VISIBLE else View.GONE
                }
                if (host.tag != activePage) {
                    host.tag = activePage
                    host.scrollTo(0, 0)
                    // Animate the page content, not the entire card. The
                    // card's outline stays centered during every transition.
                    val pages = view(R.id.set_pages)
                    pages.animate().cancel()
                    pages.alpha = .85f
                    pages.translationX = (if (activePage == 0) -6f else 6f) * c.resources.displayMetrics.density
                    pages.animate().translationX(0f).alpha(1f).setDuration(170L).start()
                    host.post { if (host.tag == activePage) host.scrollTo(0, 0) }
                }
                view(R.id.set_close).apply { contentDescription = closeDescription; setOnClickListener { dismiss() } }
                intArrayOf(R.id.set_back, R.id.set_back_theme).forEach { id ->
                    view(id).apply { contentDescription = closeDescription; setOnClickListener { page = 0 } }
                }
                view(R.id.set_back_logs).apply {
                    contentDescription = c.getString(R.string.st_diag_go_back)
                    setOnClickListener { page = 0 }
                }
                view(R.id.set_row_lang).setOnClickListener { page = 1 }
                view(R.id.set_row_theme).setOnClickListener { page = 2 }
                view(R.id.set_row_logs).setOnClickListener { page = 4 }
                val copyLabel = c.getString(
                    if (copyingLogs) R.string.st_diag_copying_logs else R.string.st_diag_copy_logs
                )
                label(R.id.set_logs_copy_label).text = copyLabel
                label(R.id.set_logs_status).apply {
                    // Inline, accessible result instead of a system Toast over the app.
                    val status = copyLogStatus
                    text = status.orEmpty()
                    visibility = if (status == null) View.GONE else View.VISIBLE
                }
                view(R.id.set_logs_copy).apply {
                    isEnabled = !copyingLogs
                    // Keep contrast while a long export is being prepared.
                    alpha = 1f
                    contentDescription = copyLabel
                    setOnClickListener {
                        if (copyingLogs) return@setOnClickListener
                        copyingLogs = true
                        copyLogStatus = null
                        val exportContext = activity.applicationContext
                        val emptyMsg = c.getString(R.string.st_logs_empty)
                        val copiedMsg = c.getString(R.string.st_logs_copied)
                        val truncatedMsg = c.getString(R.string.st_logs_copied_truncated)
                        val failedMsg = c.getString(R.string.st_logs_copy_failed)
                        scope.launch {
                            try {
                                val payload = withContext(Dispatchers.IO) {
                                    AppLogStore.buildCopyPayload(exportContext)
                                }
                                copyLogStatus = if (payload.text.isEmpty()) {
                                    emptyMsg
                                } else {
                                    val clipboard = exportContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    if (clipboard == null) {
                                        failedMsg
                                    } else {
                                        val clip = ClipData.newPlainText("Guarly Logs", payload.text)
                                        if (Build.VERSION.SDK_INT >= 33) {
                                            clip.description.extras = PersistableBundle().apply {
                                                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                                            }
                                        }
                                        clipboard.setPrimaryClip(clip)
                                        if (payload.truncated) truncatedMsg else copiedMsg
                                    }
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                AppLogStore.error("settings", "Falha ao copiar logs", failure)
                                copyLogStatus = failedMsg
                            } finally {
                                copyingLogs = false
                            }
                        }
                    }
                }
                fun choices(id: Int, labels: List<String>, selectedIndex: Int, choose: (Int) -> Unit) {
                    val rows = root.findViewById<LinearLayout>(id)
                    rows.removeAllViews()
                    val dp = c.resources.displayMetrics.density
                    val pad = (14 * dp).toInt()
                    labels.forEachIndexed { i, name ->
                        rows.addView(TextView(c).apply {
                            text = name
                            textSize = 14f
                            setTextColor(c.getColor(R.color.zy_text_hi))
                            typeface = ResourcesCompat.getFont(c, R.font.chakra_petch_semibold)
                            setPadding(pad, 0, pad, 0)
                            minHeight = (48 * dp).toInt()
                            gravity = Gravity.CENTER_VERTICAL
                            isSelected = selectedIndex == i
                            isFocusable = true
                            background = GradientDrawable().apply {
                                cornerRadius = 14 * dp
                                setColor(c.getColor(if (selectedIndex == i) R.color.zy_accent_18 else R.color.zy_white_06))
                            }
                            setOnClickListener { choose(i) }
                        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (6 * dp).toInt() })
                    }
                }
                when (activePage) {
                    1 -> choices(R.id.set_lang_box, settingsLanguages.map { it.second }, selected) {
                        if (it != selected) { page = 0; updateLanguage(activity, settingsLanguages[it].first) }
                    }
                    2 -> choices(R.id.set_theme_box, listOf(c.getString(R.string.st_theme_dark), c.getString(R.string.st_theme_light)), if (dark) 0 else 1) {
                        val target = it == 0
                        if (target != dark) { page = 0; updateAppearance(activity, target) }
                    }
                }
            })
        }
    }
}
