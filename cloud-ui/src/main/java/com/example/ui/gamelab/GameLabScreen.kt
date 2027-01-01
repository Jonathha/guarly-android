package com.example.ui.gamelab

import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.example.guarly.cloud.resources.R
import com.example.ui.zayon.RootBackgroundDrawable
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun GameLabScreen(
    resources: (Context) -> Context,
    onContentViewReady: ((View) -> Unit)? = null,
    onLaunch: (Intent) -> Unit
) {
    val launch by rememberUpdatedState(onLaunch)
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val context = LocalContext.current.applicationContext
    var status by remember { mutableStateOf<DeviceStatus?>(null) }
    LaunchedEffect(context, lifecycle) {
        if (lifecycle != androidx.lifecycle.Lifecycle.State.RESUMED) return@LaunchedEffect
        while (true) {
            status = withContext(Dispatchers.IO) { DeviceStatus.read(context) }
            delay(5_000)
        }
    }
    AndroidView(
        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        factory = { hostContext ->
                val context = resources(hostContext)
            LayoutInflater.from(context).inflate(R.layout.activity_ff_game_lab, null).also { root ->
                GameLab.bind(root) { launch(it) }
                onContentViewReady?.invoke(root)
            }
        },
        update = { root ->
            if (lifecycle == androidx.lifecycle.Lifecycle.State.RESUMED) GameLab.refresh(root)
            GameLab.renderDeviceStatus(root, status)
        }
    )
}

private object GameLab {
    private const val MODE_GRID = 0
    private const val MODE_GHOST = 1
    private const val MODE_MULTI = 2
    private const val MODE_SAMPLING = 3
    private const val MODE_JITTER = 4
    private const val PREFS = "ff_touch_test"
    private const val NATIVE_PREFS = "zayon_touch_test"

    private data class Test(val row: Int, val mode: Int, val key: String, val icon: Int, val title: Int, val hint: Int)
    private val tests = listOf(
        Test(R.id.gl_t_grid, MODE_GRID, "grid", R.drawable.ic_grid_on, R.string.gl_test_title_grid, R.string.gl_test_sub_grid),
        Test(R.id.gl_t_ghost, MODE_GHOST, "ghost", R.drawable.ic_radar, R.string.gl_test_title_ghost, R.string.gl_test_sub_ghost),
        Test(R.id.gl_t_multi, MODE_MULTI, "multi", R.drawable.ic_touch_app, R.string.gl_test_title_multi, R.string.gl_test_sub_multi),
        Test(R.id.gl_t_samp, MODE_SAMPLING, "samp", R.drawable.ic_swipe, R.string.gl_test_title_samp, R.string.gl_test_sub_samp),
        Test(R.id.gl_t_jit, MODE_JITTER, "jit", R.drawable.ic_gesture, R.string.gl_test_title_jit, R.string.gl_test_sub_jit)
    )

    fun bind(root: View, launch: (Intent) -> Unit) = with(root) {
        background = RootBackgroundDrawable(context)
        findViewById<TextView>(R.id.gl_model).text = Build.MODEL
        val liveLabels = com.example.cloud.features.CloudLiveLabels.gameLabTargets(root).toMutableList()
        for (test in tests) {
            val row = findViewById<View>(test.row)
            row.findViewById<ImageView>(R.id.gl_test_icon).setImageResource(test.icon)
            row.findViewById<TextView>(R.id.gl_test_title).setText(test.title)
            row.findViewById<TextView>(R.id.gl_test_sub).setText(test.hint)
            // test.key comes from the five local static Test entries, not data or network.
            liveLabels += com.example.cloud.features.CloudLiveLabels.Target(
                row.findViewById(R.id.gl_test_title), "gamelab.test.${test.key}.title", 36,
                fallbackResource = test.title)
            liveLabels += com.example.cloud.features.CloudLiveLabels.Target(
                row.findViewById(R.id.gl_test_sub), "gamelab.test.${test.key}.hint", 80,
                fallbackResource = test.hint)
            row.isFocusable = true
            row.setOnClickListener {
                launch(Intent(context, com.zayon.optimize.ui.gamelab.TouchTestActivity::class.java)
                    .putExtra("test", test.mode))
            }
        }
        com.example.cloud.features.CloudLiveLabels.bind(root, liveLabels)
    }

