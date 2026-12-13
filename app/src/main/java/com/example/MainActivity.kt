package com.example

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.ui.BepApp
import com.example.ui.theme.BepTheme
import com.example.util.AuthHelper
import com.example.util.configureAppCheck
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Single-activity host. All UI is Jetpack Compose ([BepApp]); this class only tracks who is signed in.
 */
class MainActivity : ComponentActivity() {

    private lateinit var credentialManager: CredentialManager

    /** Firebase uid (Google or anonymous demo account), or null when signed out. */
    private var activeUid by mutableStateOf<String?>(null)
    private var startupMessage by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check before UI, ViewModels, or any Firebase call
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        credentialManager = CredentialManager.create(this)

        setContent {
            BepTheme {
                BepApp(
                    uid = activeUid,
                    activity = this,
                    credentialManager = credentialManager,
                    onDemoSignIn = ::signInDemoAccount,
                    onSignOut = ::signOut,
                    startupMessage = startupMessage,
                    onStartupMessageShown = { startupMessage = null }
                )
            }
        }

        // Silent auto sign-in attempt on cold start; the result arrives through authStateFlow.
        AuthHelper.attemptAutoSignIn(
            context = this,
            credentialManager = credentialManager,
            scope = lifecycleScope,
            onAuthSuccess = {},
            onUnauthenticated = {}
        )

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                AuthHelper.authStateFlow().collect { user ->
                    activeUid = user?.uid
                }
            }
        }
    }

    /**
     * Demo account (admin/admin) signs in with Firebase Anonymous Auth so it gets a real uid
     * and can read/write Firestore like a normal user. Requires the Anonymous provider to be
     * enabled in Firebase Console > Authentication > Sign-in method.
     */
    private fun signInDemoAccount() {
        lifecycleScope.launch {
            try {
                Firebase.auth.signInAnonymously().await()
                // activeUid is updated by authStateFlow.
                startupMessage = getString(R.string.login_demo_session_message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Anonymous (demo) sign-in failed", e)
                startupMessage = getString(R.string.login_demo_failed_message)
            }
        }
    }

    private fun signOut() {
        AuthHelper.signOut(
            credentialManager = credentialManager,
            scope = lifecycleScope,
            onSignOutComplete = {
                activeUid = null
            }
        )
    }

    private companion object {
        const val TAG = "MainActivity"
    }
}
