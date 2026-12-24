package com.example.ui

import android.app.Activity
import android.app.Application
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TextButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.example.ui.screens.SavedCooksnapsScreen
import com.example.ui.screens.SocialSettingsScreen
import com.example.ui.screens.AuthorCooksnapsScreen
import com.example.ui.screens.PostDiscussionScreen
import com.example.ui.screens.EmailLoginScreen
import com.example.ui.screens.VerifyEmailScreen
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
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
import com.example.ui.screens.CookingDoneScreen
import com.example.ui.screens.CooksnapComposer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.UiState
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LiveCookingScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RecipeDetailScreen
import com.example.ui.screens.SavedScreen
import com.example.ui.theme.BepColors
import com.example.ui.theme.BepTheme
import com.example.ui.viewmodel.BepViewModel
import com.example.ui.viewmodel.BepViewModelFactory
import kotlinx.coroutines.launch

/**
 * Root of the app. [uid] is the signed-in Firebase user (Google or email account); null shows the auth flow.
 */
@Composable
fun BepApp(
    uid: String?,
    pendingPostId: String?,
    onPostOpened: () -> Unit,
    activity: Activity,
    credentialManager: CredentialManager,
    onSignOut: () -> Unit,
    startupMessage: String?,
    onStartupMessageShown: () -> Unit
) {
    var verificationComplete by remember(uid) { mutableStateOf(false) }
    val emailNeedsVerification = Firebase.auth.currentUser?.let { user -> user.providerData.any { it.providerId == "password" } && !user.isEmailVerified } == true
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
        containerColor = BepColors.Background
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
        ) {
            if (uid == null) {
                AuthFlow(activity, credentialManager)
            } else if (emailNeedsVerification && !verificationComplete) {
                VerifyEmailScreen(onVerified = { verificationComplete = true }, onSignOut = onSignOut)
            } else {
                // One ViewModel per account, scoped to the Activity (same key as the old MainActivity).
                val app = LocalContext.current.applicationContext as Application
                val vm: BepViewModel = viewModel(key = "bep_vm_$uid", factory = BepViewModelFactory(app, uid))
                LaunchedEffect(vm) {
                    launch { vm.syncNotifications() }
                    vm.toastEvent.collect { showMessage(it) }
                }
                // key(uid): a different account gets a fresh NavHost starting at Home.
                androidx.compose.runtime.key(uid) {
                    SignedInApp(vm, showMessage, onSignOut, pendingPostId, onPostOpened)
                }
            }
            SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.TopCenter).padding(12.dp)) { data ->
                Surface(color = BepColors.BackgroundWarm, contentColor = BepColors.Primary,
                    shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, BepColors.PrimaryFixed)) {
                    Row(Modifier.padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(data.visuals.message, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { data.dismiss() }) { Text("Đóng") }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthFlow(activity: Activity, credentialManager: CredentialManager) {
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
            EmailLoginScreen(onBack = { navController.popBackStack() })
        }
    }
}

@Composable
private fun SignedInApp(vm: BepViewModel, showMessage: (String) -> Unit, onSignOut: () -> Unit, pendingPostId: String?, onPostOpened: () -> Unit) {
    val navController = rememberNavController()
    val social: com.example.ui.viewmodel.SocialViewModel = viewModel(key = "social_${vm.uid}", factory = com.example.ui.viewmodel.SocialViewModelFactory(vm.getApplication(), vm.uid))
    LaunchedEffect(social) { social.messages.collect { showMessage(it) } }
    val navigator = remember(navController, vm, social) { AppNavigator(navController, vm, social, showMessage, onSignOut) }
    val profile by vm.profileState.collectAsStateWithLifecycle()
    if ((profile as? UiState.Success)?.data?.banned == true) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Tài khoản đã bị khóa", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text("Tài khoản này đã bị quản trị viên khóa do vi phạm quy định cộng đồng.", textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = onSignOut) { Text("Đăng xuất") }
        }
        return
    }
    LaunchedEffect(pendingPostId) {
        pendingPostId?.let {
            if (it.matches(Regex("^[a-zA-Z0-9_-]{1,128}$"))) navigator.openPost(it)
            onPostOpened()
        }
    }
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
            composable(Routes.SAVED_POSTS) { SavedCooksnapsScreen(navigator) }
            composable(Routes.SOCIAL_SETTINGS) { SocialSettingsScreen(navigator) }
            composable(Routes.AUTHOR, arguments = listOf(navArgument("authorId") { type = NavType.StringType }, navArgument("name") { type = NavType.StringType; defaultValue = "Cooksnap" })) { entry ->
                AuthorCooksnapsScreen(navigator, entry.arguments?.getString("authorId").orEmpty(), entry.arguments?.getString("name").orEmpty())
            }
            composable(Routes.POST, arguments = listOf(navArgument("postId") { type = NavType.StringType })) { entry -> PostDiscussionScreen(navigator, entry.arguments?.getString("postId").orEmpty()) }
            composable(MainTab.HOME.route) { HomeScreen(navigator) }
            composable(Routes.CREATE_COOKSNAP) {
                val recipes by vm.allRecipes.collectAsStateWithLifecycle()
                CooksnapComposer(navigator, recipes, onDismiss = navigator::popBack)
            }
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
            composable(Routes.COOKING_DONE) { CookingDoneScreen(navigator) }
            composable(Routes.CREATE_RECIPE) { CreateRecipeScreen(navigator) }
            composable(Routes.NOTIFICATIONS) { NotificationsScreen(navigator) }
            composable(Routes.ADMIN) { AdminScreen(navigator) }
        }
        // Bottom bar only on root tabs, as before.
        if (currentTab != null) {
            BottomBar(currentTab) { navigator.switchTab(it) }
        }
    }
}

