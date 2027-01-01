package com.example.ui.zayon

/** Reject cached or asynchronous data from a non-current authorization/read scope. */
internal fun profileScopeMatches(confirmed: Boolean, candidateScope: Any?, currentScope: Any): Boolean =
    confirmed && candidateScope === currentScope

internal fun <T> profileForCurrentScope(confirmed: Boolean, candidateScope: Any?, currentScope: Any, value: T): T? =
    value.takeIf { profileScopeMatches(confirmed, candidateScope, currentScope) }
