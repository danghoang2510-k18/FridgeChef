package com.example.util

import android.app.Activity
import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.facebook.AccessToken
import com.facebook.login.LoginManager
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FacebookAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object AuthHelper {
    private const val TAG = "AuthHelper"

    /**
     * Facebook credential kept after a "same email, different provider" collision.
     * The user signs in once with the old method (Google or email/password), then
     * [linkPendingCredentialIfAny] attaches Facebook to that same account (same UID).
     * Kept in memory only: if the app is killed, the user just taps Facebook again.
     */
    private class PendingLink(val credential: AuthCredential, val email: String?)

    @Volatile
    private var pendingLink: PendingLink? = null

    fun hasPendingLink(): Boolean = pendingLink != null

    /**
     * Call right after a successful sign-in. Links the pending Facebook credential to the
     * current user, then shows the result as a Toast (the auth screen is usually gone by then).
     * Runs NonCancellable because signing in removes the auth screen and cancels its scope.
     */
    suspend fun linkPendingCredentialIfAny(context: Context) {
        val pending = pendingLink ?: return
        pendingLink = null
        val appContext = context.applicationContext
        withContext(NonCancellable) {
            val user = Firebase.auth.currentUser ?: return@withContext
            if (pending.email != null && !pending.email.equals(user.email, ignoreCase = true)) {
                Log.w(TAG, "Pending Facebook link skipped: signed-in email differs")
                toast(appContext, appContext.getString(R.string.auth_link_email_mismatch, pending.email))
                return@withContext
            }
            try {
                user.linkWithCredential(pending.credential).await()
                toast(appContext, appContext.getString(R.string.auth_link_facebook_success))
            } catch (e: Exception) {
                Log.e(TAG, "Linking Facebook to existing account failed", e)
                toast(appContext, appContext.getString(R.string.auth_link_facebook_failed))
            }
        }
    }

    private fun toast(context: Context, message: String) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    fun authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            trySend(auth.currentUser)
        }
        Firebase.auth.addAuthStateListener(listener)
        trySend(Firebase.auth.currentUser)
        awaitClose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onAuthSuccess: () -> Unit,
        onUnauthenticated: () -> Unit
    ) {
        if (Firebase.auth.currentUser != null) {
            onAuthSuccess()
            return
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onUnauthenticated()
            return
        }
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        scope.launch {
            try {
                val cred = credentialManager.getCredential(context, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    Firebase.auth.signInWithCredential(
                        GoogleAuthProvider.getCredential(token, null)
                    ).await()
                    onAuthSuccess()
                } else {
                    onUnauthenticated()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onUnauthenticated()
            }
        }
    }

    fun onGoogleSignInClicked(
        activity: Activity,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        onAuthCancelled: () -> Unit
    ) {
        val clientId = try {
            activity.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onAuthError("Thiếu cấu hình Google Sign-In (default_web_client_id).")
            return
        }
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        scope.launch {
            try {
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    // NonCancellable: signing in swaps out the auth screen (cancelling its scope),
                    // but a pending Facebook link must still run right after.
                    withContext(NonCancellable) {
                        Firebase.auth.signInWithCredential(
                            GoogleAuthProvider.getCredential(token, null)
                        ).await()
                        linkPendingCredentialIfAny(activity)
                    }
                    onAuthSuccess()
                } else {
                    onAuthError("Loại thông tin đăng nhập không hợp lệ.")
                }
            } catch (e: GetCredentialCancellationException) {
                // Google can report an account reauthentication failure as cancellation.
                // Surface that failure instead of silently treating it as a dismissed dialog.
                if (e.message.orEmpty().contains("reauth", ignoreCase = true)) {
                    Log.w(TAG, "Google account reauthentication failed", e)
                    onAuthError(activity.getString(R.string.auth_google_reauth_failed))
                } else {
                    Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
                    onAuthCancelled()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Google Sign-In failed", e)
                onAuthError(e.localizedMessage ?: "Đăng nhập Google thất bại. Vui lòng thử lại.")
            }
        }
    }

    /** Facebook permissions requested at login. "email" needs the Email permission enabled in the Meta app. */
    val FACEBOOK_PERMISSIONS = listOf("email", "public_profile")

    /** False while res/values/facebook_config.xml still holds the placeholder App ID. */
    fun isFacebookConfigured(context: Context): Boolean {
        val appId = context.getString(R.string.facebook_app_id)
        return appId.isNotBlank() && appId.all { it.isDigit() }
    }

    /**
     * Exchanges the Facebook access token (from LoginManager) for a Firebase session.
     * Needs the Facebook provider enabled in Firebase Console > Authentication > Sign-in method.
     *
     * If the Facebook email already belongs to an account made with Google or email/password,
     * Firebase throws [FirebaseAuthUserCollisionException]. The Facebook credential is then kept
     * and [onNeedsLink] is called with that email, so the UI can ask the user to sign in with
     * the old method once; Facebook gets linked right after (see [linkPendingCredentialIfAny]).
     */
    fun signInWithFacebookToken(
        context: Context,
        token: AccessToken,
        scope: CoroutineScope,
        onAuthSuccess: () -> Unit,
        onNeedsLink: (email: String?) -> Unit,
        onAuthError: (String) -> Unit
    ) {
        scope.launch {
            val credential = FacebookAuthProvider.getCredential(token.token)
            try {
                Firebase.auth.signInWithCredential(credential).await()
                onAuthSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseAuthUserCollisionException) {
                Log.w(TAG, "Facebook email already used by another provider, waiting to link", e)
                pendingLink = PendingLink(e.updatedCredential ?: credential, e.email)
                LoginManager.getInstance().logOut()
                onNeedsLink(e.email)
            } catch (e: Exception) {
                Log.e(TAG, "Firebase sign-in with Facebook failed", e)
                LoginManager.getInstance().logOut()
                onAuthError(e.localizedMessage ?: context.getString(R.string.auth_facebook_failed))
            }
        }
    }

    fun signOut(
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onBeforeSignOut: suspend () -> Unit = {},
        onSignOutComplete: () -> Unit = {}
    ) {
        scope.launch {
            withContext(NonCancellable) {
                try {
                    onBeforeSignOut()
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to clear credential state: ${e.message}")
                } finally {
                    // Clears the Facebook session too, so the next login can pick another account.
                    try {
                        LoginManager.getInstance().logOut()
                    } catch (e: Exception) {
                        Log.w(TAG, "Facebook logout failed: ${e.message}")
                    }
                    Firebase.auth.signOut()
                    onSignOutComplete()
                }
            }
        }
    }
}
