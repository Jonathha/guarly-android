package com.example.ui.zayon

import com.example.guarly.cloud.resources.R
import java.util.Locale

/** JVM fixtures use the actual default strings without invoking Android Context. */
internal fun portugueseProfileStrings() = GuarlyProfileStrings(Locale.forLanguageTag("pt-BR")) { id ->
    when (id) {
        R.string.profile_my_account -> "Minha conta"
        R.string.profile_title -> "Meu perfil"
        R.string.profile_model_unknown -> "Modelo indisponível"
        R.string.profile_plan_no_expiry -> "Sem vencimento do plano"
        R.string.profile_plan_until -> "Plano até %1\$s"
        R.string.profile_plan_ended -> "Plano %1\$s encerrado"
        R.string.profile_trial -> "Acesso de teste"
        R.string.profile_usage -> "Por consumo"
        R.string.profile_license_unavailable -> "Dados da licença indisponíveis"
        R.string.profile_account_id -> "ID da conta"
        R.string.profile_device_id -> "ID do aparelho"
        R.string.profile_active -> "Acesso ativo"
        R.string.profile_checking -> "Verificando acesso"
        R.string.profile_unlimited_balance -> "∞ Ilimitado"
        R.string.profile_tokens -> "%1\$d tokens"
        R.string.profile_tokens_start -> "%1\$d tokens por início"
        R.string.profile_known_connection -> "Conexão conhecida"
        R.string.profile_no_connection -> "Sem conexão confirmada"
        R.string.profile_known_authorization -> "Autorização conhecida"
        R.string.profile_no_authorization -> "Sem autorização confirmada"
        R.string.profile_authorize_shizuku -> "Autorizar Shizuku"
        R.string.profile_open_shizuku -> "Abrir Shizuku"
        R.string.profile_plan_infinite -> "Infinito"
        R.string.profile_plan_credits -> "Créditos"
        R.string.profile_connected -> "Conectado"
        R.string.profile_no_permission -> "Sem autorização"
        R.string.profile_disconnected -> "Desconectado"
        R.string.profile_unavailable -> "Indisponível"
        R.string.profile_cyan -> "Ciano"
        R.string.profile_lavender -> "Lavanda"
        R.string.profile_green -> "Verde"
        R.string.profile_amber -> "Âmbar"
        R.string.profile_silver -> "Prata"
        R.string.profile_orbit -> "Órbita"
        R.string.profile_vertex -> "Vértice"
        R.string.profile_minimal -> "Minimal"
        R.string.profile_boost_title -> "Primeiro impulso"
        R.string.profile_touch_title -> "Na medida"
        R.string.profile_territory_title -> "Meu território"
        R.string.profile_boost_subtitle -> "Primeiro Game Space"
        R.string.profile_touch_subtitle -> "Teste de toque"
        R.string.profile_territory_subtitle -> "Identidade criada"
        R.string.profile_boost_desc -> "Abra um jogo pelo Game Space com a abertura confirmada."
        R.string.profile_touch_desc -> "Conclua um teste de toque no Game Lab."
        R.string.profile_territory_desc -> "Salve sua personalização de identidade."
        else -> error("Missing profile string for test: $id")
    }
}
