package com.example.ui

import android.app.Activity
import android.app.Application
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.components.BepIcon
import com.example.ui.navigation.AppNavigator
import com.example.ui.navigation.MainTab
import com.example.ui.navigation.Routes
import com.example.ui.screens.AiScanScreen
import com.example.ui.screens.AiSuggestionsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ConfirmIngredientsScreen
import com.example.ui.screens.CreateRecipeScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LiveCookingScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RecipeDetailScreen
import com.example.ui.screens.SavedScreen
import com.example.ui.theme.BepColors
import com.example.ui.viewmodel.BepViewModel
import com.example.ui.viewmodel.BepViewModelFactory
import kotlinx.coroutines.launch

/**
 * Root of the app. [uid] is the signed-in Firebase user (or the demo account); null shows the auth flow.
 */
@Composable
fun BepApp(
    uid: String?,
    activity: Activity,
    credentialManager: CredentialManager,
    onDemoSignIn: () -> Unit,
    onSignOut: () -> Unit,
    startupMessage: String?,
    onStartupMessageShown: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(startupMessage) {
        if (startupMessage != null) {
            showMessage(startupMessage)
            onStartupMessageShown()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = BepColors.Background
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
        ) {
            if (uid == null) {
                AuthFlow(activity, credentialManager, onDemoSignIn)
            } else {
                // One ViewModel per account, scoped to the Activity (same key as the old MainActivity).
                val app = LocalContext.current.applicationContext as Application
                val vm: BepViewModel = viewModel(key = "bep_vm_$uid", factory = BepViewModelFactory(app, uid))
                LaunchedEffect(vm) {
                    vm.toastEvent.collect { showMessage(it) }
                }
                // key(uid): a different account gets a fresh NavHost starting at Home.
                androidx.compose.runtime.key(uid) {
                    SignedInApp(vm, showMessage, onSignOut)
                }
            }
        }
    }
}

@Composable
private fun AuthFlow(activity: Activity, credentialManager: CredentialManager, onDemoSignIn: () -> Unit) {
    val navController = rememberNavController()
    NavHost(
        navController,
        startDestination = Routes.AUTH,
        enterTransition = { fadeIn() },
        exitTransition = { fadeOut() }
    ) {
        composable(Routes.AUTH) {
            AuthScreen(activity, credentialManager, onOpenAccountLogin = { navController.navigate(Routes.LOGIN) })
        }
        composable(Routes.LOGIN) {
            LoginScreen(onBack = { navController.popBackStack() }, onDemoSignIn = onDemoSignIn)
        }
    }
}

@Composable
private fun SignedInApp(vm: BepViewModel, showMessage: (String) -> Unit, onSignOut: () -> Unit) {
    val navController = rememberNavController()
    val navigator = remember(navController, vm) { AppNavigator(navController, vm, showMessage, onSignOut) }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val currentTab = MainTab.entries.firstOrNull { tab ->
        currentRoute == tab.route || (tab == MainTab.EXPLORE && currentRoute == Routes.EXPLORE_PATTERN)
    }

    Column(Modifier.fillMaxSize()) {
        NavHost(
            navController,
            startDestination = MainTab.HOME.route,
            enterTransition = { fadeIn() },
            exitTransition = { fadeOut() },
            modifier = Modifier.weight(1f)
        ) {
            composable(MainTab.HOME.route) { HomeScreen(navigator) }
            composable(
                Routes.EXPLORE_PATTERN,
                arguments = listOf(navArgument(Routes.EXPLORE_ARG_COMMUNITY) {
                    type = NavType.BoolType
                    defaultValue = false
                })
            ) { entry ->
                ExploreScreen(navigator, openCommunity = entry.arguments?.getBoolean(Routes.EXPLORE_ARG_COMMUNITY) ?: false)
            }
            composable(MainTab.AI_SCAN.route) { AiScanScreen(navigator) }
            composable(MainTab.SAVED.route) { SavedScreen(navigator) }
            composable(MainTab.PROFILE.route) { ProfileScreen(navigator) }
            composable(Routes.CONFIRM) { ConfirmIngredientsScreen(navigator) }
            composable(Routes.SUGGESTIONS) { AiSuggestionsScreen(navigator) }
            composable(Routes.DETAIL) { RecipeDetailScreen(navigator) }
            composable(Routes.LIVE_COOKING) { LiveCookingScreen(navigator) }
            composable(Routes.CREATE_RECIPE) { CreateRecipeScreen(navigator) }
            composable(Routes.NOTIFICATIONS) { NotificationsScreen(navigator) }
        }
        // Bottom bar only on root tabs, as before.
        if (currentTab != null) {
            BottomBar(currentTab) { navigator.switchTab(it) }
        }
    }
}

@Composable
private fun BottomBar(current: MainTab, onSelect: (MainTab) -> Unit) {
    Surface(color = Color.White, shadowElevation = 12.dp) {
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(72.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MainTab.entries.forEach { tab ->
                if (tab == MainTab.AI_SCAN) {
                    AiCenterButton(selected = current == tab, onClick = { onSelect(tab) }, modifier = Modifier.weight(1f))
                } else {
                    BottomItem(tab, current == tab, { onSelect(tab) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun BottomItem(tab: MainTab, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val color = if (selected) BepColors.Primary else BepColors.TextSecondary
    Column(
        modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BepIcon(tab.icon, null, Modifier.size(24.dp), tint = color)
        Spacer(Modifier.height(2.dp))
        Text(
            stringResource(tab.label),
            color = color,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
private fun AiCenterButton(selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick
        ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .offset(y = (-14).dp)
                .size(56.dp)
                .shadow(8.dp, CircleShape)
                .clip(CircleShape)
                .background(if (selected) BepColors.Primary else BepColors.PrimaryContainer),
            contentAlignment = Alignment.Center
        ) {
            BepIcon(MainTab.AI_SCAN.icon, stringResource(MainTab.AI_SCAN.label), Modifier.size(28.dp), tint = Color.White)
        }
        Text(
            stringResource(MainTab.AI_SCAN.label),
            color = BepColors.Primary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.offset(y = (-10).dp)
        )
    }
}
