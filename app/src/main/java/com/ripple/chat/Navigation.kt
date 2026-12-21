package com.ripple.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.ripple.chat.ui.onboarding.OnboardingScreen
import com.ripple.chat.ui.main.MainScreen
import com.ripple.chat.ui.chat.ChatDetailScreen

@Composable
fun MainNavigation(
    startWithOnboarding: Boolean = true,
    initialThreadId: Long? = null,
    initialAddress: String? = null,
    initialBody: String? = null,
    initialRoute: String? = null,
    deepLinkNonce: Int = 0
) {
    val navController = rememberNavController()
    val startDestination = if (startWithOnboarding) "onboarding" else "main"
    
    androidx.compose.runtime.LaunchedEffect(initialThreadId, initialAddress, initialBody, initialRoute, deepLinkNonce) {
        when {
            initialThreadId != null -> {
                val params = listOfNotNull(
                    initialAddress?.let { "address=${java.net.URLEncoder.encode(it, "UTF-8")}" },
                    initialBody?.let { "initialBody=${java.net.URLEncoder.encode(it, "UTF-8")}" }
                ).joinToString("&")
                val suffix = if (params.isNotEmpty()) "?$params" else ""
                navController.navigate("chat/$initialThreadId$suffix")
            }
            !initialAddress.isNullOrBlank() -> {
                val clean = com.ripple.chat.utils.MessageParser.cleanAddress(initialAddress) ?: initialAddress
                val params = listOfNotNull(
                    "address=${java.net.URLEncoder.encode(clean, "UTF-8")}",
                    initialBody?.let { "initialBody=${java.net.URLEncoder.encode(it, "UTF-8")}" }
                ).joinToString("&")
                navController.navigate("chat/0?$params")
            }
            !initialBody.isNullOrBlank() -> {
                val enc = java.net.URLEncoder.encode(initialBody, "UTF-8")
                navController.navigate("new_message?initialBody=$enc")
            }
            !initialRoute.isNullOrBlank() -> {
                navController.navigate(initialRoute)
            }
        }
    }
    
    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = {
            slideInHorizontally(
                initialOffsetX = { it / 4 },
                animationSpec = com.ripple.chat.theme.ExpressiveMotion.defaultSpatial()
            ) + fadeIn(animationSpec = com.ripple.chat.theme.ExpressiveMotion.fastEffects())
        },
        exitTransition = {
            slideOutHorizontally(
                targetOffsetX = { -it / 6 },
                animationSpec = com.ripple.chat.theme.ExpressiveMotion.defaultSpatial()
            ) + fadeOut(animationSpec = com.ripple.chat.theme.ExpressiveMotion.fastEffects())
        },
        popEnterTransition = {
            slideInHorizontally(
                initialOffsetX = { -it / 6 },
                animationSpec = com.ripple.chat.theme.ExpressiveMotion.defaultSpatial()
            ) + fadeIn(animationSpec = com.ripple.chat.theme.ExpressiveMotion.fastEffects())
        },
        popExitTransition = {
            slideOutHorizontally(
                targetOffsetX = { it / 4 },
                animationSpec = com.ripple.chat.theme.ExpressiveMotion.defaultSpatial()
            ) + fadeOut(animationSpec = com.ripple.chat.theme.ExpressiveMotion.fastEffects())
        }
    ) {
        composable("onboarding") {
            OnboardingScreen(
                onNavigateToMain = {
                    navController.navigate("main") {
                        popUpTo("onboarding") { inclusive = true }
                    }
                }
            )
        }
        
        composable("main") {
            MainScreen(
                onNavigateToChat = { chatId, address, category, contactName, photoUri -> 
                    val cleanAddr = com.ripple.chat.utils.MessageParser.cleanAddress(address)
                    val params = listOfNotNull(
                        cleanAddr?.let { "address=${java.net.URLEncoder.encode(it, "UTF-8")}" },
                        category?.let { "category=${java.net.URLEncoder.encode(it, "UTF-8")}" },
                        contactName?.let { "contactName=${java.net.URLEncoder.encode(it, "UTF-8")}" },
                        photoUri?.let { "photoUri=${java.net.URLEncoder.encode(it, "UTF-8")}" }
                    ).joinToString("&")
                    val suffix = if (params.isNotEmpty()) "?$params" else ""
                    val encodedChatId = java.net.URLEncoder.encode(chatId, "UTF-8")
                    navController.navigate("chat/$encodedChatId$suffix")
                },
                onNavigateToSettings = {
                    navController.navigate("settings")
                },
                onNavigateToProfile = { address ->
                    val encoded = address?.let { java.net.URLEncoder.encode(it, "UTF-8") }
                    val suffix = if (encoded != null) "?address=$encoded" else ""
                    navController.navigate("profile$suffix")
                },
                onNavigateToThemes = {
                    navController.navigate("themes")
                },
                onNavigateToTrash = {
                    navController.navigate("trash")
                },
                onNavigateToFinanceLedger = {
                    navController.navigate("finance_ledger")
                },
                onNavigateToNewMessage = {
                    navController.navigate("new_message")
                },
                onNavigateToArchive = {
                    navController.navigate("archive")
                },
                initialTab = 0
            )
        }

        composable("archive") {
            val chatsVm: com.ripple.chat.ui.chat.ChatsViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            val allThreads by chatsVm.threads.collectAsState()
            val archivedIds by chatsVm.archivedThreadIds.collectAsState()
            val archivedList = remember(allThreads, archivedIds) {
                allThreads.filter { it.threadId in archivedIds }
            }
            com.ripple.chat.ui.chat.ArchiveScreen(
                archivedThreads = archivedList,
                onUnarchiveThread = { tid -> chatsVm.unarchiveThreads(setOf(tid)) },
                onNavigateToChat = { chatId, address, category, contactName, photoUri ->
                    val cleanAddr = com.ripple.chat.utils.MessageParser.cleanAddress(address)
                    val params = listOfNotNull(
                        cleanAddr?.let { "address=${java.net.URLEncoder.encode(it, "UTF-8")}" },
                        category?.let { "category=${java.net.URLEncoder.encode(it, "UTF-8")}" },
                        contactName?.let { "contactName=${java.net.URLEncoder.encode(it, "UTF-8")}" },
                        photoUri?.let { "photoUri=${java.net.URLEncoder.encode(it, "UTF-8")}" }
                    ).joinToString("&")
                    val suffix = if (params.isNotEmpty()) "?$params" else ""
                    val encodedChatId = java.net.URLEncoder.encode(chatId, "UTF-8")
                    navController.navigate("chat/$encodedChatId$suffix")
                },
                onBack = { navController.popBackStack() },
                chatsViewModel = chatsVm
            )
        }
        

        composable(
            "new_message?initialBody={initialBody}",
            arguments = listOf(
                androidx.navigation.navArgument("initialBody") {
                    type = androidx.navigation.NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { newMsgEntry ->
            val prefill = newMsgEntry.arguments?.getString("initialBody")
            com.ripple.chat.ui.chat.NewMessageScreen(
                onBack = { navController.popBackStack() },
                onNavigateToChat = { chatId, address, category, contactName, photoUri -> 
                    val cleanAddr = com.ripple.chat.utils.MessageParser.cleanAddress(address)
                    val params = listOfNotNull(
                        cleanAddr?.let { "address=${java.net.URLEncoder.encode(it, "UTF-8")}" },
                        category?.let { "category=${java.net.URLEncoder.encode(it, "UTF-8")}" },
                        contactName?.let { "contactName=${java.net.URLEncoder.encode(it, "UTF-8")}" },
                        photoUri?.let { "photoUri=${java.net.URLEncoder.encode(it, "UTF-8")}" },
                        prefill?.let { "initialBody=${java.net.URLEncoder.encode(it, "UTF-8")}" }
                    ).joinToString("&")
                    val suffix = if (params.isNotEmpty()) "?$params" else ""
                    val encodedChatId = java.net.URLEncoder.encode(chatId, "UTF-8")
                    navController.navigate("chat/$encodedChatId$suffix") {
                        popUpTo("main")
                    }
                }
            )
        }
        
        composable("settings") {
            com.ripple.chat.ui.settings.SettingsScreen(
                onBack = { navController.popBackStack() },
                onNavigateToThemeStudio = { navController.navigate("themes") },
                onNavigateToSelfTest = { navController.navigate("settings_self_test") }
            )
        }

        composable("themes") {
            com.ripple.chat.ui.settings.SettingsScreen(
                onBack = { navController.popBackStack() },
                onNavigateToThemeStudio = {},
                onNavigateToSelfTest = { navController.navigate("settings_self_test") },
                initialCategory = com.ripple.chat.ui.settings.SettingsCategory.THEME_STUDIO
            )
        }

        composable("settings_self_test") {
            com.ripple.chat.ui.settings.SettingsSelfTestScreen(
                onBack = { navController.popBackStack() }
            )
        }
        
        composable("trash") {
            com.ripple.chat.ui.trash.TrashScreen(
                onBack = { navController.popBackStack() }
            )
        }
        
        composable("send_probe") {
            com.ripple.chat.ui.debug.SendProbeScreen(
                onBack = { navController.popBackStack() }
            )
        }
        
        composable(
            "profile?address={address}",
            arguments = listOf(
                androidx.navigation.navArgument("address") { type = androidx.navigation.NavType.StringType; nullable = true }
            )
        ) { backStackEntry ->
            val address = backStackEntry.arguments?.getString("address")
            com.ripple.chat.ui.profile.ProfileScreen(
                address = address,
                onBack = { navController.popBackStack() },
                onOpenChat = { targetAddr ->
                    val clean = com.ripple.chat.utils.MessageParser.cleanAddress(targetAddr) ?: targetAddr
                    val encodedAddr = java.net.URLEncoder.encode(clean, "UTF-8")
                    navController.navigate("chat/0?address=$encodedAddr")
                }
            )
        }
        
        composable(
            "chat/{chatId}?address={address}&category={category}&contactName={contactName}&photoUri={photoUri}&initialBody={initialBody}",
            arguments = listOf(
                androidx.navigation.navArgument("chatId") { type = androidx.navigation.NavType.StringType },
                androidx.navigation.navArgument("address") { type = androidx.navigation.NavType.StringType; nullable = true; defaultValue = null },
                androidx.navigation.navArgument("category") { type = androidx.navigation.NavType.StringType; nullable = true; defaultValue = null },
                androidx.navigation.navArgument("contactName") { type = androidx.navigation.NavType.StringType; nullable = true; defaultValue = null },
                androidx.navigation.navArgument("photoUri") { type = androidx.navigation.NavType.StringType; nullable = true; defaultValue = null },
                androidx.navigation.navArgument("initialBody") { type = androidx.navigation.NavType.StringType; nullable = true; defaultValue = null }
            )
        ) { backStackEntry ->
            val chatId = backStackEntry.arguments?.getString("chatId") ?: ""
            val rawAddress = backStackEntry.arguments?.getString("address")
            val address = com.ripple.chat.utils.MessageParser.cleanAddress(rawAddress) ?: rawAddress
            val category = backStackEntry.arguments?.getString("category")
            val contactName = backStackEntry.arguments?.getString("contactName")
            val photoUri = backStackEntry.arguments?.getString("photoUri")
            val prefillBody = backStackEntry.arguments?.getString("initialBody")
            ChatDetailScreen(
                chatId = chatId,
                address = address,
                category = category,
                contactName = contactName,
                photoUri = photoUri,
                initialBody = prefillBody,
                onBack = { navController.navigateUp() },
                onNavigateToProfile = { targetAddr ->
                    val encoded = java.net.URLEncoder.encode(targetAddr, "UTF-8")
                    navController.navigate("profile?address=$encoded")
                }
            )
        }
        
        composable("finance_ledger") {
            MainScreen(
                onNavigateToChat = { chatId, address, category, contactName, photoUri ->
                    val cleanAddr = com.ripple.chat.utils.MessageParser.cleanAddress(address)
                    val params = listOfNotNull(
                        cleanAddr?.let { "address=${java.net.URLEncoder.encode(it, "UTF-8")}" },
                        category?.let { "category=${java.net.URLEncoder.encode(it, "UTF-8")}" },
                        contactName?.let { "contactName=${java.net.URLEncoder.encode(it, "UTF-8")}" },
                        photoUri?.let { "photoUri=${java.net.URLEncoder.encode(it, "UTF-8")}" }
                    ).joinToString("&")
                    val suffix = if (params.isNotEmpty()) "?$params" else ""
                    val encodedChatId = java.net.URLEncoder.encode(chatId, "UTF-8")
                    navController.navigate("chat/$encodedChatId$suffix")
                },
                onNavigateToSettings = { navController.navigate("settings") },
                onNavigateToProfile = { address ->
                    val encoded = address?.let { java.net.URLEncoder.encode(it, "UTF-8") }
                    val suffix = if (encoded != null) "?address=$encoded" else ""
                    navController.navigate("profile$suffix")
                },
                onNavigateToThemes = { navController.navigate("themes") },
                onNavigateToTrash = { navController.navigate("trash") },
                onNavigateToFinanceLedger = {},
                onNavigateToNewMessage = { navController.navigate("new_message") },
                onNavigateToArchive = { navController.navigate("archive") },
                initialTab = 2
            )
        }
    }
}
