package com.example.cloud.features

import android.text.Layout
import android.text.StaticLayout
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.cloud.CloudLivePresentation
import com.example.guarly.cloud.resources.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect

/** UI-only consumer of the host's verified, process-stable StateFlow.
 * All View IDs and keys below are owned by this module, not received from the
 * network. This changes text only; no action, screen, layout or loader changes. */
object CloudLiveLabels {
    data class Target(val view: TextView, val key: String, val maxLength: Int,
                      val fallback: CharSequence = view.text, val fallbackResource: Int = 0) {
        fun original(): CharSequence = if (fallbackResource != 0)
            view.context.getText(fallbackResource) else fallback
    }

    private data class Spec(val id: Int, val key: String, val maxLength: Int, val fallback: Int)

    private fun targets(root: View, specs: List<Spec>): List<Target> = specs.mapNotNull { s ->
        root.findViewById<TextView>(s.id)?.let { view ->
            Target(view, s.key, s.maxLength, fallbackResource = s.fallback)
        }
    }

    /** Attach-bound subscription; all changes run on Android's main dispatcher.
     * An unattached screen holds no collector, and a retained/re-attached View
     * receives the latest labels. The original View instance stays in place. */
    fun bind(root: View, targets: List<Target>) {
        if (targets.isEmpty()) return
        val flow = CloudLivePresentation.labels
        val listener = object : View.OnAttachStateChangeListener, View.OnLayoutChangeListener {
            private var scope: CoroutineScope? = null

            fun refresh(labels: Map<String, Map<String, String>> = flow.value) {
                if (!root.isAttachedToWindow) return
                for (target in targets) {
                    val view = target.view
                    val original = target.original()
                    val language = view.resources.configuration.locales[0]?.language.orEmpty()
                    val candidate = LiveLabelPolicy.resolve(labels, target.key, language, original, target.maxLength)
                    val desired = if (candidate == original || fits(view, candidate)) candidate else original
                    if (view.text != desired) view.text = desired
                }
            }
            override fun onViewAttachedToWindow(v: View) {
                if (scope != null) return
                root.addOnLayoutChangeListener(this)
                targets.forEach { it.view.addOnLayoutChangeListener(this) }
                val active = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
                scope = active
                refresh()
                active.launch { flow.collect { refresh(it) } }
            }
            override fun onViewDetachedFromWindow(v: View) {
                root.removeOnLayoutChangeListener(this)
                targets.forEach { it.view.removeOnLayoutChangeListener(this) }
                scope?.cancel()
                scope = null
            }
            override fun onLayoutChange(v: View, left: Int, top: Int, right: Int, bottom: Int,
                                        oldLeft: Int, oldTop: Int, oldRight: Int, oldBottom: Int) {
                if (left != oldLeft || top != oldTop || right != oldRight || bottom != oldBottom) refresh()
            }
        }
        root.addOnAttachStateChangeListener(listener)
        if (root.isAttachedToWindow) listener.onViewAttachedToWindow(root)
    }

    /** Only expand a wrap-content label inside already allocated parent
     * space, where sibling bounds are known. Never take width from a weighted
     * sibling, change LayoutParams, or assume free space in an arbitrary
     * overlapping/constraint container. */
    private fun availableWidth(view: TextView): Int {
        var width = view.width
        val params = view.layoutParams
        val parent = view.parent as? ViewGroup
        if (params?.width == ViewGroup.LayoutParams.WRAP_CONTENT && parent != null &&
            parent.width > 0 && view.maxEms !in 1..1000) {
            fun margins(child: View): Int =
                (child.layoutParams as? ViewGroup.MarginLayoutParams)?.let { it.marginStart + it.marginEnd } ?: 0
            val content = parent.width - parent.paddingLeft - parent.paddingRight - margins(view)
            val spare = when {
                parent is LinearLayout && parent.orientation == LinearLayout.VERTICAL -> content
                parent is LinearLayout && parent.orientation == LinearLayout.HORIZONTAL -> {
                    var occupied = 0
                    for (index in 0 until parent.childCount) {
                        val sibling = parent.getChildAt(index)
                        if (sibling !== view && sibling.visibility != View.GONE) {
                            occupied += sibling.width + margins(sibling)
                        }
                    }
                    content - occupied
                }
                parent is FrameLayout && parent.childCount == 1 -> content
                else -> width
            }
            width = maxOf(width, spare)
        }
        val maxWidth = view.maxWidth
        if (maxWidth >= 0) width = minOf(width, maxWidth)
        return width - view.compoundPaddingLeft - view.compoundPaddingRight
    }

