package io.github.dh4618.hatchery.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EmailSignInTests {
    @Test
    fun anAddressIsCheckedForSlipsNotForPerfection() {
        for (ok in listOf("a@b.co", "  danni@example.com ", "first.last+tag@mail.example.org", "x@sub.domain.uk")) {
            assertTrue(EmailSignIn.looksLikeEmail(ok), ok)
        }
        for (bad in listOf("", "   ", "example.com", "@example.com", "a@", "a@b", "a@.com", "a@b.", "a@@b.com", "a b@c.com", "a@b@c.com")) {
            assertFalse(EmailSignIn.looksLikeEmail(bad), bad)
        }
        assertEquals("danni@example.com", EmailSignIn.normalized("  danni@example.com\n"))
    }

    @Test
    fun signingInNeedsAPasswordAndMakingAnAccountNeedsALongEnoughOne() {
        assertEquals(EmailSignIn.Problem.NOT_AN_EMAIL, EmailSignIn.problem("nope", "secret1", creating = false))
        assertEquals(EmailSignIn.Problem.NO_PASSWORD, EmailSignIn.problem("a@b.co", "", creating = false))
        assertNull(EmailSignIn.problem("a@b.co", "abc", creating = false), "an old short password still signs in")
        assertEquals(EmailSignIn.Problem.SHORT_PASSWORD, EmailSignIn.problem("a@b.co", "abc", creating = true))
        assertNull(EmailSignIn.problem("a@b.co", "a".repeat(EmailSignIn.MIN_PASSWORD), creating = true))
    }
}
