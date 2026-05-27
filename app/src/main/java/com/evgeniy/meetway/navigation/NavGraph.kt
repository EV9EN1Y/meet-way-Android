package com.evgeniy.meetway.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.evgeniy.meetway.ui.screens.auth.WelcomeScreen
import com.evgeniy.meetway.ui.screens.auth.RegistrationScreen
import com.evgeniy.meetway.ui.screens.auth.EnterAccountScreen
import com.evgeniy.meetway.ui.screens.auth.RecoverPasswordScreen
import com.evgeniy.meetway.ui.screens.onboarding.PageListScreen
import com.evgeniy.meetway.ui.screens.profile.FirstScrinScreen
import com.evgeniy.meetway.ui.screens.profile.GoalScrinScreen
import com.evgeniy.meetway.ui.screens.roadmap.RoadMapScreen
import com.evgeniy.meetway.ui.screens.settings.SettingScreen
import com.evgeniy.meetway.ui.screens.locations.AllCountryScreen
import com.evgeniy.meetway.ui.screens.locations.PlasesScreen
import com.evgeniy.meetway.ui.screens.search.SearchScreen
import com.evgeniy.meetway.ui.screens.search.LisAfterSearchScreen
import com.evgeniy.meetway.ui.screens.chat.ChatsScreen
import com.evgeniy.meetway.ui.screens.chat.ListAllMyChatsScreen
import com.evgeniy.meetway.ui.screens.profile.FirstScreenUserView
import com.evgeniy.meetway.ui.screens.profile.GoalScreenUserView
import com.evgeniy.meetway.ui.screens.roadmap.RoadMapsUserViewScreen
import com.evgeniy.meetway.ui.screens.locations.AllCountryScreenUserView
import com.evgeniy.meetway.ui.screens.locations.PlasesUserViewScreen
import com.evgeniy.meetway.ui.screens.feed.LentaMainViewScreen

/**
 * Граф навигации — аналог NavigationRouter + NavigationStack из iOS.
 */
@Composable
fun MeetWayNavGraph(navController: NavHostController) {
    NavHost(
        navController = navController,
        startDestination = Screen.Welcome.route
    ) {
        // ─── Auth ───────────────────────────────────────────────
        composable(Screen.Welcome.route) {
            WelcomeScreen(navController = navController)
        }
        composable(Screen.Registration.route) {
            RegistrationScreen(navController = navController)
        }
        composable(
            route = Screen.EnterAccount.ROUTE,
            arguments = listOf(
                navArgument("email") { type = NavType.StringType; defaultValue = "" },
                navArgument("password") { type = NavType.StringType; defaultValue = "" }
            )
        ) { backStackEntry ->
            val email = backStackEntry.arguments?.getString("email") ?: ""
            val password = backStackEntry.arguments?.getString("password") ?: ""
            EnterAccountScreen(
                navController = navController,
                email = email,
                password = password
            )
        }
        composable(Screen.RecoverPassword.route) {
            RecoverPasswordScreen(navController = navController)
        }

        // ─── Onboarding ─────────────────────────────────────────
        composable(Screen.PageList.route) {
            PageListScreen(navController = navController)
        }

        // ─── Profile / Main ─────────────────────────────────────
        composable(Screen.ContentView.route) {
            // Корневой экран с TabBar
        }
        composable(Screen.FirstScrin.route) {
            FirstScrinScreen(navController = navController)
        }
        composable(Screen.GoalScrin.route) {
            GoalScrinScreen(navController = navController)
        }
        composable(
            route = Screen.RoadMap.ROUTE,
            arguments = listOf(
                navArgument("categoryIndex") { type = NavType.IntType; defaultValue = 0 }
            )
        ) { backStackEntry ->
            val categoryIndex = backStackEntry.arguments?.getInt("categoryIndex") ?: 0
            RoadMapScreen(
                navController = navController,
                initialCategoryIndex = categoryIndex
            )
        }
        composable(Screen.SettingScreen.route) {
            SettingScreen(navController = navController)
        }

        // ─── Locations ──────────────────────────────────────────
        composable(Screen.AllCountryScreen.route) {
            AllCountryScreen(navController = navController)
        }
        composable(
            route = Screen.Plases.ROUTE,
            arguments = listOf(
                navArgument("countryId") { type = NavType.StringType },
                navArgument("countryName") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val countryId = backStackEntry.arguments?.getString("countryId") ?: ""
            val countryName = backStackEntry.arguments?.getString("countryName") ?: ""
            PlasesScreen(
                navController = navController,
                countryId = countryId,
                countryName = countryName
            )
        }

        // ─── Search ─────────────────────────────────────────────
        composable(Screen.SearchScreen.route) {
            SearchScreen(navController = navController)
        }
        composable(Screen.LisAfterSearch.route) {
            LisAfterSearchScreen(navController = navController)
        }

        // ─── Chats ──────────────────────────────────────────────
        composable(
            route = Screen.ChatRoom.ROUTE,
            arguments = listOf(
                navArgument("chatId") { type = NavType.StringType },
                navArgument("otherUserId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val chatId = backStackEntry.arguments?.getString("chatId") ?: ""
            val otherUserId = backStackEntry.arguments?.getString("otherUserId") ?: ""
            ChatsScreen(
                navController = navController,
                chatId = chatId,
                otherUserId = otherUserId
            )
        }
        composable(Screen.ListAllMyChats.route) {
            ListAllMyChatsScreen(navController = navController)
        }

        // ─── Other user's profile views ─────────────────────────
        composable(Screen.FirstScreenUserView.route) {
            FirstScreenUserView(navController = navController)
        }
        composable(Screen.GoalScreenUserView.route) {
            GoalScreenUserView(navController = navController)
        }
        composable(
            route = Screen.RoadMapsUserView.ROUTE,
            arguments = listOf(
                navArgument("categoryIndex") { type = NavType.IntType; defaultValue = 0 }
            )
        ) { backStackEntry ->
            val categoryIndex = backStackEntry.arguments?.getInt("categoryIndex") ?: 0
            RoadMapsUserViewScreen(
                navController = navController,
                categoryIndex = categoryIndex
            )
        }

        // ─── Other Locations ────────────────────────────────────
        composable(Screen.AllCountryScreenUserView.route) {
            AllCountryScreenUserView(navController = navController)
        }
        composable(
            route = Screen.PlasesUserView.ROUTE,
            arguments = listOf(
                navArgument("countryId") { type = NavType.StringType },
                navArgument("countryName") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val countryId = backStackEntry.arguments?.getString("countryId") ?: ""
            val countryName = backStackEntry.arguments?.getString("countryName") ?: ""
            PlasesUserViewScreen(
                navController = navController,
                countryId = countryId,
                countryName = countryName
            )
        }

        // ─── Feed ───────────────────────────────────────────────
        composable(Screen.LentaMainView.route) {
            LentaMainViewScreen(navController = navController)
        }
    }
}
