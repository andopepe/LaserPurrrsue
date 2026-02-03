package com.laserpurrrsue.app.nav

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.laserpurrrsue.app.ui.login.LoginScreen
import com.laserpurrrsue.app.ui.signup.SignUpScreen
import androidx.compose.ui.platform.LocalContext

@Composable
fun AppNav(
    navController: NavHostController = rememberNavController()
) {
    NavHost(navController = navController, startDestination = "login") {

        composable("login") {
            val ctx = LocalContext.current
            LoginScreen(
                onLogin = {
                    Toast.makeText(ctx, "Logged in!", Toast.LENGTH_SHORT).show()
                    navController.navigate("home") {
                        popUpTo("login") { inclusive = true }
                    }
                },
                onSignUp = { navController.navigate("signup") }
            )
        }

        composable("signup") {
            val ctx = LocalContext.current
            SignUpScreen(
                onSubmit = { _, email, _ ->
                    Toast.makeText(ctx, "Account created for $email", Toast.LENGTH_SHORT).show()
                },
                onAlreadyHaveAccount = { navController.popBackStack() }
            )
        }

        composable("home") { HomeScreen() }
    }
}

@Composable
fun HomeScreen() {
    Scaffold { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Welcome! 🎉", style = MaterialTheme.typography.headlineLarge)
                Spacer(Modifier.height(12.dp))
                Text("You’re logged in.", fontSize = 18.sp)
            }
        }
    }
}
