package io.github.dh4618.hatchery.sync

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import kotlinx.coroutines.tasks.await

/** Who is signed in, as plain values the rest of the app can hold. */
data class AccountUser(
    val uid: String,
    /** What to call the account on screen: its email, else its name. */
    val name: String,
    /** "apple.com", "google.com". */
    val providers: List<String>,
)

class AccountException(message: String) : Exception(message)

/** Signing in, out, and deleting the account — Firebase Auth, with Google, Apple and an email
 *  address and password as the ways in, the same accounts the iOS app signs in to. Nothing here holds the person's
 *  password: Google and Apple check who they are, and Firebase only ever sees a token saying
 *  so.
 *
 *  The app only has accounts when it was built with its Firebase settings file,
 *  google-services.json. Without one, `start` returns null and the app is the same app,
 *  keeping everything on the phone. */
class Accounts private constructor(private val context: Context) {
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()

    /** Hears who is signed in now, and every change after: signing in, signing out, a
     *  relaunch restoring the session. */
    fun listen(changed: (AccountUser?) -> Unit) {
        auth.addAuthStateListener { a -> changed(a.currentUser?.let(::describe)) }
    }

    // ---- Google ----

    /** The web client id the Firebase settings file carries, which Google's sign-in needs to
     *  hand back a token Firebase accepts. Absent when the project has no Google sign-in. */
    private val googleClientId: String?
        get() {
            @Suppress("DiscouragedApi")
            val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
            return if (id == 0) null else context.getString(id)
        }

    val googleReady: Boolean get() = googleClientId != null

    suspend fun signInWithGoogle(activity: Activity) {
        auth.signInWithCredential(googleCredential(activity)).await()
    }

    private suspend fun googleCredential(activity: Activity): AuthCredential {
        val clientId = googleClientId ?: throw AccountException("Google sign-in isn't set up in this build.")
        val option = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(clientId)
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = CredentialManager.create(activity).getCredential(activity, request).credential
        if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            return GoogleAuthProvider.getCredential(GoogleIdTokenCredential.createFrom(credential.data).idToken, null)
        }
        throw AccountException("The sign-in didn't come back with what it needed.")
    }

    // ---- Apple ----

    private fun appleProvider(): OAuthProvider =
        OAuthProvider.newBuilder("apple.com").setScopes(listOf("email", "name")).build()

    /** Sign in with Apple, in a browser tab Firebase opens: Apple has no sign-in of its own on
     *  Android. Needs the Apple provider turned on in the Firebase project (see the README). */
    suspend fun signInWithApple(activity: Activity) {
        val pending = auth.pendingAuthResult
        if (pending != null) pending.await() else auth.startActivityForSignInWithProvider(activity, appleProvider()).await()
    }

    // ---- email and password ----

    suspend fun signInWithEmail(email: String, password: String) {
        auth.signInWithEmailAndPassword(email, password).await()
    }

    /** A new account, signed in to at once. Firebase then emails a link to confirm the address
     *  is theirs: an address nobody has confirmed can be taken over by a Google sign-in for it,
     *  so the link is worth sending, but not worth failing the sign-up over. */
    suspend fun createAccount(email: String, password: String) {
        val made = auth.createUserWithEmailAndPassword(email, password).await()
        try {
            made.user?.sendEmailVerification()?.await()
        } catch (e: Exception) {
            // The account is made; the link can be sent again by resetting the password.
        }
    }

    /** Firebase emails a link to a page of its own where a new password is chosen. */
    suspend fun sendPasswordReset(email: String) {
        auth.sendPasswordResetEmail(email).await()
    }

    // ---- out, and gone ----

    suspend fun signOut(context: Context) {
        auth.signOut()
        try {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
            // Forgetting which Google account was chosen is a courtesy; signing out has worked.
        }
    }

    /** Deletes the account and everything in it. The person signs in once more first: an
     *  account can only be deleted soon after signing in. An account with only an email and a
     *  password does that with `password`, which the screen asks for. `deleteData` runs in
     *  between, while the account can still reach its own records.
     *
     *  Returns true when the account used Sign in with Apple, which stays connected at Apple:
     *  unlike the iOS app, this one cannot revoke it, so the person is told where to remove
     *  it themselves. */
    suspend fun deleteAccount(activity: Activity, password: String?, deleteData: suspend () -> Unit): Boolean {
        val user = auth.currentUser ?: return false
        val providers = user.providerData.map { it.providerId }
        val email = user.email
        if ("apple.com" in providers) {
            user.startActivityForReauthenticateWithProvider(activity, appleProvider()).await()
        } else if ("google.com" in providers) {
            user.reauthenticate(googleCredential(activity)).await()
        } else if ("password" in providers && password != null && email != null) {
            user.reauthenticate(EmailAuthProvider.getCredential(email, password)).await()
        }
        deleteData()
        auth.currentUser?.delete()?.await()
        signOut(activity)
        return "apple.com" in providers
    }

    companion object {
        /** Null when this build has no Firebase settings. */
        fun start(context: Context): Accounts? {
            val app = FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(context)
            if (app != null) keepWholeAccountOnPhone()
            return if (app == null) null else Accounts(context.applicationContext)
        }

        /** Keep the whole account in Firestore's copy on the phone, never trimmed to make
         *  room: the app reads it from there and asks the server only for what changed (see
         *  CloudStore). Settings can only be set before Firestore is first used, so once. */
        private var cacheSet = false

        private fun keepWholeAccountOnPhone() {
            if (cacheSet) return
            cacheSet = true
            try {
                FirebaseFirestore.getInstance().firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(
                        PersistentCacheSettings.newBuilder().setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED).build(),
                    )
                    .build()
            } catch (_: IllegalStateException) {
                // Firestore was already in use: it keeps the settings it started with.
            }
        }

        fun describe(user: FirebaseUser): AccountUser {
            val name = user.email ?: user.providerData.firstNotNullOfOrNull { it.email } ?: user.displayName ?: ""
            return AccountUser(user.uid, name, user.providerData.map { it.providerId }.filter { it != "firebase" })
        }

        /** The phone has no Google account to offer: something to say plainly, not as an
         *  error code. */
        fun isNoGoogleAccount(e: Exception): Boolean = e is NoCredentialException

        /** What went wrong with an email sign-in, as the key of the words for it; null for
         *  anything else, which is reported as it comes. */
        fun emailProblemKey(e: Exception): String? = when (e) {
            is FirebaseTooManyRequestsException -> "email.tooManyTries"
            is FirebaseNetworkException -> "email.network"
            is FirebaseAuthWeakPasswordException -> "email.tooShort"
            is FirebaseAuthUserCollisionException -> "email.inUse"
            is FirebaseAuthException -> when (e.errorCode) {
                "ERROR_INVALID_EMAIL" -> "email.invalid"
                "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND", "ERROR_INVALID_CREDENTIAL", "ERROR_INVALID_LOGIN_CREDENTIALS" -> "email.badCredentials"
                else -> null
            }
            else -> null
        }

        /** Only an email and a password: deleting the account asks for the password, as
         *  there is no Google or Apple sheet to confirm who it is. */
        fun needsPasswordToDelete(user: AccountUser): Boolean =
            "password" in user.providers && "google.com" !in user.providers && "apple.com" !in user.providers

        /** The person closed the sign-in sheet: not something to report as a failure. */
        fun isCancellation(e: Exception): Boolean =
            e is GetCredentialCancellationException ||
                (e is FirebaseAuthException && e.errorCode == "ERROR_WEB_CONTEXT_CANCELED")
    }
}
