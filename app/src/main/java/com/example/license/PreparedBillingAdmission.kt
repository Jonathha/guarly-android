package com.example.license

import java.util.concurrent.atomic.AtomicReference

/** One uncharged preparation, bound to the exact user-selected target,
 * license scope, session revision and durable billing attempt. It does not
 * grant a launch or execute an action; the existing tap path owns dispatch. */
internal class PreparedBillingAdmission<T> {
    data class Scope(val slot: String,val revision: Long,val requestId: String,val generation: Long)
    private data class Entry<T>(val scope: Scope,val value: T,val unexpired: () -> Boolean)
    private val entry = AtomicReference<Entry<T>?>(null)
    fun store(scope: Scope,value: T,unexpired: () -> Boolean) { entry.set(Entry(scope,value,unexpired)) }
    fun take(scope: Scope): T? = entry.getAndSet(null)?.takeIf { it.scope == scope && it.unexpired() }?.value
    fun clear() { entry.set(null) }
}
