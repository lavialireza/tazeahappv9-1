package com.example.bookapp.ui

import android.content.Context
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable

import com.example.bookapp.ui.screens.LoginScreen
import com.example.bookapp.ui.screens.OnboardingScreen
import com.example.bookapp.ui.screens.SplashScreen

internal const val ROUTE_SPLASH = "splash"
internal const val ROUTE_ONBOARDING = "onboarding"
internal const val ROUTE_NOTIFICATION_PERMISSION = "notification_permission"
internal const val ROUTE_LOGIN = "login"

/**
 * Registers the startup, notification-permission, onboarding, and login destinations.
 * Navigation decisions and the system permission launcher remain owned by AppNavigation.
 */
internal fun NavGraphBuilder.appStartupNavigationRoutes(
    context: Context,
    navController: NavHostController,
    publicViewer: Boolean,
    viewerLoginEnabled: Boolean,
    routeAfterNotificationPermission: () -> Unit,
    postLoginRoute: () -> String,
    requestNotificationPermission: () -> Unit
) {
    composable(ROUTE_SPLASH) {
        SplashScreen(onFinished = {
            // درخواست مجوز بلافاصله پس از پایان Splash انجام می‌شود.
            navController.navigate(ROUTE_NOTIFICATION_PERMISSION) {
                popUpTo(ROUTE_SPLASH) { inclusive = true }
            }
        })
    }

    composable(ROUTE_NOTIFICATION_PERMISSION) {
        // تا زمان پاسخ کاربر، همان تصویر و پس‌زمینهٔ Splash باقی می‌ماند.
        SplashScreen(onFinished = {})
        LaunchedEffect(Unit) {
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU ||
                androidx.core.content.ContextCompat.checkSelfPermission(
                    context, android.Manifest.permission.POST_NOTIFICATIONS
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                routeAfterNotificationPermission()
            } else {
                requestNotificationPermission()
            }
        }
    }

    composable(ROUTE_ONBOARDING) {
        OnboardingScreen(onFinished = {
            val currentVersion = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
            context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
                .edit().putString("onboarding_shown_version", currentVersion).apply()
            navController.navigate(ROUTE_LOGIN) {
                popUpTo(ROUTE_ONBOARDING) { inclusive = true }
            }
        })
    }

    composable(ROUTE_LOGIN) {
        if (publicViewer && !viewerLoginEnabled) {
            // Viewer login controls are intentionally hidden; continue to the app.
            LaunchedEffect(Unit) {
                navController.navigate(postLoginRoute()) {
                    popUpTo(ROUTE_LOGIN) { inclusive = true }
                }
            }
        } else {
            LoginScreen(onLoginSuccess = {
                navController.navigate(postLoginRoute()) {
                    popUpTo(ROUTE_LOGIN) { inclusive = true }
                }
            })
        }
    }
}
