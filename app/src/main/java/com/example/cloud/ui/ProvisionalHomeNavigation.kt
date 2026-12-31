package com.example.cloud.ui

/** Stable, presentation-only route IDs. Never a session or feature capability. */
enum class ProvisionalHomeRoute {
    HOME, PROFILE, GAME_LAB, SETTINGS
}

/** Optional handoff to the verified product UI, never called to load that UI. */
interface CloudUiNavigation {
    fun setInitialRoute(route: ProvisionalHomeRoute)
    /** Only the four safe route IDs can cross back to the installed shell. */
    fun observeRoute(observer: (ProvisionalHomeRoute) -> Unit)
}

internal data class PublicHomeCard(
    val id: String,
    val title: String,
    val lockedDescription: String,
    val destination: ProvisionalHomeRoute? = null
)

/**
 * The installed shell has no callback for product actions, account reads, package
 * queries, game launches or settings writes. Its entire navigation is this
 * finite graph. Its labels are installed constants, not saved presentations.
 */
internal object ProvisionalHomeNavigation {
    val tabs = listOf(ProvisionalHomeRoute.PROFILE, ProvisionalHomeRoute.HOME, ProvisionalHomeRoute.GAME_LAB)
    val pages = mapOf(
        ProvisionalHomeRoute.HOME to listOf(
            PublicHomeCard("game-space", "Game Space", "Aguardando autorização"),
            PublicHomeCard("tokens", "Tokens", "Saldo indisponível"),
            PublicHomeCard("library", "Biblioteca de jogos", "Biblioteca indisponível"),
            PublicHomeCard("add-game", "Adicionar jogo", "Disponível após confirmação")
        ),
        ProvisionalHomeRoute.PROFILE to listOf(
            PublicHomeCard("identity", "Identidade", "Perfil indisponível"),
            PublicHomeCard("plan", "Plano e conta", "Dados indisponíveis"),
            PublicHomeCard("activation", "Ativação", "Disponível após confirmação"),
            PublicHomeCard("settings", "Ajustes", "", ProvisionalHomeRoute.SETTINGS)
        ),
        ProvisionalHomeRoute.GAME_LAB to listOf(
            PublicHomeCard("device", "Dispositivo", "Informações indisponíveis"),
            PublicHomeCard("diagnostics", "Diagnósticos", "Disponíveis após confirmação"),
            PublicHomeCard("results", "Resultados", "Resultados indisponíveis")
        ),
        ProvisionalHomeRoute.SETTINGS to listOf(
            PublicHomeCard("appearance", "Aparência", "Disponível após confirmação"),
            PublicHomeCard("preferences", "Preferências", "Disponíveis após confirmação"),
            PublicHomeCard("support", "Suporte e diagnóstico", "Disponível após confirmação")
        )
    )

    fun back(route: ProvisionalHomeRoute): ProvisionalHomeRoute =
        if (route == ProvisionalHomeRoute.SETTINGS) ProvisionalHomeRoute.PROFILE else ProvisionalHomeRoute.HOME

    /** Locked cards neither dispatch nor queue an action. */
    fun targetForCard(route: ProvisionalHomeRoute, cardId: String): ProvisionalHomeRoute? =
        pages.getValue(route).firstOrNull { it.id == cardId }?.destination

    /** Select only an installed, non-sensitive presentation; never permit a feature. */
    fun eligible(priorHome: Boolean, negotiated: Boolean, authorized: Boolean,
                 sameSession: Boolean, remainingMs: Long, policyReady: Boolean): Boolean =
        priorHome && negotiated && authorized && sameSession && remainingMs > 0L && policyReady
}

/** Called only at the host's verified-entry factory. A route cannot confer authorization. */
internal fun handoffProvisionalRoute(entry: CloudUiEntry, remoteConfirmed: Boolean,
                                     route: ProvisionalHomeRoute?): Boolean {
    if (!remoteConfirmed || route == null) return false
    // The new host contract pairs this OB with a verified module supporting
    // the route handoff; do not silently reopen Home if the contract is absent.
    check(entry is CloudUiNavigation) { "A interface verificada não aceita a rota da abertura" }
    entry.setInitialRoute(route)
    return true
}

/** Non-Home rendering is presentation readiness only. A revision's durable
 * health witness still requires the actual Home. */
internal class PresentationDrawWitness {
    @Volatile var presentationDrawn = false
        private set
    @Volatile var homeDrawn = false
        private set

    @Synchronized fun drawPresentation(): Boolean {
        if (presentationDrawn) return false
        presentationDrawn = true
        return true
    }

    @Synchronized fun drawHome(): Boolean {
        if (homeDrawn) return false
        homeDrawn = true
        presentationDrawn = true
        return true
    }
}
