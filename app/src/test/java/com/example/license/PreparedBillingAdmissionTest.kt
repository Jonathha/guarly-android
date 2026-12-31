package com.example.license

import org.junit.Assert.*
import org.junit.Test

class PreparedBillingAdmissionTest {
    private val scope=PreparedBillingAdmission.Scope("key-game",3,"request",1)
    @Test fun exactScopeOneUse() {
        val cache=PreparedBillingAdmission<String>()
        cache.store(scope,"uncharged permit") { true }
        assertEquals("uncharged permit",cache.take(scope))
        assertNull(cache.take(scope))
    }
    @Test fun expiredChangedOrCancelledNeverConsumed() {
        val cache=PreparedBillingAdmission<String>()
        cache.store(scope,"permit") { false };assertNull(cache.take(scope))
        for(wrong in listOf(scope.copy(slot="other"),scope.copy(revision=4),scope.copy(requestId="other"),scope.copy(generation=2))) {
            cache.store(scope,"permit") { true };assertNull(cache.take(wrong))
        }
        cache.store(scope,"permit") { true };cache.clear();assertNull(cache.take(scope))
    }
}
