package com.lifora.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PkceTest {
    @Test fun `challenge matches the RFC 7636 example`() {
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", Pkce.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
    }
    @Test fun `verifiers are long, url safe and different each time`() {
        val a = Pkce.newVerifier(); val b = Pkce.newVerifier()
        assertEquals(43, a.length); assertNotEquals(a, b)
        assert(a.all { it.isLetterOrDigit() || it == '-' || it == '_' })
    }
}