    /** Preserve the existing measured text height and line count. A label
     * that needs more room falls back; fonts, clipping, actions and layout
     * constraints remain unchanged. Before first layout, keep the original. */
    private fun fits(view: TextView, candidate: CharSequence): Boolean {
        if (view.width <= 0) return false
        val width = availableWidth(view)
        val height = view.height - view.compoundPaddingTop - view.compoundPaddingBottom
        val currentLayout = view.layout ?: return false
        if (width <= 0 || height <= 0) return false
        if (currentLayout.lineCount <= 1 || view.maxLines == 1) {
            return Layout.getDesiredWidth(candidate, view.paint) <= width + 0.5f
        }
        val trial = StaticLayout.Builder.obtain(candidate, 0, candidate.length, view.paint, width)
            .setAlignment(currentLayout.alignment)
            .setIncludePad(view.includeFontPadding)
            .setLineSpacing(view.lineSpacingExtra, view.lineSpacingMultiplier)
            .setBreakStrategy(view.breakStrategy)
            .setHyphenationFrequency(view.hyphenationFrequency)
            .build()
        return trial.lineCount <= minOf(currentLayout.lineCount, view.maxLines) && trial.height <= height
    }

    @Composable
    fun text(key: String, fallback: String, maxLength: Int): String {
        val labels by CloudLivePresentation.labels.collectAsStateWithLifecycle()
        val locale = LocalConfiguration.current.locales[0]?.language.orEmpty()
        return LiveLabelPolicy.resolve(labels, key, locale, fallback, maxLength).toString()
    }

    @JvmStatic fun bindHome(root: View) = bind(root, targets(root, listOf(
        Spec(R.id.home_title, "home.title", 32, R.string.hm_home_title),
        Spec(R.id.live_fragment_home_hm_tagline, "home.tagline", 48, R.string.hm_tagline),
        Spec(R.id.live_fragment_home_hm_gs_enter, "home.game_space.enter", 20, R.string.hm_gs_enter),
        Spec(R.id.live_fragment_home_hm_gs_name, "home.game_space.title", 28, R.string.hm_gs_name),
        Spec(R.id.live_fragment_home_hm_library_title, "home.library.title", 32, R.string.hm_library_title),
        Spec(R.id.home_add_label, "home.library.add", 16, R.string.hm_add),
        Spec(R.id.live_fragment_home_hm_empty_title, "home.library.empty.title", 36, R.string.hm_empty_title),
        Spec(R.id.live_fragment_home_hm_empty_sub, "home.library.empty.subtitle", 80, R.string.hm_empty_sub),
        Spec(R.id.live_fragment_home_hm_add_game, "home.library.add_game", 24, R.string.hm_add_game),
        Spec(R.id.live_fragment_home_hm_last_played, "home.last_played", 24, R.string.hm_last_played),
        Spec(R.id.live_fragment_home_hm_play, "home.play", 18, R.string.hm_play),
        Spec(R.id.home_rest_label, "home.library.others", 32, R.string.hm_others)
    )))

    @JvmStatic fun bindNavigation(root: View) = bind(root, targets(root, listOf(
        Spec(R.id.live_zayon_nav_bar_hm_profile_title, "nav.profile", 14, R.string.hm_profile_title),
        Spec(R.id.live_zayon_nav_bar_hm_home_title, "nav.home", 14, R.string.hm_home_title),
        Spec(R.id.live_zayon_nav_bar_hm_game, "nav.game_lab", 14, R.string.hm_game)
    )))

    @JvmStatic fun bindSettings(root: View) = bind(root, targets(root, listOf(
        Spec(R.id.live_settings_sheet_st_title, "settings.title", 36, R.string.st_title),
        Spec(R.id.live_settings_sheet_st_appearance, "settings.appearance", 32, R.string.st_appearance),
        Spec(R.id.live_settings_sheet_st_theme_row_sub, "settings.theme.subtitle", 72, R.string.st_theme_row_sub),
        Spec(R.id.live_settings_sheet_st_language, "settings.language", 32, R.string.st_language),
        Spec(R.id.live_settings_sheet_st_lang_row_sub, "settings.language.subtitle", 72, R.string.st_lang_row_sub),
        Spec(R.id.live_settings_sheet_st_logs, "settings.logs", 32, R.string.st_logs),
        Spec(R.id.live_settings_sheet_st_logs_row_sub, "settings.logs.subtitle", 72, R.string.st_logs_row_sub),
        Spec(R.id.live_settings_sheet_st_language_2, "settings.language", 32, R.string.st_language),
        Spec(R.id.live_settings_sheet_st_lang_page_sub, "settings.language.page.subtitle", 80, R.string.st_lang_page_sub),
        Spec(R.id.live_settings_sheet_st_appearance_2, "settings.appearance", 32, R.string.st_appearance),
        Spec(R.id.live_settings_sheet_st_theme_page_sub, "settings.appearance.page.subtitle", 80, R.string.st_theme_page_sub),
        Spec(R.id.live_settings_sheet_st_logs_2, "settings.logs", 32, R.string.st_logs),
        Spec(R.id.live_settings_sheet_st_logs_page_sub, "settings.logs.page.subtitle", 80, R.string.st_logs_page_sub)
    )))

