package com.example.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import com.example.R
import com.example.data.model.UserRecipe
import com.example.ui.viewmodel.BepViewModel

/** Bottom-bar tabs. `route` is the Navigation Compose destination of each tab. */
enum class MainTab(val route: String, @StringRes val label: Int, @DrawableRes val icon: Int) {
    HOME("home", R.string.nav_home, R.drawable.ic_home),
    EXPLORE("explore", R.string.nav_explore, R.drawable.ic_explore),
    AI_SCAN("ai_scan", R.string.nav_ai_scan, R.drawable.ic_camera_ai),
    SAVED("saved", R.string.nav_saved, R.drawable.ic_bookmark),
    PROFILE("profile", R.string.nav_profile, R.drawable.ic_person)
}

object Routes {
    const val EXPLORE_ARG_COMMUNITY = "community"
    const val EXPLORE_PATTERN = "explore?$EXPLORE_ARG_COMMUNITY={$EXPLORE_ARG_COMMUNITY}"
    const val CONFIRM = "confirm"
    const val SUGGESTIONS = "suggestions"
    const val DETAIL = "detail"
    const val LIVE_COOKING = "live_cooking"
    const val COOKING_DONE = "cooking_done"
    const val CREATE_RECIPE = "create_recipe"
    const val CREATE_COOKSNAP = "create_cooksnap"
    const val SAVED_POSTS = "saved_posts"
    const val SOCIAL_SETTINGS = "social_settings"
    const val AUTHOR = "author/{authorId}?name={name}"
    const val POST = "post/{postId}"
    const val NOTIFICATIONS = "notifications"

    const val ADMIN = "admin"

    // Signed-out graph
    const val AUTH = "auth"
    const val LOGIN = "login"
}

/**
 * Navigation actions shared by every screen of the signed-in app.
 * Same operations as the former Fragment-based AppNavigator interface.
 */
class AppNavigator(
    private val navController: NavHostController,
    val viewModel: BepViewModel,
    val social: com.example.ui.viewmodel.SocialViewModel,
    private val onShowMessage: (String) -> Unit,
    private val onSignOut: () -> Unit
) {
    fun switchTab(tab: MainTab, exploreCommunity: Boolean = false) {
        val route = if (tab == MainTab.EXPLORE) {
            "explore?${Routes.EXPLORE_ARG_COMMUNITY}=$exploreCommunity"
        } else {
            tab.route
        }
        navController.navigate(route) {
            // Each tab switch resets the stack to a single root tab, like the old FragmentManager flow.
            popUpTo(navController.graph.findStartDestination().id) { inclusive = true }
            launchSingleTop = true
        }
    }

    fun openConfirmIngredients() = push(Routes.CONFIRM)
    fun openRecipeSearch() = switchTab(MainTab.EXPLORE, exploreCommunity = false)
    fun openAiSuggestions() = push(Routes.SUGGESTIONS)

    fun openRecipeDetail(recipe: UserRecipe) {
        viewModel.selectRecipe(recipe)
        push(Routes.DETAIL)
    }

    fun openLiveCooking() = push(Routes.LIVE_COOKING)

    fun openCookingDone() = navController.navigate(Routes.COOKING_DONE) {
        popUpTo(Routes.LIVE_COOKING) { inclusive = true }
        launchSingleTop = true
    }

    /** Ends cooking at Home, or at the community feed once the dish was shared. AI Bếp is emptied only when the dish was cooked from its suggestions. */
    fun finishCooking(shared: Boolean = false) {
        if (runCatching { navController.getBackStackEntry(Routes.SUGGESTIONS) }.isSuccess) viewModel.resetAiKitchen()
        viewModel.selectedRecipe.value?.let(viewModel::useUpIngredients)
        navController.navigate(if (shared) "explore?${Routes.EXPLORE_ARG_COMMUNITY}=true" else MainTab.HOME.route) {
            // Pop the whole graph: Home is not on the stack when cooking started from another tab.
            popUpTo(navController.graph.id) { inclusive = true }
        }
    }

    fun openCreateRecipe() { viewModel.beginCreateRecipe(); push(Routes.CREATE_RECIPE) }
    fun openEditRecipe(recipe: UserRecipe) { viewModel.beginEditRecipe(recipe); push(Routes.CREATE_RECIPE) }
    fun openCooksnap(cooked: UserRecipe? = null) { viewModel.beginCooksnap(cooked = cooked); push(Routes.CREATE_COOKSNAP) }
    fun editCooksnap(post: com.example.data.model.CommunityPost) { viewModel.beginCooksnap(post); push(Routes.CREATE_COOKSNAP) }
    fun openSavedPosts() = push(Routes.SAVED_POSTS)
    fun openSocialSettings() = push(Routes.SOCIAL_SETTINGS)
    fun openAuthor(id: String, name: String) = push("author/$id?name=${android.net.Uri.encode(name)}")
    fun openPost(postId: String) = push("post/$postId")
    fun openNotifications() = push(Routes.NOTIFICATIONS)

    fun openAdmin() = push(Routes.ADMIN)

    fun popBack() {
        navController.popBackStack()
    }

    fun showMessage(message: String) {
        if (message.isNotBlank()) onShowMessage(message)
    }

    fun signOut() = onSignOut()

    private fun push(route: String) {
        navController.navigate(route) { launchSingleTop = true }
    }
}
