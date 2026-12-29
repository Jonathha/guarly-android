package com.example.ui.zayon

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.example.guarly.cloud.resources.R
import com.example.ui.zayon.home.HeroCardView

internal fun bindAccount(root: View, account: HomeAccount) {
    val accountId = account.credits?.accountId
    val idLabel = if (accountId != null) "ID da conta" else "ID do aparelho"
    root.findViewById<TextView>(R.id.home_player_id)?.apply {
        text = account.displayId
        contentDescription = "$idLabel: $text"
        ((parent as? LinearLayout)?.getChildAt(0) as? TextView)?.text =
            account.credits?.displayName ?: idLabel.uppercase()
    }

}

internal fun bindLibrary(
    root: View,
    library: HomeLibrary,
    homeController: HomeAnimController,
    requestOpen: (PendingOpen) -> Unit
) {
    val context = root.context
    val libraryRows = library.rows
    val heroRow = libraryRows.firstOrNull { it.packageName == library.heroPackage }
    val restRows = libraryRows.asReversed().filterNot { it === heroRow }
    root.findViewById<View>(R.id.home_lib_count).visibility = View.VISIBLE
    root.findViewById<TextView>(R.id.home_lib_count)?.text =
        context.getString(R.string.hm_lib_count, libraryRows.size)
    val hasGames = libraryRows.isNotEmpty()
    root.findViewById<View>(R.id.home_empty)?.visibility =
        if (hasGames) View.GONE else View.VISIBLE
    val heroView = root.findViewById<HeroCardView>(R.id.home_hero)
    heroView?.visibility = if (hasGames) View.VISIBLE else View.GONE
    if (heroRow != null && heroView != null) {
        val accent = context.getColor(R.color.zy_game_default)
        heroView.g(heroRow.label, heroRow.playtimeText, heroRow.icon, accent)
        homeController.onHeroBound(heroView, heroRow.packageName)
        root.findViewById<View>(R.id.hero_main)?.setOnClickListener {
            requestOpen(PendingOpen.Game(heroRow.packageName))
        }
    } else {
        heroView?.h()
        heroView?.k0?.b(null, 0)
        root.findViewById<View>(R.id.hero_main).setOnClickListener(null)
        homeController.onHeroCleared()
    }
    val restLabel = root.findViewById<View>(R.id.home_rest_label)
    val restCard = root.findViewById<View>(R.id.home_rest_card)
    val restList = root.findViewById<LinearLayout>(R.id.home_rest_list)
    restLabel?.visibility = if (restRows.isEmpty()) View.GONE else View.VISIBLE
    restCard?.visibility = if (restRows.isEmpty()) View.GONE else View.VISIBLE
    restList?.let { list ->
        val childCount = (restRows.size * 2 - 1).coerceAtLeast(0)
        if (list.childCount > childCount) list.removeViews(childCount, list.childCount - childCount)
        val inflater = LayoutInflater.from(context)
        val dividerHeight = Math.round(context.resources.displayMetrics.density).coerceAtLeast(1)
        restRows.forEachIndexed { index, row ->
            val item = list.getChildAt(index * 2) ?: run {
                if (index > 0) {
                    val divider = View(context)
                    divider.setBackgroundColor(context.getColor(R.color.zy_white_06))
                    list.addView(divider, ViewGroup.LayoutParams.MATCH_PARENT, dividerHeight)
                }
                inflater.inflate(R.layout.item_home_game, list, false).also { list.addView(it) }
            }
            item.findViewById<TextView>(R.id.row_name).text = row.label
            item.findViewById<TextView>(R.id.row_time).text = row.playtimeText
            item.findViewById<GameIconView>(R.id.row_icon).b(row.icon, context.getColor(R.color.zy_game_default))
            item.setOnClickListener { requestOpen(PendingOpen.Highlight(row.packageName)) }
        }
    }
}
