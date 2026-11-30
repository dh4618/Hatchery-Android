package io.github.dh4618.hatchery.core

// Signing in with an email address and a password: whether what has been typed is fit to
// send. The account service checks it again and has the last word; this is what lets the
// buttons say so before anything is sent. The same rules as the iOS app's EmailSignIn.

object EmailSignIn {
    /** The shortest password the account service takes. */
    const val MIN_PASSWORD = 6

    enum class Problem { NOT_AN_EMAIL, NO_PASSWORD, SHORT_PASSWORD }

    /** As it is sent: without the spaces a keyboard or a paste leaves round it. */
    fun normalized(email: String): String = email.trim()

    /** One @, something before it, and a domain with a dot inside it — enough to catch a
     *  slip, without turning away an address that is real. */
    fun looksLikeEmail(email: String): Boolean {
        val e = normalized(email)
        if (e.any { it.isWhitespace() }) return false
        val at = e.indexOf('@')
        if (at <= 0 || at != e.lastIndexOf('@')) return false
        val domain = e.substring(at + 1)
        val dot = domain.indexOf('.')
        return dot > 0 && !domain.endsWith(".")
    }

    /** What stops the form being sent, or null. Signing in only needs a password; making an
     *  account needs one long enough to be accepted. */
    fun problem(email: String, password: String, creating: Boolean): Problem? = when {
        !looksLikeEmail(email) -> Problem.NOT_AN_EMAIL
        password.isEmpty() -> Problem.NO_PASSWORD
        creating && password.length < MIN_PASSWORD -> Problem.SHORT_PASSWORD
        else -> null
    }
}
