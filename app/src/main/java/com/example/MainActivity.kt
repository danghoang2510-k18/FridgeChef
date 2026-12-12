package com.example

import android.os.Bundle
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
import kotlinx.coroutines.launch

/**
 * Single-activity host. All UI is Jetpack Compose ([BepApp]); this class only tracks who is signed in.
 */
class MainActivity : ComponentActivity() {

    private lateinit var credentialManager: CredentialManager

    /** Firebase uid, "demo_admin" for the demo account, or null when signed out. */
    private var activeUid by mutableStateOf<String?>(null)
    private var isDemoSession by mutableStateOf(false)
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
                    val newUid = user?.uid
                    if (newUid != null) {
                        isDemoSession = false
                        activeUid = newUid
                    } else if (!isDemoSession) {
                        activeUid = null
                    }
                }
            }
        }
    }

    private fun signInDemoAccount() {
        isDemoSession = true
        activeUid = DEMO_UID
        startupMessage = getString(R.string.login_demo_session_message)
    }

    private fun signOut() {
        AuthHelper.signOut(
            credentialManager = credentialManager,
            scope = lifecycleScope,
            onSignOutComplete = {
                // Firebase sign-out does not end a demo session, so clear it here as well.
                isDemoSession = false
                activeUid = null
            }
        )
    }

    private companion object {
        const val DEMO_UID = "demo_admin"
    }
}
