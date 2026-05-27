package com.evgeniy.meetway.navigation

import java.net.URLEncoder

/**
 * Все возможные экраны — аналог enum Screen из iOS NAVIGATION_ROUTER.swift.
 * Сериализованы по имени для Navigation Compose.
 *
 * 22 экрана, как в iOS.
 */
sealed class Screen(val route: String, val title: String = "") {

    /** 1**/ data object ContentView : Screen("content_view")
    /** 2**/ data object Welcome : Screen("welcome")
    /** 3**/ data object Registration : Screen("registration")
    /** 4**/ data object RecoverPassword : Screen("recover_password")
    /** 5**/ data class EnterAccount(val email: String = "", val password: String = "") :
        Screen("enter_account?email={email}&password={password}") {
        companion object {
            const val ROUTE = "enter_account?email={email}&password={password}"
            fun createRoute(email: String, password: String) =
                "enter_account?email=$email&password=$password"
        }
    }
    /** 6**/ data object FirstScrin : Screen("first_scrin")
    /** 7**/ data object GoalScrin : Screen("goal_scrin")
    /** 8**/ data object RoadMap : Screen("road_map/{categoryIndex}") {
        const val ROUTE = "road_map/{categoryIndex}"
        fun createRoute(categoryIndex: Int) = "road_map/$categoryIndex"
    }
    /** 9**/ data object SettingScreen : Screen("setting_screen")
    /** 10**/ data object AllCountryScreen : Screen("all_country_screen")
    /** 11**/ data class Plases(
        val countryId: String = "",
        val countryName: String = ""
    ) : Screen("plases/{countryId}/{countryName}") {
        companion object {
            const val ROUTE = "plases/{countryId}/{countryName}"
            fun createRoute(countryId: String, countryName: String) =
                "plases/${URLEncoder.encode(countryId, "UTF-8")}/${URLEncoder.encode(countryName, "UTF-8")}"
        }
    }
    /** 12**/ data object SearchScreen : Screen("search_screen")
    /** 13**/ data object LisAfterSearch : Screen("lis_after_search")
    /** 14**/ data object Chats : Screen("chats")

    /** 14b**/ data object ChatRoom : Screen("chat/{chatId}/{otherUserId}") {
        const val ROUTE = "chat/{chatId}/{otherUserId}"
        fun createRoute(chatId: String, otherUserId: String) = "chat/$chatId/$otherUserId"
    }

    /** 15**/ data object FirstScreenUserView : Screen("first_screen_user_view")
    /** 16**/ data object GoalScreenUserView : Screen("goal_screen_user_view")
    /** 17**/ data class RoadMapsUserView(val categoryIndex: Int = 0) : Screen("road_maps_user_view/{categoryIndex}") {
        companion object {
            const val ROUTE = "road_maps_user_view/{categoryIndex}"
            fun createRoute(categoryIndex: Int) = "road_maps_user_view/$categoryIndex"
        }
    }
    /** 18**/ data object ListAllMyChats : Screen("list_all_my_chats")
    /** 19**/ data object PageList : Screen("page_list")
    /** 20**/ data object AllCountryScreenUserView : Screen("all_country_screen_user_view")
    /** 21**/ data class PlasesUserView(
        val countryId: String = "",
        val countryName: String = ""
    ) : Screen("plases_user_view/{countryId}/{countryName}") {
        companion object {
            const val ROUTE = "plases_user_view/{countryId}/{countryName}"
            fun createRoute(countryId: String, countryName: String) =
                "plases_user_view/${URLEncoder.encode(countryId, "UTF-8")}/${URLEncoder.encode(countryName, "UTF-8")}"
        }
    }
    /** 22**/ data object LentaMainView : Screen("lenta_main_view")
}
