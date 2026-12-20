package com.example.util

import android.app.Activity
import android.content.Context
import android.util.Log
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
                    Firebase.auth.signInWithCredential(
                        GoogleAuthProvider.getCredential(token, null)
                    ).await()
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
     */
    fun signInWithFacebookToken(
        context: Context,
        token: AccessToken,
        scope: CoroutineScope,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit
    ) {
        scope.launch {
            try {
                Firebase.auth.signInWithCredential(
                    FacebookAuthProvider.getCredential(token.token)
                ).await()
                onAuthSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseAuthUserCollisionException) {
                Log.w(TAG, "Facebook account email already linked to another provider", e)
                LoginManager.getInstance().logOut()
                onAuthError(context.getString(R.string.auth_facebook_collision))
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
