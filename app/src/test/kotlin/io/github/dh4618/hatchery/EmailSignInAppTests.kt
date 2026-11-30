package io.github.dh4618.hatchery

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import io.github.dh4618.hatchery.model.AppModel
import io.github.dh4618.hatchery.model.LocalStore
import io.github.dh4618.hatchery.sync.AccountUser
import io.github.dh4618.hatchery.sync.Accounts
import io.github.dh4618.hatchery.ui.Strings
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Signing in with an email address, as far as it can be checked without an account service:
 *  how each of Firebase's answers is put into words, who is asked for a password to delete
 *  their account, and that a reset link is never sent nowhere. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class EmailSignInAppTests {
    @Test
    fun firebasesAnswersBecomeWords() {
        val cases = mapOf(
            FirebaseAuthInvalidCredentialsException("ERROR_INVALID_EMAIL", "bad") to "email.invalid",
            FirebaseAuthInvalidCredentialsException("ERROR_WRONG_PASSWORD", "bad") to "email.badCredentials",
            FirebaseAuthInvalidCredentialsException("ERROR_INVALID_CREDENTIAL", "bad") to "email.badCredentials",
            FirebaseAuthInvalidUserException("ERROR_USER_NOT_FOUND", "bad") to "email.badCredentials",
            FirebaseAuthUserCollisionException("ERROR_EMAIL_ALREADY_IN_USE", "taken") to "email.inUse",
            FirebaseAuthWeakPasswordException("ERROR_WEAK_PASSWORD", "weak", "short") to "email.tooShort",
            FirebaseTooManyRequestsException("slow down") to "email.tooManyTries",
            FirebaseNetworkException("offline") to "email.network",
        )
        for ((e, key) in cases) {
            assertEquals(key, Accounts.emailProblemKey(e), e.toString())
            assertTrue(key in Strings.en && key in Strings.zhCN, "$key is said in both languages")
        }
        assertNull(Accounts.emailProblemKey(FirebaseAuthException("ERROR_SOMETHING_ELSE", "x")), "anything else is reported as it comes")
        assertNull(Accounts.emailProblemKey(IllegalStateException("x")))
    }

    @Test
    fun onlyAnEmailOnlyAccountIsAskedForItsPasswordToDelete() {
        assertTrue(Accounts.needsPasswordToDelete(AccountUser("u", "a@b.co", listOf("password"))))
        assertFalse(Accounts.needsPasswordToDelete(AccountUser("u", "a@b.co", listOf("password", "google.com"))), "Google confirms who it is")
        assertFalse(Accounts.needsPasswordToDelete(AccountUser("u", "a@b.co", listOf("apple.com"))))
    }

    @Test
    fun aResetLinkNeedsAnAddressToGoTo() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val model = AppModel(app, LocalStore(null), accounts = null)
        model.resetPassword("not an address")
        assertEquals(model.lang.t("email.resetNeedsEmail"), model.accountError)
        assertNull(model.accountNotice)
    }
}
