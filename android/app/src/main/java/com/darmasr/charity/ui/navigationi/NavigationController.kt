package com.darmasr.charity.ui.navigationi

import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.runtime.*
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.darmasr.charity.model.AuthState
import com.darmasr.charity.ui.screens.*
import com.darmasr.charity.ui.theme.AppAnimations
import com.darmasr.charity.ui.viewmodels.AuthViewModel

/**
 * Main Navigation Controller with Authentication Flow
 *
 * UPDATED: Added AddUser with optional promotion params (name, phone, mealCount)
 */
@Composable
fun NavigationController() {
    val navController = rememberNavController()
    val authViewModel: AuthViewModel = hiltViewModel()

    val authState by authViewModel.authState.collectAsState()

    // Track if initial auth check is complete
    var isAuthCheckComplete by remember { mutableStateOf(false) }
    var splashMinTimeComplete by remember { mutableStateOf(false) }

    // Start auth check when NavigationController is first composed
    LaunchedEffect(Unit) {
        authViewModel.checkAuthState()
    }

    // Watch for auth state changes to know when check is complete
    LaunchedEffect(authState) {
        if (authState !is AuthState.Loading) {
            isAuthCheckComplete = true
        }
    }

    NavHost(
        navController = navController,
        startDestination = Destination.SPLASH_SCREEN,
        enterTransition = { AppAnimations.screenEnter },
        exitTransition = { AppAnimations.screenExit },
        popEnterTransition = { AppAnimations.screenPopEnter },
        popExitTransition = { AppAnimations.screenPopExit }
    ) {
        // ==================== SPLASH SCREEN ====================

        composable(Destination.SPLASH_SCREEN) {
            SplashScreen(
                onAuthCheckComplete = {
                    splashMinTimeComplete = true
                }
            )

            LaunchedEffect(isAuthCheckComplete, splashMinTimeComplete) {
                if (isAuthCheckComplete && splashMinTimeComplete) {
                    val destination = when (authState) {
                        is AuthState.Authenticated -> Destination.HOME_SCREEN
                        is AuthState.NotAuthenticated -> Destination.LOGIN_SCREEN
                        is AuthState.Error -> Destination.LOGIN_SCREEN
                        is AuthState.Loading -> Destination.LOGIN_SCREEN
                    }

                    navController.navigate(destination) {
                        popUpTo(Destination.SPLASH_SCREEN) { inclusive = true }
                    }
                }
            }
        }

        // ==================== AUTH SCREENS ====================

        composable(Destination.LOGIN_SCREEN) {
            LoginScreen(
                onLoginSuccess = {
                    navController.navigate(Destination.HOME_SCREEN) {
                        popUpTo(Destination.LOGIN_SCREEN) { inclusive = true }
                    }
                },
                viewModel = authViewModel
            )
        }

        // ==================== MAIN APP SCREENS ====================

        composable(Destination.HOME_SCREEN) {
            HomeScreen(
                navController = navController,
                authViewModel = authViewModel,
                onLogout = {
                    authViewModel.logout()
                    navController.navigate(Destination.LOGIN_SCREEN) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable(Destination.SETTINGS_SCREEN) {
            SettingsScreen(
                navController = navController,
                authViewModel = authViewModel
            )
        }

        // ==================== STATISTICS SCREEN (SPRINT 11D) ====================

        composable(Destination.STATISTICS_SCREEN) {
            StatisticsScreen(navController = navController)
        }

        // ==================== SEARCH SCREEN ====================
        composable(Destination.SEARCH_SCREEN) {
            SearchScreen(navController = navController)
        }

        // ==================== QUEUE SCREEN ====================

        composable(Destination.QUEUE_SCREEN) {
            QueueScreen(
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        // ==================== STAFF MANAGEMENT SCREENS ====================

        composable(Destination.STAFF_LIST_SCREEN) {
            StaffListScreen(navController = navController)
        }

        composable(Destination.CREATE_STAFF_SCREEN) {
            CreateStaffScreen(navController = navController)
        }

        composable(
            route = "${Destination.EDIT_STAFF_SCREEN}/{odidUserId}",
            arguments = listOf(
                navArgument("odidUserId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val odidUserId = backStackEntry.arguments?.getString("odidUserId") ?: ""
            EditStaffScreen(
                navController = navController,
                odidUserId = odidUserId
            )
        }

        // ==================== BRANCH MANAGEMENT SCREENS ====================

        composable(Destination.BRANCH_LIST_SCREEN) {
            BranchListScreen(navController = navController)
        }

        composable(Destination.CREATE_BRANCH_SCREEN) {
            CreateBranchScreen(navController = navController)
        }

        composable(
            route = "${Destination.EDIT_BRANCH_SCREEN}/{branchId}",
            arguments = listOf(
                navArgument("branchId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val branchId = backStackEntry.arguments?.getString("branchId") ?: ""
            EditBranchScreen(
                navController = navController,
                branchId = branchId
            )
        }

        // ==================== BENEFICIARY SCREENS ====================

        // Normal AddUser (no pre-fill)
        composable(Destination.ADD_USER_SCREEN) {
            AddUserScreen(navController)
        }

        // AddUser with promotion pre-fill (name, phone, mealCount)
        composable(
            route = "${Destination.ADD_USER_SCREEN}?promoteName={promoteName}&promotePhone={promotePhone}&promoteMeals={promoteMeals}",
            arguments = listOf(
                navArgument("promoteName") { type = NavType.StringType; defaultValue = "" },
                navArgument("promotePhone") { type = NavType.StringType; defaultValue = "" },
                navArgument("promoteMeals") { type = NavType.IntType; defaultValue = 1 }
            )
        ) {
            AddUserScreen(navController)
        }

        composable(Destination.UPDATE_USER_SCREEN) {
            UpdateUserScreen(navController = navController)
        }

        composable(
            route = "${Destination.UPDATE_USER_SCREEN}/{userId}",
            arguments = listOf(
                navArgument("userId") { type = NavType.IntType }
            )
        ) { backStackEntry ->
            val userId = backStackEntry.arguments?.getInt("userId") ?: -1
            UpdateUserScreen(
                navController = navController,
                userId = userId
            )
        }

        // ==================== GROUP SCREENS ====================

        composable(Destination.GROUP_LIST_SCREEN) {
            GroupListScreen(navController)
        }

        composable(Destination.CREATE_GROUP_SCREEN) {
            CreateGroupScreen(navController)
        }

        composable(
            route = "GroupManagement/{groupId}?consumeUserId={consumeUserId}",
            arguments = listOf(
                navArgument("groupId") {
                    type = NavType.IntType
                },
                navArgument("consumeUserId") {
                    type = NavType.IntType
                    defaultValue = -1
                }
            )
        ) { backStackEntry ->
            val groupId = backStackEntry.arguments?.getInt("groupId") ?: 0
            val consumeUserId = backStackEntry.arguments?.getInt("consumeUserId") ?: -1
            GroupManagementScreen(
                navController = navController,
                groupId = groupId,
                autoConsumeUserId = consumeUserId
            )
        }

        composable(
            route = "GroupPickup/{userId}",
            arguments = listOf(
                navArgument("userId") { type = NavType.IntType }
            )
        ) { backStackEntry ->
            val userId = backStackEntry.arguments?.getInt("userId") ?: 0
            GroupPickupScreen(navController, userId)
        }


    }
}

/**
 * Navigation Destinations
 */
object Destination {
    // Splash
    const val SPLASH_SCREEN = "SplashScreen"

    // Auth Screens
    const val LOGIN_SCREEN = "LoginScreen"

    // Main Screens
    const val HOME_SCREEN = "HomeScreen"
    const val SETTINGS_SCREEN = "SettingsScreen"

    // Statistics Screen (SPRINT 11D)
    const val STATISTICS_SCREEN = "StatisticsScreen"

    // Queue Screen
    const val QUEUE_SCREEN = "QueueScreen"

    // Data Source Settings
    const val DATA_SOURCE_SETTINGS_SCREEN = "DataSourceSettingsScreen"

    // Staff Management
    const val STAFF_LIST_SCREEN = "StaffListScreen"
    const val CREATE_STAFF_SCREEN = "CreateStaffScreen"
    const val EDIT_STAFF_SCREEN = "EditStaffScreen"

    // Branch Management
    const val BRANCH_LIST_SCREEN = "BranchListScreen"
    const val CREATE_BRANCH_SCREEN = "CreateBranchScreen"
    const val EDIT_BRANCH_SCREEN = "EditBranchScreen"

    // Beneficiary Screens
    const val ADD_USER_SCREEN = "AddUserScreen"
    const val UPDATE_USER_SCREEN = "UpdateUserScreen"
    const val PICK_IMAGE = "PickImage"

    // Group Screens
    const val GROUP_LIST_SCREEN = "GroupListScreen"
    const val CREATE_GROUP_SCREEN = "CreateGroupScreen"
    const val GROUP_MANAGEMENT_SCREEN = "GroupManagement/{groupId}"
    const val GROUP_PICKUP_SCREEN = "GroupPickup/{userId}"

    // Data & Reports
    const val SHEETS_VIEWER_SCREEN = "SheetsViewerScreen"
    const val SEARCH_SCREEN = "SearchScreen"

    // Helper functions
    fun editStaff(odidUserId: String) = "$EDIT_STAFF_SCREEN/$odidUserId"
    fun editBranch(branchId: String) = "$EDIT_BRANCH_SCREEN/$branchId"
    fun groupManagement(groupId: Int) = "GroupManagement/$groupId"
    fun groupManagementWithConsume(groupId: Int, consumeUserId: Int) =
        "GroupManagement/$groupId?consumeUserId=$consumeUserId"

    fun groupPickup(userId: Int) = "GroupPickup/$userId"
    fun updateUser(userId: Int) = "UpdateUserScreen/$userId"

    /**
     * Navigate to AddUser with pre-filled data from guest promotion
     */
    fun addUserFromPromotion(name: String, phone: String, mealCount: Int): String {
        val encodedName = java.net.URLEncoder.encode(name, "UTF-8")
        return "$ADD_USER_SCREEN?promoteName=$encodedName&promotePhone=$phone&promoteMeals=$mealCount"
    }
}