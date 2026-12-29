package com.example.ui.zayon

/** Pending user changes are independent fields, not an entire stale profile.
 * FIRST_BOOST is never uploaded; the Worker derives it from confirmed game starts. */
internal data class GuarlyIdentityPatch(
    val color: IdentityColor? = null,
    val avatar: IdentityAvatar? = null,
    val frame: IdentityFrame? = null,
    val medal: IdentityMedal? = null,
    val touchDone: Boolean = false,
    val displayName: String? = null
) {
    val empty: Boolean get() = this == GuarlyIdentityPatch()
    val explicitIdentity: Boolean get() = color != null && avatar != null && frame != null

    fun save(before: GuarlyIdentityProgress, draft: GuarlyIdentityStyle, baseline: GuarlyIdentityStyle = before.style) =
        if (IdentityMedal.IDENTITY_CREATED !in before.unlocked || explicitIdentity)
            // First explicit save (including default choices) creates identity.
            copy(color = draft.color, avatar = draft.avatar, frame = draft.frame)
        else copy(
            color = if (draft.color != baseline.color) draft.color else color,
            avatar = if (draft.avatar != baseline.avatar) draft.avatar else avatar,
            frame = if (draft.frame != baseline.frame) draft.frame else frame
        )

    fun overlay(canonical: GuarlyIdentityProgress): GuarlyIdentityProgress {
        var result = canonical.copy(style = canonical.style.copy(
            color = color ?: canonical.style.color,
            avatar = avatar ?: canonical.style.avatar,
            frame = frame ?: canonical.style.frame
        ))
        if (touchDone) result = result.award(IdentityMedal.TOUCH_TEST)
        if (explicitIdentity) result = result.award(IdentityMedal.IDENTITY_CREATED)
        return medal?.let(result::selectMedal) ?: result
    }

    /** Remove only edits acknowledged by this request; newer edits must survive. */
    fun acknowledge(sent: GuarlyIdentityPatch): GuarlyIdentityPatch = copy(
        color = color.takeUnless { it == sent.color },
        avatar = avatar.takeUnless { it == sent.avatar },
        frame = frame.takeUnless { it == sent.frame },
        medal = medal.takeUnless { it == sent.medal },
        touchDone = touchDone && !sent.touchDone,
        displayName = displayName.takeUnless { it == sent.displayName }
    )
}