@Composable
private fun BottomBar(current: MainTab, onSelect: (MainTab) -> Unit) {
    // The Surface's top edge bulges up around the raised button, so border and shadow hug it.
    // The button lives inside the Surface (it fits within the bump): as a sibling, the elevated Surface would draw over it.
    Surface(
        // Only the flat part takes layout space; the bump overlaps the screen above, so no empty strip beside it.
        modifier = Modifier.fillMaxWidth().layout { measurable, constraints ->
            val p = measurable.measure(constraints)
            val rise = HumpRise.roundToPx()
            layout(p.width, p.height - rise) { p.place(0, -rise) }
        },
        shape = BottomBarHumpShape,
        color = Color.White,
        border = BorderStroke(1.dp, BepColors.BorderSubtle),
        shadowElevation = 8.dp
    ) {
        Box(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                .fillMaxWidth()
                .padding(top = HumpRise)
                .navigationBarsPadding()
                .heightIn(min = 72.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MainTab.entries.forEach { tab ->
                    if (tab == MainTab.AI_SCAN) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        BottomItem(tab, current == tab, { onSelect(tab) }, Modifier.weight(1f))
                    }
                }
            }
            AiCenterButton(
                selected = current == MainTab.AI_SCAN,
                onClick = { onSelect(MainTab.AI_SCAN) },
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp).fillMaxWidth(0.2f)
            )
        }
    }
}

/** How far the bottom bar's bump overlaps the screen above it. */
internal val HumpRise = 28.dp

// Flat bar whose top edge rises into a smooth bump centred on the AI button (button top sits 6dp below the peak).
private object BottomBarHumpShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val d = density.density
        val top = HumpRise.value * d
        val cx = size.width / 2
        val out = 2 * d // sides and bottom sit just off-screen so the border only shows along the top edge
        val path = Path().apply {
            moveTo(-out, top)
            lineTo(cx - 60 * d, top)
            cubicTo(cx - 34 * d, top, cx - 40 * d, 0f, cx, 0f)
            cubicTo(cx + 40 * d, 0f, cx + 34 * d, top, cx + 60 * d, top)
            lineTo(size.width + out, top)
            lineTo(size.width + out, size.height + out)
            lineTo(-out, size.height + out)
            close()
        }
        return Outline.Generic(path)
    }
}

@Composable
private fun BottomItem(tab: MainTab, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val color = if (selected) BepColors.Primary else BepColors.TextSecondary
    Column(
        modifier
            .selectable(
                selected = selected,
                role = Role.Tab,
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
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
private fun AiCenterButton(selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier.selectable(
            selected = selected,
            role = Role.Tab,
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick
        ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            modifier = Modifier.size(64.dp),
            shape = CircleShape,
            color = Color.White,
            shadowElevation = 0.dp
        ) {
            Surface(
                modifier = Modifier.padding(4.dp),
                shape = CircleShape,
                color = if (selected) BepColors.Primary else BepColors.PrimaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    BepIcon(MainTab.AI_SCAN.icon, null, Modifier.size(28.dp), tint = Color.White)
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            stringResource(MainTab.AI_SCAN.label),
            color = BepColors.Primary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Preview(name = "Vietnamese bottom bar", widthDp = 360, showBackground = true)
@Preview(name = "Large text bottom bar", widthDp = 320, fontScale = 1.5f, showBackground = true)
@Composable
private fun BottomBarPreview() {
    BepTheme {
        BottomBar(MainTab.HOME, onSelect = {})
    }
}
