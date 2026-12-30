package com.example.ui.zayon

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.currentStateAsState
import android.graphics.Bitmap
import android.text.TextWatcher
import android.text.Editable
import android.util.LruCache
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import com.example.cloud.features.cloudContext
import com.example.cloud.features.cloudColorResource
import com.example.cloud.features.cloudStringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.guarly.cloud.resources.R
import com.example.data.games.GameLibrary
import com.example.data.games.PlaytimeCollector
import com.example.data.games.CloudGameCatalog
import com.example.data.games.CloudPlaytimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class IslanderMode { Library, GameSpace }

@Composable
internal fun ZayonGamePickerSheet(
    mode: IslanderMode,
    onGamesChanged: () -> Unit,
    gameLibrary: GameLibrary,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    verifying: Boolean = false,
    onManageLibrary: () -> Unit
) {
    val context = cloudContext()
    key(mode) {
        val editing = mode == IslanderMode.Library
        var revision by rememberSaveable { mutableStateOf(0) }
        var type by rememberSaveable { mutableStateOf(0) }
        var status by rememberSaveable { mutableStateOf(if (editing) 1 else 0) }
        var closing by remember { mutableStateOf<(() -> Unit)?>(null) }
        fun close(action: () -> Unit) {
            if (closing != null) return
            closing = action
            // Os toques já salvaram a seleção. Atualize a Home uma vez ao fechar.
            if (editing && revision > 0) onGamesChanged()
        }
        val expansion = remember { Animatable(0f) }
        LaunchedEffect(closing) {
            val finish = closing
            val curve = if (finish == null) CubicBezierEasing(.2f, 0f, 0f, 1f)
                else CubicBezierEasing(.4f, 0f, 1f, 1f)
            expansion.animateTo(if (finish == null) 1f else 0f,
                tween(if (finish == null) 240 else 160, easing = curve))
            finish?.invoke()
        }
        val iconScope = rememberCoroutineScope()
        val lifecycle by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState()
        val applications by produceState<List<CloudGameCatalog.Entry>?>(null, gameLibrary, lifecycle) {
            if (lifecycle != androidx.lifecycle.Lifecycle.State.RESUMED) return@produceState
            value = withContext(Dispatchers.IO) {
                CloudGameCatalog.listLaunchableWithPlaytime(context, if (editing) null else gameLibrary.libraryPackages())
            }
        }
        var query by rememberSaveable { mutableStateOf("") }
        val added = remember(revision) { gameLibrary.libraryPackages() }
        val hero = remember(revision) { gameLibrary.heroPackage() }
        val apps = remember(applications, added) {
            applications?.let { installed ->
                val missing = added - installed.map { it.packageName }.toSet()
                installed + missing.map { CloudGameCatalog.Entry(it, it, null, true, unavailable = true) }
            }
        }
        val choices = remember(apps, revision, type, status, query) {
            val search = query.trim()
            apps.orEmpty().filter { app ->
                (!app.unavailable || app.packageName in added) && (editing || app.packageName in added) &&
                    (type == 0 || app.isGameCandidate == (type == 1)) &&
                    ((app.packageName in added) == (status == 0)) &&
                    (app.label.contains(search, ignoreCase = true) ||
                        app.packageName.contains(search, ignoreCase = true))
            }.sortedByDescending { it.packageName == hero }
        }
        val rowAction by rememberUpdatedState<(CloudGameCatalog.Entry) -> Unit> { app ->
            val pkg = app.packageName
            if (closing != null) return@rememberUpdatedState
            if (app.unavailable && pkg !in gameLibrary.libraryPackages()) return@rememberUpdatedState
            if (editing || app.unavailable) {
                val changed = if (pkg in gameLibrary.libraryPackages()) gameLibrary.removeGame(pkg) else gameLibrary.addGame(pkg)
                if (changed) {
                    revision++
                    if (!editing) onGamesChanged()
                } else Toast.makeText(context, "Não foi possível alterar a biblioteca (máx. 10).", Toast.LENGTH_SHORT).show()
            } else if (pkg in gameLibrary.libraryPackages() && gameLibrary.isLaunchable(pkg)) onSelect(pkg)
            else Toast.makeText(context, "O jogo não está mais disponível.", Toast.LENGTH_SHORT).show()
        }
        val dismiss by rememberUpdatedState<() -> Unit> {
            if (verifying) onDismiss() else close(onDismiss)
        }
        Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            BoxWithConstraints(Modifier.fillMaxSize().displayCutoutPadding().imePadding(), contentAlignment = Alignment.BottomCenter) {
                val showUsageAccess = editing && !PlaytimeCollector.hasUsageAccess(context)
                val showManageLibrary = !editing && apps != null && apps.none { it.packageName in added }
                val footerCount = (if (verifying) 1 else 0) +
                    (if (showUsageAccess) 1 else 0) + (if (showManageLibrary) 1 else 0)
                val panelMotion = rememberPickerPanelMotion(maxHeight, editing, choices.size, footerCount,
                    closing != null, dismiss)
                val panelHeight = panelMotion.height
                Box(Modifier.fillMaxSize().clickable(onClick = dismiss))
                Box(Modifier.widthIn(max = 560.dp).fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    BoxWithConstraints(Modifier.fillMaxWidth().height(panelHeight)
                        .graphicsLayer {
                            alpha = expansion.value
                            translationY = 36.dp.toPx() * (1f - expansion.value) + panelMotion.offset.toPx()
                        }
                        .background(cloudColorResource(R.color.zy_panel_bg),
                            androidx.compose.foundation.shape.RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                        .navigationBarsPadding()) {
                        val headerLimit = PickerPanelSizing.headerLimit(maxHeight.value, editing, choices.size,
                            LocalDensity.current.fontScale, footerCount).dp
                        Column(Modifier.fillMaxSize()) {
                            val headerScroll = rememberScrollState()
                            AndroidView(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(max = headerLimit)
                                .verticalScroll(headerScroll), factory = { hostContext ->
                    val ctx = com.example.cloud.ui.CloudResources.wrap(hostContext)
                                val content = LayoutInflater.from(ctx).inflate(R.layout.island_top, null, false).apply {
                                    findViewById<View>(R.id.island_close).setOnClickListener { dismiss() }
                                    findViewById<EditText>(R.id.island_query).setText(query)
                                    findViewById<EditText>(R.id.island_query).addTextChangedListener(object : TextWatcher {
                                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { query = s?.toString().orEmpty() }
                                        override fun afterTextChanged(s: Editable?) = Unit
                                    })
                                    val header = findViewById<LinearLayout>(R.id.island_header)
                                    if (!editing) (header.getChildAt(1) as? TextView)?.text = "Selecionar jogo"
                                    fun filters(id: Int, labels: List<Int>, initial: Int, change: (Int) -> Unit) {
                                        val group = findViewById<LinearLayout>(id)
                                        labels.forEachIndexed { i, label ->
                                            group.addView(ZyTextView(ctx).apply {
                                                textSize = 13f
                                                maxLines = 1
                                                typeface = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.chakra_petch_semibold)
                                                setText(label)
                                                gravity = android.view.Gravity.CENTER
                                                setTextColor(ctx.getColor(R.color.zy_text))
                                                alpha = if (i == initial) 1f else .55f
                                                setOnClickListener {
                                                    change(i)
                                                    for (j in labels.indices) group.getChildAt(j).alpha = if (j == i) 1f else .55f
                                                }
                                            }, LinearLayout.LayoutParams(0, (38 * resources.displayMetrics.density).toInt(), 1f))
                                        }
                                    }
                                    filters(R.id.island_types, listOf(R.string.hm_filter_all, R.string.hm_filter_game, R.string.hm_filter_app), type) { type = it }
                                    if (editing) filters(R.id.island_stats, listOf(R.string.hm_filter_added, R.string.hm_filter_not_added), status) { status = it }
                                    else findViewById<View>(R.id.island_stats).visibility = View.GONE
                                }
                                PickerDragRegion(ctx).apply {
                                    addView(content, android.widget.FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                                }
                            }, update = { header ->
                                header.motion = panelMotion
                                header.closing = closing != null
                                // A clipped heading must scroll to expose search/filters;
                                // the handle still drags the sheet as before.
                                header.headingScrolls = headerScroll.maxValue in 1 until Int.MAX_VALUE
                                header.findViewById<TextView>(R.id.island_count).text =
                                    context.getString(R.string.hm_island_count, added.size)
                            })
                            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
                                if (apps == null) Text(
                                    com.example.cloud.features.CloudLiveLabels.text("picker.loading", "Carregando jogos…", 32),
                                    color = cloudColorResource(R.color.zy_text_hi))
                                else if (choices.isEmpty()) {
                                    AndroidView(factory = { hostContext ->
                    val ctx = com.example.cloud.ui.CloudResources.wrap(hostContext)
                                        LayoutInflater.from(ctx).inflate(R.layout.item_island_empty, null, false)
                                    }, update = { empty ->
                                        val noGames = added.isEmpty() && status == 0
                                        empty.findViewById<TextView>(R.id.island_empty_title).text = context.getString(
                                            when {
                                                query.isNotBlank() -> R.string.hm_empty_not_found
                                                noGames -> R.string.hm_empty_none_added
                                                status == 1 && type == 0 -> R.string.hm_empty_all_added
                                                else -> R.string.hm_empty_no_apps
                                            }
                                        )
                                        empty.findViewById<TextView>(R.id.island_empty_sub).text =
                                            when {
                                                query.isNotBlank() -> context.getString(R.string.hm_empty_no_app_named, query.trim())
                                                noGames -> context.getString(R.string.hm_empty_sub)
                                                else -> ""
                                            }
                                    })
                                } else AndroidView(modifier = Modifier.fillMaxSize(), factory = { hostContext ->
                    val ctx = com.example.cloud.ui.CloudResources.wrap(hostContext)
                                    LayoutInflater.from(ctx).inflate(R.layout.island_content, null, false).apply {
                                        findViewById<RecyclerView>(R.id.island_list).apply {
                                            layoutManager = LinearLayoutManager(ctx)
                                            itemAnimator = null
                                            adapter = IslandRows(iconScope, editing, { rowAction(it) }) { pkg ->
                                                if (closing == null && gameLibrary.setHeroPackage(pkg)) revision++
                                            }
                                        }
                                    }
                                }, update = { content ->
                                    val recycler = content.findViewById<RecyclerView>(R.id.island_list)
                                    (recycler.adapter as IslandRows).submit(choices, hero, added)
                                })
                            }
                            if (verifying) {
                                Text(cloudStringResource(R.string.gs_checking_token),
                                    color = cloudColorResource(R.color.zy_accent),
                                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(16.dp))
                            }
                            if (showUsageAccess) {
                                TextButton(modifier = Modifier.align(Alignment.CenterHorizontally), onClick = { context.startActivity(PlaytimeCollector.usageAccessIntent()) }) {
                                    Text("Permitir acesso ao uso (tempo de jogo)")
                                }
                            }
                            if (showManageLibrary) {
                                TextButton(onClick = { close(onManageLibrary) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                                    Text(com.example.cloud.features.CloudLiveLabels.text(
                                        "picker.add_game", cloudStringResource(R.string.hm_add_game), 24))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private class IslandRows(
    private val scope: CoroutineScope,
    private val editing: Boolean,
    private val select: (CloudGameCatalog.Entry) -> Unit,
    private val promote: (String) -> Unit
) : RecyclerView.Adapter<IslandRows.Row>() {
    class Row(view: View) : RecyclerView.ViewHolder(view) {
        var iconJob: Job? = null
    }
    private val iconDispatcher = Dispatchers.IO.limitedParallelism(2)
    private val icons = object : LruCache<String, Bitmap>(3 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private var rows = emptyList<CloudGameCatalog.Entry>()
    private var hero: String? = null
    private var added = emptySet<String>()
    fun submit(rows: List<CloudGameCatalog.Entry>, hero: String?, added: Set<String>) {
        if (this.rows == rows && this.hero == hero && this.added == added) return
        this.added = added
        this.rows = rows
        this.hero = hero
        notifyDataSetChanged()
    }
    override fun getItemCount() = rows.size
    override fun onViewRecycled(holder: Row) {
        holder.iconJob?.cancel()
        holder.iconJob = null
        super.onViewRecycled(holder)
    }
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Row(LayoutInflater.from(parent.context).inflate(R.layout.item_island_app, parent, false))
    override fun onBindViewHolder(holder: Row, position: Int) {
        val row = rows[position]
        val v = holder.itemView
        val ctx = v.context
        v.findViewById<TextView>(R.id.app_name).text = row.label
        val category = ctx.getString(if (row.isGameCandidate) R.string.hm_filter_game else R.string.hm_filter_app)
        val playtime = row.playtimeMinutes?.let { CloudPlaytimeFormatter.format(ctx, it) }
        v.findViewById<TextView>(R.id.app_type).text =
            if (row.unavailable) "Indisponível" else listOfNotNull(category, playtime, "★".takeIf { row.packageName == hero }).joinToString(" · ")
        val member = row.packageName in added
        val ink = ctx.getColor(if (member) R.color.zy_on_accent else R.color.zy_accent)
        val enabled = member || added.size < GameLibrary.MAX_GAMES
        v.findViewById<android.widget.ImageView>(R.id.app_toggle_icon).apply {
            visibility = if (editing) View.VISIBLE else View.GONE
            setImageResource(if (member) R.drawable.ic_check else R.drawable.ic_add)
            setColorFilter(ink)
        }
        v.findViewById<TextView>(R.id.app_toggle_label).apply {
            setTextColor(ink)
            if (row.unavailable) text = "Remover" else if (!editing) text = "Selecionar" else setText(if (member) R.string.hm_filter_added else R.string.hm_add)
        }
        v.findViewById<ZyBox>(R.id.app_toggle).apply {
            bg = ctx.getColor(if (member) R.color.zy_accent_fill else R.color.zy_accent_12)
            shadowMix = if (member) 1f else 0f
            isEnabled = enabled
            contentDescription = if (row.unavailable || (editing && member)) "Remover ${row.label}" else null
            setOnClickListener { select(row) }
        }
        v.findViewById<ZyBox>(R.id.app_row).apply {
            bg = ctx.getColor(if (member) R.color.zy_accent_06 else R.color.zy_white_04)
            setBorderColor(ctx.getColor(if (member) R.color.zy_accent_30 else R.color.zy_white_07))
            isEnabled = enabled
            alpha = if (enabled) 1f else .4f
            contentDescription = when {
                row.unavailable -> "${row.label} indisponível"
                editing && member -> "Destacar ${row.label}"
                else -> row.label
            }
            if (row.unavailable) {
                setOnClickListener(null)
                isClickable = false
            } else setOnClickListener { if (editing && member) promote(row.packageName) else select(row) }
        }
        val icon = v.findViewById<GameIconView>(R.id.app_icon)
        holder.iconJob?.cancel()
        val pkg = row.packageName
        val color = ctx.getColor(R.color.zy_game_default)
        val cached = icons.get(pkg)
        icon.b(cached, color)
        if (!row.unavailable && cached == null) {
            val size = (46 * ctx.resources.displayMetrics.density).toInt().coerceAtLeast(1)
            holder.iconJob = scope.launch {
                val bitmap = withContext(iconDispatcher) {
                    CloudGameCatalog.renderIcon(ctx, pkg, size)
                } ?: return@launch
                icons.put(pkg, bitmap)
                icon.b(bitmap, color)
            }
        }
    }
}
