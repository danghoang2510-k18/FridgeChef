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

    /** Firebase uid (Google or verified email account), or null when signed out. */
    private var activeUid by mutableStateOf<String?>(null)
    private var pendingPostId by mutableStateOf<String?>(null)
    private var startupMessage by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check before UI, ViewModels, or any Firebase call
        configureAppCheck(this, intent)

        Firebase.auth.setLanguageCode("vi")
        enableEdgeToEdge()
        credentialManager = CredentialManager.create(this)

        pendingPostId = intent.getStringExtra("open_post")
        setContent {
            BepTheme {
                BepApp(
                    uid = activeUid,
                    pendingPostId = pendingPostId,
                    onPostOpened = { pendingPostId = null },
                    activity = this,
                    credentialManager = credentialManager,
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
                    if (user != null) com.example.util.CookingTimer.restore(this@MainActivity)
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingPostId = intent.getStringExtra("open_post")
    }

    private fun signOut() {
        pendingPostId = null
        activeUid?.let { com.example.util.CookingTimer.cancelUser(this, it) }
        com.example.util.AppNotifications.cancel(this)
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
