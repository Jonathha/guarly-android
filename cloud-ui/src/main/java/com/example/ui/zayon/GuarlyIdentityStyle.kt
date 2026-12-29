package com.example.ui.zayon

/** Visual identity belongs to the cloud module, not to the Android host or license. */
enum class IdentityColor(val argb: Int, val label: String) {
    CYAN(0xFF80DAEF.toInt(), "Ciano"),
    LAVENDER(0xFFBBA7F3.toInt(), "Lavanda"),
    GREEN(0xFF9AD9B4.toInt(), "Verde"),
    AMBER(0xFFE8BC83.toInt(), "Âmbar"),
    SILVER(0xFFE0E7EF.toInt(), "Prata")
}

enum class IdentityAvatar(val label: String, val glyph: String) {
    GUARLY("Guarly", "g"), ORBIT("Órbita", "orbit"), VERTEX("Vértice", "signalmark")
}

enum class IdentityFrame(val label: String, val glyph: String) {
    GUARLY("Guarly", "default"), ORBIT("Órbita", "circle"), MINIMAL("Minimal", "minimal")
}

enum class IdentityMedal(val title: String, val subtitle: String, val glyph: String, val description: String) {
    FIRST_BOOST("Primeiro impulso", "Primeiro Game Space", "spark", "Abra um jogo pelo Game Space com a abertura confirmada."),
    TOUCH_TEST("Na medida", "Teste de toque", "target", "Conclua um teste de toque no Game Lab."),
    IDENTITY_CREATED("Meu território", "Identidade criada", "flag", "Salve sua personalização de identidade.")
}

data class GuarlyIdentityStyle(
    val color: IdentityColor = IdentityColor.CYAN,
    val avatar: IdentityAvatar = IdentityAvatar.GUARLY,
    val frame: IdentityFrame = IdentityFrame.GUARLY,
    val medal: IdentityMedal? = null
) {
    val accent: Int get() = color.argb
}

data class GuarlyIdentityProgress(
    val style: GuarlyIdentityStyle = GuarlyIdentityStyle(),
    val unlocked: Set<IdentityMedal> = emptySet(),
    val displayName: String? = null,
    val nameKnown: Boolean = false
) {
    fun award(medal: IdentityMedal): GuarlyIdentityProgress {
        if (medal in unlocked) return this
        return copy(style = style.copy(medal = style.medal ?: medal), unlocked = unlocked + medal)
    }

    fun selectMedal(medal: IdentityMedal): GuarlyIdentityProgress =
        if (medal in unlocked) copy(style = style.copy(medal = medal)) else this

    /** The customization form never grants itself arbitrary achievements. */
    fun saveIdentity(draft: GuarlyIdentityStyle): GuarlyIdentityProgress =
        copy(style = style.copy(color = draft.color, avatar = draft.avatar, frame = draft.frame))
            .award(IdentityMedal.IDENTITY_CREATED)
}

/** Store only stable enum names so older/corrupted preferences cannot crash UI. */
internal object GuarlyIdentityCodec {
    fun decode(values: Map<String, *>): GuarlyIdentityProgress {
        val won = (values["unlocked"] as? Set<*>).orEmpty()
            .mapNotNull { decodeEnum<IdentityMedal>(it) }.toSet()
        val selected = decodeEnum<IdentityMedal>(values["medal"])
            ?.takeIf { it in won } ?: IdentityMedal.entries.firstOrNull { it in won }
        return GuarlyIdentityProgress(
            GuarlyIdentityStyle(
                decodeEnum<IdentityColor>(values["color"]) ?: IdentityColor.CYAN,
                decodeEnum<IdentityAvatar>(values["avatar"]) ?: IdentityAvatar.GUARLY,
                decodeEnum<IdentityFrame>(values["frame"]) ?: IdentityFrame.GUARLY,
                selected
            ), won,
            values["displayName"] as? String,
            values["nameKnown"] == true
        )
    }

    /** Carry forward explicit legacy palette choices where equivalent colors exist.
     * Legacy icons are replaced by the three new glyphs rather than relabeling them. */
    fun fromLegacy(values: Map<String, *>): GuarlyIdentityProgress {
        val color = when (values["palette"]) {
            0 -> IdentityColor.CYAN
            1 -> IdentityColor.LAVENDER
            2 -> IdentityColor.AMBER
            3 -> IdentityColor.LAVENDER // closest available hue to former pink
            else -> IdentityColor.CYAN
        }
        return GuarlyIdentityProgress(style = GuarlyIdentityStyle(color = color))
    }

    /** Conditional read is safe only when all canonical fields exist locally.
     * A migrated/partial/invalid cache must request the complete server profile. */
    fun completeCacheToken(values: Map<String, *>, revision: Long): String? {
        if (revision !in 0..9_007_199_254_740_991L || values["nameKnown"] != true) return null
        if (values["displayName"] != null && (values["displayName"] !is String ||
                (values["displayName"] as String).isBlank())) return null
        if (decodeEnum<IdentityColor>(values["color"]) == null ||
            decodeEnum<IdentityAvatar>(values["avatar"]) == null ||
            decodeEnum<IdentityFrame>(values["frame"]) == null) return null
        val raw = values["unlocked"] as? Set<*> ?: return null
        val medals = raw.mapNotNull { decodeEnum<IdentityMedal>(it) }.toSet()
        if (medals.size != raw.size) return null
        val selected = decodeEnum<IdentityMedal>(values["medal"])
        if (medals.isEmpty()) {
            if (values["medal"] != null) return null
        } else if (selected == null || selected !in medals) return null
        return (values["profileToken"] as? String)?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }
    }

    internal inline fun <reified T : Enum<T>> decodeEnum(value: Any?): T? =
        enumValues<T>().firstOrNull { it.name == value }
}
