package com.laserpurrrsue.app.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.laserpurrrsue.app.DeviceLink
import com.laserpurrrsue.app.auth.AuthStore
import com.laserpurrrsue.app.device.DevicePrefs
import com.laserpurrrsue.app.ui.control.ControlScreen
import com.laserpurrrsue.app.ui.home.HomeDashboardScreen
import com.laserpurrrsue.app.ui.link.LinkDeviceScreen
import com.laserpurrrsue.app.ui.login.LoginScreen
import com.laserpurrrsue.app.ui.forgot.ForgotPasswordScreen
import com.laserpurrrsue.app.ui.recordings.RecordingsScreen
import com.laserpurrrsue.app.ui.recordings.RecordingItem
import com.laserpurrrsue.app.ui.signup.SignUpScreen

private object Routes {
    const val LOGIN = "login"
    const val SIGNUP = "signup"
    const val FORGOT_PASSWORD = "forgot_password"
    const val LINK = "link"
    const val HOME = "home"
    const val CONTROL = "control"
    const val RECORDINGS = "recordings"
}

@Composable
fun AppNav() {
    val navController = rememberNavController()
    val ctx = LocalContext.current

    val auth = remember { AuthStore(ctx) }
    val devicePrefs = remember { DevicePrefs(ctx) }
    val deviceLink = remember { DeviceLink() }

    val start = when {
        !auth.isLoggedIn() -> Routes.LOGIN
        !devicePrefs.isLinked() -> Routes.LINK
        else -> Routes.HOME
    }

    NavHost(navController = navController, startDestination = start) {

        composable(Routes.LOGIN) {
            LoginScreen(
                onLogin = { email, password ->
                    val ok = auth.validate(email, password)
                    if (ok) {
                        auth.setLoggedIn(true)
                        val next = if (devicePrefs.isLinked()) Routes.HOME else Routes.LINK
                        navController.navigate(next) {
                            popUpTo(Routes.LOGIN) { inclusive = true }
                        }
                    }
                    ok
                },
                onGoToSignUp = { navController.navigate(Routes.SIGNUP) },
                onForgotPassword = { navController.navigate(Routes.FORGOT_PASSWORD) }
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
                    navController.navigate(Routes.LINK) {
                        popUpTo(Routes.SIGNUP) { inclusive = true }
                    }
                },
                onAlreadyHaveAccount = { navController.popBackStack() }
            )
        }

        composable(Routes.LINK) {
            LinkDeviceScreen(
                defaultRtsp = devicePrefs.rtspUrl().ifBlank { "rtsp://192.168.1.50:8554/stream" },
                defaultWs = devicePrefs.wsUrl().ifBlank { "ws://192.168.1.50:8080/ws" },
                onSave = { rtsp, ws ->
                    devicePrefs.save(rtsp, ws)
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.LINK) { inclusive = true }
                    }
                },
                onLogout = {
                    auth.logout()
                    devicePrefs.clear()
                    deviceLink.disconnect()
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(Routes.LINK) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.HOME) {
            HomeDashboardScreen(
                rtspUrl = devicePrefs.rtspUrl(),
                wsUrl = devicePrefs.wsUrl(),
                deviceLink = deviceLink,
                onOpenControl = { navController.navigate(Routes.CONTROL) },
                onEditDevice = { navController.navigate(Routes.LINK) },
                onLogout = {
                    auth.logout()
                    devicePrefs.clear()
                    deviceLink.disconnect()
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(Routes.HOME) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.CONTROL) {
            ControlScreen(
                rtspUrl = devicePrefs.rtspUrl(),
                wsUrl = devicePrefs.wsUrl(),
                deviceLink = deviceLink,
                onBack = { navController.popBackStack() },
                onEndSession = { _, _ -> navController.popBackStack() },
                onOpenRecordings = { navController.navigate(Routes.RECORDINGS) }
            )
        }

        composable(Routes.RECORDINGS) {
            RecordingsScreen(
                recordings = emptyList(),
                onBack = { navController.popBackStack() },
                onOpenRecording = { /* future: open player */ }
            )
        }
    }
}