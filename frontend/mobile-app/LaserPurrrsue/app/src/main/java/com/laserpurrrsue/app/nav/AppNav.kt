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

    // Determine start destination based on session state.
    val start = when {
        !auth.isLoggedIn() -> Routes.LOGIN
        piStore.load(auth.currentEmail()!!) == null -> Routes.PAIR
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
                        // Start session for THIS specific account.
                        auth.setLoggedIn(email)
                        // Check whether this account has a paired Pi.
                        val next = if (piStore.load(email) != null) Routes.HOME else Routes.PAIR
                        navController.navigate(next) { popUpTo(Routes.LOGIN) { inclusive = true } }
                    }
                    ok
                },
                onGoToSignUp = { navController.navigate(Routes.SIGNUP) },
                onForgotPassword = { navController.navigate(Routes.FORGOT_PASSWORD) }
            )
        }

        composable(Routes.FORGOT_PASSWORD) {
            ForgotPasswordScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.SIGNUP) {
            SignUpScreen(
                onSubmit = { email, password ->
                    auth.saveUser(email, password)
                    auth.setLoggedIn(email)
                    navController.navigate(Routes.PAIR) { popUpTo(Routes.SIGNUP) { inclusive = true } }
                },
                onAlreadyHaveAccount = { navController.popBackStack() }
            )
        }

        composable(Routes.PAIR) {
            val email = auth.currentEmail() ?: ""
            PairDeviceScreen(
                existingPi = piStore.load(email),
                onPaired = { pi ->
                    // Save the paired Pi under the currently logged-in user's email.
                    if (email.isNotBlank()) piStore.save(email, pi)
                    navController.navigate(Routes.HOME) { popUpTo(Routes.PAIR) { inclusive = true } }
                }
            )
        }

        composable(Routes.HOME) {
            val email = auth.currentEmail() ?: ""
            HomeDashboardScreen(
                pairedPi = piStore.load(email),
                onOpenControl = { navController.navigate(Routes.CONTROL) },
                onEditDevice = { navController.navigate(Routes.PAIR) },
                onLogout = {
                    val loggedOutEmail = auth.currentEmail() ?: ""
                    auth.logout()
                    // Do NOT clear the Pi pairing on logout — the pairing belongs to
                    // the account and should still be there when the user logs back in.
                    navController.navigate(Routes.LOGIN) { popUpTo(Routes.HOME) { inclusive = true } }
                }
            )
        }

        composable(Routes.CONTROL) { backStackEntry ->
            val playQueueIds = backStackEntry.savedStateHandle.get<ArrayList<String>>("queue_ids")
            val playQueueLoop = backStackEntry.savedStateHandle.get<Boolean>("queue_loop") ?: false
            val playQueueShuffle = backStackEntry.savedStateHandle.get<Boolean>("queue_shuffle") ?: false

            val email = auth.currentEmail() ?: ""
            ControlScreen(
                pairedPi = piStore.load(email),
                queueIds = playQueueIds,
                queueLoop = playQueueLoop,
                queueShuffle = playQueueShuffle,
                onBack = {
                    backStackEntry.savedStateHandle.remove<ArrayList<String>>("queue_ids")
                    navController.popBackStack()
                },
                onOpenRecordings = {
                    backStackEntry.savedStateHandle.remove<ArrayList<String>>("queue_ids")
                    navController.navigate(Routes.RECORDINGS)
                },
                onOpenSavedPatterns = {
                    backStackEntry.savedStateHandle.remove<ArrayList<String>>("queue_ids")
                    navController.navigate(Routes.SAVED_PATTERNS)
                }
            )
        }

        composable(Routes.RECORDINGS) {
            val context = LocalContext.current
            var mediaList by remember { mutableStateOf<List<MediaItem>>(emptyList()) }

            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) { mediaList = getDeviceMedia(context) }
            }

            RecordingsScreen(
                mediaItems = mediaList,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.SAVED_PATTERNS) {
            SavedPatternsScreen(
                onBack = { navController.popBackStack() },
                onPlayQueue = { ids, loop, shuffle ->
                    navController.previousBackStackEntry?.savedStateHandle?.apply {
                        set("queue_ids", ArrayList(ids))
                        set("queue_loop", loop)
                        set("queue_shuffle", shuffle)
                    }
                    navController.popBackStack()
                }
            )
        }
    }
}
