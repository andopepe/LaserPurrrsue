package com.laserpurrrsue.app.nav

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.laserpurrrsue.app.auth.AuthStore
import com.laserpurrrsue.app.pairing.PairDeviceScreen
import com.laserpurrrsue.app.pairing.PiStore
import com.laserpurrrsue.app.ui.control.ControlScreen
import com.laserpurrrsue.app.ui.forgot.ForgotPasswordScreen
import com.laserpurrrsue.app.ui.home.HomeDashboardScreen
import com.laserpurrrsue.app.ui.login.LoginScreen
import com.laserpurrrsue.app.ui.recordings.RecordingsScreen
import com.laserpurrrsue.app.ui.signup.SignUpScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.laserpurrrsue.app.ui.control.MediaItem
import com.laserpurrrsue.app.ui.control.getDeviceMedia
import com.laserpurrrsue.app.ui.drawing.SavedPatternsScreen

private object Routes {
    const val LOGIN = "login"
    const val SIGNUP = "signup"
    const val FORGOT_PASSWORD = "forgot_password"
    const val PAIR = "pair"
    const val HOME = "home"
    const val CONTROL = "control"
    const val RECORDINGS = "recordings"
    const val SAVED_PATTERNS = "saved_patterns"
}

@Composable
fun AppNav() {
    val navController = rememberNavController()
    val ctx = LocalContext.current

    val auth = remember { AuthStore(ctx) }
    val piStore = remember { PiStore(ctx) }

    val start = when {
        !auth.isLoggedIn() -> Routes.LOGIN
        piStore.load() == null -> Routes.PAIR
        else -> Routes.HOME
    }

    NavHost(
        navController = navController,
        startDestination = start
    ) {
        composable(Routes.LOGIN) {
            LoginScreen(
                onLogin = { email, password ->
                    val ok = auth.validate(email, password)
                    if (ok) {
                        auth.setLoggedIn(true)
                        val next = if (piStore.load() != null) Routes.HOME else Routes.PAIR
                        navController.navigate(next) {
                            popUpTo(Routes.LOGIN) { inclusive = true }
                        }
                    }
                    ok
                },
                onGoToSignUp = {
                    navController.navigate(Routes.SIGNUP)
                },
                onForgotPassword = {
                    navController.navigate(Routes.FORGOT_PASSWORD)
                }
            )
        }

        composable(Routes.FORGOT_PASSWORD) {
            ForgotPasswordScreen(
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.SIGNUP) {
            SignUpScreen(
                onSubmit = { email, password ->
                    auth.saveUser(email, password)
                    auth.setLoggedIn(true)
                    navController.navigate(Routes.PAIR) {
                        popUpTo(Routes.SIGNUP) { inclusive = true }
                    }
                },
                onAlreadyHaveAccount = {
                    navController.popBackStack()
                }
            )
        }

        composable(Routes.PAIR) {
            PairDeviceScreen(
                onPaired = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.PAIR) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.HOME) {
            HomeDashboardScreen(
                pairedPi = piStore.load(),
                onOpenControl = {
                    navController.navigate(Routes.CONTROL)
                },
                onEditDevice = {
                    navController.navigate(Routes.PAIR)
                },
                onLogout = {
                    auth.logout()
                    piStore.clear()
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(Routes.HOME) { inclusive = true }
                    }
                }
            )
        }

        // --- UPDATED CONTROL ROUTE ---
        composable(Routes.CONTROL) { backStackEntry ->
            // Grab the String ID (Do NOT remove it immediately so it survives recomposition!)
            val playPatternId = backStackEntry.savedStateHandle.get<String>("play_pattern_id")

            ControlScreen(
                pairedPi = piStore.load(),
                initialPatternId = playPatternId, // Passing the String ID here
                onBack = {
                    // Clear it when leaving
                    backStackEntry.savedStateHandle.remove<String>("play_pattern_id")
                    navController.popBackStack()
                },
                onOpenRecordings = {
                    // Clear it when leaving
                    backStackEntry.savedStateHandle.remove<String>("play_pattern_id")
                    navController.navigate(Routes.RECORDINGS)
                },
                onOpenSavedPatterns = {
                    // Clear it when leaving
                    backStackEntry.savedStateHandle.remove<String>("play_pattern_id")
                    navController.navigate(Routes.SAVED_PATTERNS)
                }
            )
        }

        composable(Routes.RECORDINGS) {
            val context = LocalContext.current
            var mediaList by remember { mutableStateOf<List<MediaItem>>(emptyList()) }

            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) {
                    mediaList = getDeviceMedia(context)
                }
            }

            RecordingsScreen(
                mediaItems = mediaList,
                onBack = {
                    navController.popBackStack()
                }
            )
        }

        // --- SAVED PATTERNS ROUTE ---
        composable(Routes.SAVED_PATTERNS) {
            SavedPatternsScreen(
                onBack = {
                    navController.popBackStack()
                },
                onPatternSelected = { patternId -> // This now receives the String ID
                    // Set the pattern ID onto the ControlScreen's saved state
                    navController.previousBackStackEntry
                        ?.savedStateHandle
                        ?.set("play_pattern_id", patternId)

                    // Pop back to ControlScreen
                    navController.popBackStack()
                }
            )
        }
    }
}