    @JvmStatic fun bindGameSpace(root: View) = bind(root, targets(root, listOf(
        Spec(R.id.live_activity_game_space_gs_eyebrow, "gamespace.eyebrow", 24, R.string.gs_eyebrow),
        Spec(R.id.live_activity_game_space_gs_title_game, "gamespace.game.title", 36, R.string.gs_title_game),
        Spec(R.id.live_gs_page_perf_gs_eyebrow, "gamespace.eyebrow", 24, R.string.gs_eyebrow),
        Spec(R.id.live_gs_page_perf_gs_title_perf, "gamespace.performance.title", 36, R.string.gs_title_perf),
        Spec(R.id.live_gs_page_perf_gs_graph_60s, "gamespace.performance.graph.history", 20, R.string.gs_graph_60s),
        Spec(R.id.live_gs_page_perf_gs_graph_now, "gamespace.performance.graph.now", 20, R.string.gs_graph_now),
        Spec(R.id.live_gs_page_perf_gs_clean_ram, "gamespace.performance.clean_ram", 28, R.string.gs_clean_ram),
        Spec(R.id.live_gs_page_perf_gs_heavy_apps, "gamespace.performance.heavy_apps", 32, R.string.gs_heavy_apps),
        Spec(R.id.live_gs_page_perf_gs_apps_footer, "gamespace.performance.footer", 80, R.string.gs_apps_footer),
        Spec(R.id.live_gs_page_batt_gs_eyebrow, "gamespace.eyebrow", 24, R.string.gs_eyebrow),
        Spec(R.id.live_gs_page_batt_gs_title_batt, "gamespace.battery.title", 36, R.string.gs_title_batt),
        Spec(R.id.live_gs_page_batt_gs_batt_saver, "gamespace.battery.saver", 28, R.string.gs_batt_saver),
        Spec(R.id.live_gs_page_batt_gs_batt_saver_note, "gamespace.battery.saver_note", 80, R.string.gs_batt_saver_note),
        Spec(R.id.live_gs_page_batt_gs_fast_charge, "gamespace.battery.fast_charge", 28, R.string.gs_fast_charge),
        Spec(R.id.live_gs_page_batt_gs_fc_charger_label, "gamespace.battery.charger", 24, R.string.gs_fc_charger_label),
        Spec(R.id.live_gs_page_batt_gs_fc_proto_label, "gamespace.battery.protocol", 24, R.string.gs_fc_proto_label),
        Spec(R.id.live_gs_page_gfx_gs_eyebrow, "gamespace.eyebrow", 24, R.string.gs_eyebrow),
        Spec(R.id.live_gs_page_gfx_gs_title_gfx, "gamespace.graphics.title", 36, R.string.gs_title_gfx),
        Spec(R.id.live_gs_page_gfx_gs_gfx_per_game, "gamespace.graphics.per_game", 32, R.string.gs_gfx_per_game),
        Spec(R.id.live_gs_page_gfx_gs_label_graphics, "gamespace.graphics.section", 32, R.string.gs_label_graphics),
        Spec(R.id.live_gs_page_gfx_gs_refresh_rate, "gamespace.graphics.refresh_rate", 32, R.string.gs_refresh_rate),
        Spec(R.id.live_gs_page_gfx_gs_color_mode, "gamespace.graphics.color_mode", 28, R.string.gs_color_mode),
        Spec(R.id.live_gs_page_gfx_gs_fps_limit, "gamespace.graphics.fps_limit", 28, R.string.gs_fps_limit),
        Spec(R.id.live_gs_page_gfx_gs_gfx_driver, "gamespace.graphics.driver", 28, R.string.gs_gfx_driver),
        Spec(R.id.live_gs_page_gfx_gs_label_performance, "gamespace.graphics.performance_section", 32, R.string.gs_label_performance),
        Spec(R.id.live_gs_page_gfx_gs_game_mode, "gamespace.graphics.game_mode", 28, R.string.gs_game_mode),
        Spec(R.id.live_gs_page_gfx_gs_fixed_perf, "gamespace.graphics.fixed_performance", 32, R.string.gs_fixed_perf),
        Spec(R.id.live_gs_page_gfx_gs_fixed_perf_sub, "gamespace.graphics.fixed_performance.subtitle", 80, R.string.gs_fixed_perf_sub)
    )))

    fun gameLabTargets(root: View): List<Target> = targets(root, listOf(
        Spec(R.id.live_activity_ff_game_lab_gl_title, "gamelab.title", 32, R.string.gl_title),
        Spec(R.id.live_activity_ff_game_lab_gl_chip_test, "gamelab.badge", 18, R.string.gl_chip_test),
        Spec(R.id.live_activity_ff_game_lab_gl_this_screen, "gamelab.device.title", 32, R.string.gl_this_screen),
        Spec(R.id.live_activity_ff_game_lab_gl_screen_tests, "gamelab.tests.title", 36, R.string.gl_screen_tests),
        Spec(R.id.live_activity_ff_game_lab_ff_test_hint, "gamelab.tests.hint", 80, R.string.ff_test_hint)
    ))
}
