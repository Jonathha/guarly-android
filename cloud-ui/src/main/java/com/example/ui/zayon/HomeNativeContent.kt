package com.example.ui.zayon

import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.guarly.cloud.resources.R

/**
 * Home nativa do Zayon, hospedada em Compose via AndroidView.
 * O layout (fragment_home.xml) e as views (HeroCardView, BarView, GameIconView, ZyBox)
 * são os originais do Zayon, copiados. O controlador (HomeFragment.java) NÃO foi copiado:
 * a Home em Compose usa o binder abaixo com as fontes de dados do FF e integra o
 * GameLaunchSheet nativo e a abertura do GameSpaceActivity com o seletor local e o
 * TokenBalanceSheet alimentado pela carteira do Worker.
 *   - biblioteca: GameLibrary do FF (mesmo esquema, + chave "hero"; o hero padrão é
 *     o último da lista, como c90 faz quando "hero" é nulo);
 *   - barra de Token: créditos KEY do servidor (CreditsClient), NÃO tokens do Zayon (ZyCore.balance()/economy());
 *   - tempo jogado: UsageStats real (PlaytimeCollector, apresentação CloudGameCatalog); sem a permissão,
 *     mostra "—" e oferece o fluxo de concessão;
 *   - abrir jogo: abre o GameLaunchSheet (segurar para jogar, integrado via AndroidView com BackHandler),
 *     com fallback para lançamento direto caso a sheet ou a Activity não estejam disponíveis;
 *   - card Game Space: abre o seletor da biblioteca antes de encaminhar o pacote escolhido.
 */
@Composable
internal fun HomeNativeContent(
    modifier: Modifier,
    homeController: HomeAnimController,
    account: HomeAccount,
    library: HomeLibrary?,
    requestOpen: (PendingOpen) -> Unit,
    planClock: Long,
    launchSheet: GameLaunchSheet?,
    gameFeaturesReady: Boolean,
    onContentViewReady: ((View) -> Unit)?,
    refreshCredits: () -> Unit,
    onOpenPicker: () -> Unit
) {
    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize().safeDrawingPadding(),
            factory = { hostContext ->
                val ctx = com.example.cloud.ui.CloudResources.wrap(hostContext)
                LayoutInflater.from(ctx).inflate(R.layout.fragment_home, null, false).apply {
                    // Fundo original da home (HomeFragment.E()).
                    background = RootBackgroundDrawable(ctx)
                    com.example.cloud.features.HomeVisualSpec.apply(this)
                    findViewById<LinearLayout>(R.id.home_rest_list)?.clipChildren = false
                    findViewById<TextView>(R.id.home_version).text = "v${ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty()}"
                    // Unknown is not an empty library. Keep its actual header
                    // visible with the same neutral placeholder used elsewhere.
                    findViewById<View>(R.id.home_empty).visibility = View.GONE
                    findViewById<TextView>(R.id.home_lib_count).apply {
                        text = "—"
                        visibility = View.VISIBLE
                    }
                    findViewById<View>(R.id.home_gs_card).setOnClickListener {
                        requestOpen(PendingOpen.Space)
                    }
                    homeController.attach(this) {
                        onOpenPicker()
                    }
                    bindTokenBar(ctx, this, null) { refreshCredits() }
                    com.example.cloud.features.CloudLiveLabels.bindHome(this)
                }
            },
            onReset = null,
            onRelease = { homeController.release(it) },
            update = { root ->
                homeController.bind(root, account, library, requestOpen, planClock) { refreshCredits() }
                // Health means this real Home was bound and can draw, not that
                // credits or PackageManager reads finished. The host schedules
                // its actual onFirstHomeDraw callback separately.
                homeController.contentBound(root, onContentViewReady)
            }
        )

        launchSheet?.let { sheet ->
            AndroidView(modifier = Modifier.fillMaxSize(), factory = { sheet },
                onReset = null, onRelease = { it.setLaunchEnabled(false) },
                update = { it.setLaunchEnabled(gameFeaturesReady) })
        }
    }
}