    fun refresh(root: View) = with(root) {
        val native = context.getSharedPreferences(NATIVE_PREFS, Context.MODE_PRIVATE)
        var completed = 0
        val previous = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        for (test in tests) {
            val row = findViewById<View>(test.row)
            val prefix = "mode_${test.mode}"
            val hasNative = native.getBoolean("${test.key}_has", false)
            val hasPrevious = previous.getBoolean("${prefix}_has", false)
            val ok = if (hasNative) native.getBoolean("${test.key}_ok", false) else previous.getBoolean("${prefix}_ok", false)
            val tested = hasNative || hasPrevious
            if (tested) completed++
            row.findViewById<TextView>(R.id.gl_test_state).apply {
                setText(if (!tested) R.string.gl_state_untested else if (ok) R.string.gl_state_normal else R.string.gl_state_problem)
                setTextColor(context.getColor(if (!tested) R.color.zy_text_soft else if (ok) R.color.zy_ov_green else R.color.zy_ov_coral))
            }
            val result = when {
                hasNative -> native.getString("${test.key}_v", null).orEmpty()
                hasPrevious -> "${previous.getInt("${prefix}_score", 0)}/100"
                else -> ""
            }
            row.findViewById<TextView>(R.id.gl_test_value).apply {
                text = result
                visibility = if (result.isBlank()) View.GONE else View.VISIBLE
            }
        }
        findViewById<TextView>(R.id.ff_lab_count).text = context.getString(R.string.ff_tests_done, completed, tests.size)
        findViewById<ProgressBar>(R.id.ff_lab_progress).apply {
            max = tests.size
            setProgress(completed, true)
        }
        @Suppress("DEPRECATION")
        val mode = display?.mode
        setSpec(R.id.gl_spec_hz, R.string.gl_spec_refresh, mode?.let { "${it.refreshRate.roundToInt()} Hz" })
        setSpec(R.id.gl_spec_res, R.string.gl_spec_res, mode?.let { "${it.physicalWidth} × ${it.physicalHeight}" })
        setSpec(R.id.gl_spec_samp, R.string.gl_spec_sampling, native.getString("samp_v", null))
        setSpec(R.id.gl_spec_fingers, R.string.gl_spec_fingers, native.getInt("multi_n", 0).takeIf { it > 0 }?.toString())
    }

    fun renderDeviceStatus(root: View, status: DeviceStatus?) = with(root) {
        val thermal = when (status?.thermal) {
            DeviceStatusPolicy.Thermal.NONE -> R.string.gl_status_idle
            DeviceStatusPolicy.Thermal.LIGHT -> R.string.gl_status_light
            DeviceStatusPolicy.Thermal.MODERATE -> R.string.gl_status_moderate
            DeviceStatusPolicy.Thermal.SEVERE -> R.string.gl_status_severe
            DeviceStatusPolicy.Thermal.CRITICAL -> R.string.gl_status_critical
            DeviceStatusPolicy.Thermal.EMERGENCY -> R.string.gl_status_emergency
            DeviceStatusPolicy.Thermal.SHUTDOWN -> R.string.gl_status_shutdown
            else -> null
        }
        val network = when (status?.network) {
            DeviceStatusPolicy.Network.DISCONNECTED -> R.string.gl_status_no_network
            DeviceStatusPolicy.Network.SIGN_IN -> R.string.gl_status_portal
            DeviceStatusPolicy.Network.VALIDATED -> R.string.gl_status_validated
            DeviceStatusPolicy.Network.UNVALIDATED -> R.string.gl_status_unvalidated
            else -> null
        }
        fun stateLabel(value: Boolean?): String? = when (value) {
            true -> context.getString(R.string.gl_status_on)
            false -> context.getString(R.string.gl_status_off)
            null -> null
        }
        setSpec(R.id.gl_spec_thermal, R.string.gl_spec_thermal, thermal?.let(context::getString))
        setSpec(R.id.gl_spec_power, R.string.gl_spec_power, stateLabel(status?.batterySaver))
        setSpec(R.id.gl_spec_network, R.string.gl_spec_network, network?.let(context::getString))
        setSpec(R.id.gl_spec_dns, R.string.gl_spec_dns, stateLabel(status?.privateDns))
    }

    private fun View.setSpec(rowId: Int, label: Int, value: String?) {
        val row = findViewById<View>(rowId)
        row.findViewById<TextView>(R.id.gl_spec_label).setText(label)
        row.findViewById<TextView>(R.id.gl_spec_value).text = value ?: "—"
    }
}
