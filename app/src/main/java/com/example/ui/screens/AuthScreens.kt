package com.example.ui.screens

import android.app.Activity
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.ui.components.BepIcon
import com.example.ui.components.BepTopBar
import com.example.ui.components.PrimaryButton
import com.example.ui.components.ScreenPadding
import com.example.ui.components.SecondaryButton
import com.example.ui.theme.BepColors
import com.example.util.AuthHelper
import com.facebook.CallbackManager
import com.facebook.FacebookCallback
import com.facebook.FacebookException
import com.facebook.login.LoginManager
import com.facebook.login.LoginResult

private val FacebookBlue = Color(0xFF1877F2)

@Composable
fun AuthScreen(
    activity: Activity,
    credentialManager: CredentialManager,
    onOpenAccountLogin: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var fbLoading by remember { mutableStateOf(false) }

    // Facebook Login: LoginManager opens the Facebook app / Custom Tab and reports back through
    // callbackManager; the access token is then exchanged for a Firebase session in AuthHelper.
    val callbackManager = remember { CallbackManager.Factory.create() }
    val fbLauncher = rememberLauncherForActivityResult(
        LoginManager.getInstance().createLogInActivityResultContract(callbackManager, null)
    ) { /* handled by the FacebookCallback below */ }
    DisposableEffect(callbackManager) {
        val loginManager = LoginManager.getInstance()
        loginManager.registerCallback(callbackManager, object : FacebookCallback<LoginResult> {
            override fun onSuccess(result: LoginResult) {
                AuthHelper.signInWithFacebookToken(
                    context = activity,
                    token = result.accessToken,
                    scope = scope,
                    onAuthSuccess = { fbLoading = false },
                    onAuthError = { msg ->
                        fbLoading = false
                        error = msg
                    }
                )
            }

            override fun onCancel() {
                fbLoading = false
            }

            override fun onError(exception: FacebookException) {
                Log.e("AuthScreen", "Facebook login failed", exception)
                fbLoading = false
                error = exception.localizedMessage ?: activity.getString(R.string.auth_facebook_failed)
            }
        })
        onDispose { loginManager.unregisterCallback(callbackManager) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(BepColors.BackgroundWarm, BepColors.Background)))
            .verticalScroll(rememberScrollState())
            .padding(ScreenPadding),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(24.dp))
        Image(
            painterResource(R.drawable.bepai_icon_1795795940102),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(96.dp)
                .clip(RoundedCornerShape(28.dp))
        )
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.auth_title), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.auth_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = BepColors.TextSecondary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        Image(
            painterResource(R.drawable.img_mam_com_ca_kho),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(24.dp))
        )
        Spacer(Modifier.height(20.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            BenefitRow(R.drawable.ic_camera_ai, stringResource(R.string.auth_benefit_1))
            BenefitRow(R.drawable.ic_bookmark, stringResource(R.string.auth_benefit_2))
            BenefitRow(R.drawable.ic_timer, stringResource(R.string.auth_benefit_3))
        }
        Spacer(Modifier.height(24.dp))
        PrimaryButton(
            text = stringResource(R.string.auth_google_cta),
            loading = loading,
            enabled = !fbLoading,
            onClick = {
                loading = true
                error = null
                AuthHelper.onGoogleSignInClicked(
                    activity = activity,
                    credentialManager = credentialManager,
                    scope = scope,
                    onAuthSuccess = { loading = false },
                    onAuthError = { msg ->
                        loading = false
                        error = msg
                    },
                    onAuthCancelled = { loading = false }
                )
            },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        PrimaryButton(
            text = stringResource(R.string.auth_facebook_cta),
            loading = fbLoading,
            enabled = !loading,
            icon = R.drawable.ic_facebook,
            container = FacebookBlue,
            onClick = {
                error = null
                if (!AuthHelper.isFacebookConfigured(activity)) {
                    error = activity.getString(R.string.auth_facebook_not_configured)
                } else {
                    fbLoading = true
                    fbLauncher.launch(AuthHelper.FACEBOOK_PERMISSIONS)
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        SecondaryButton(
            text = stringResource(R.string.auth_account_cta),
            icon = R.drawable.ic_lock_open,
            onClick = onOpenAccountLogin,
            modifier = Modifier.fillMaxWidth()
        )
        error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = BepColors.Error, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun BenefitRow(icon: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(BepColors.PrimaryFixed),
            contentAlignment = Alignment.Center
        ) {
            BepIcon(icon, null, Modifier.size(18.dp), tint = BepColors.Primary)
        }
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

private const val DEMO_USERNAME = "admin"
private const val DEMO_PASSWORD = "admin"

@Composable
fun LoginScreen(onBack: () -> Unit, onDemoSignIn: () -> Unit) {
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var errorRes by remember { mutableStateOf<Int?>(null) }

    fun submit() {
        val user = username.trim()
        errorRes = when {
            user.isEmpty() || password.isEmpty() -> R.string.login_empty_fields
            user == DEMO_USERNAME && password == DEMO_PASSWORD -> {
                onDemoSignIn()
                null
            }
            else -> R.string.login_invalid_credentials
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(BepColors.Background)
            .imePadding()
            .verticalScroll(rememberScrollState())
    ) {
        BepTopBar(title = "", onBack = onBack)
        Column(Modifier.padding(ScreenPadding)) {
            Text(stringResource(R.string.login_title), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.login_subtitle), color = BepColors.TextSecondary)
            Spacer(Modifier.height(24.dp))
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text(stringResource(R.string.login_username_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(R.string.login_password_label)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            errorRes?.let {
                Spacer(Modifier.height(10.dp))
                Text(stringResource(it), color = BepColors.Error, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(20.dp))
            PrimaryButton(stringResource(R.string.login_submit), onClick = { submit() }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.login_demo_hint),
                style = MaterialTheme.typography.bodySmall,
                color = BepColors.TextSecondary
            )
        }
    }
}

/** Unwraps the hosting Activity from a Compose context (needed by Credential Manager). */
fun android.content.Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is android.content.ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@Composable
fun rememberActivity(): Activity? {
    val context = LocalContext.current
    return remember(context) { context.findActivity() }
}
