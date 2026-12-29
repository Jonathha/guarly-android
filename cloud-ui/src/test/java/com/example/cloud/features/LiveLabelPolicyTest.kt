package com.example.cloud.features

import org.junit.Assert.assertEquals
import org.junit.Test

class LiveLabelPolicyTest {
    @Test fun localeAndDefaultFallback() {
        val labels = mapOf("home.title" to mapOf("pt" to "Novo", "en" to "New", "default" to "Default"))
        assertEquals("Novo", LiveLabelPolicy.resolve(labels,"home.title","pt","Original",32))
        assertEquals("New", LiveLabelPolicy.resolve(labels,"home.title","en","Original",32))
        assertEquals("Default", LiveLabelPolicy.resolve(labels,"home.title","es","Original",32))
        assertEquals("Original", LiveLabelPolicy.resolve(labels,"unknown.key","pt","Original",32))
        assertEquals("Original", LiveLabelPolicy.resolve(emptyMap(),"home.title","pt","Original",32))
        assertEquals("Original", LiveLabelPolicy.resolve(mapOf("home.title" to mapOf("en" to "New")),"home.title","pt","Original",32))
    }

    @Test fun longOrMalformedTextPreservesOriginal() {
        for (bad in listOf("x".repeat(120), "", " ", "new\nline", "bad\u0000")) {
            assertEquals("Original", LiveLabelPolicy.resolve(
                mapOf("nav.home" to mapOf("pt" to bad)), "nav.home", "pt", "Original", 14))
        }
    }
}
