package com.pocketbot.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.pocketbot.app.ui.MainViewModel
import com.pocketbot.app.ui.screens.BotChatScreen
import com.pocketbot.app.ui.screens.BotEditorScreen
import com.pocketbot.app.ui.screens.BotsHomeScreen
import com.pocketbot.app.ui.screens.SettingsScreen
import com.pocketbot.app.ui.theme.PocketBotTheme

class MainActivity : ComponentActivity() {
    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val initialBotId = intent?.getLongExtra("bot_id", -1L) ?: -1L

        setContent {
            PocketBotTheme {
                val vm: MainViewModel = viewModel()
                val navController = rememberNavController()
                val bots by vm.bots.collectAsState()
                val isSending by vm.isSending.collectAsState()

                val startDestination = if (initialBotId > 0L) "chat/$initialBotId" else "home"

                NavHost(navController = navController, startDestination = startDestination) {
                    composable("home") {
                        BotsHomeScreen(
                            bots = bots,
                            hasAnyKey = vm.hasAnyKey(),
                            onOpenBot = { id -> navController.navigate("chat/$id") },
                            onCreateBot = { navController.navigate("editor/0") },
                            onOpenSettings = { navController.navigate("settings") }
                        )
                    }

                    composable(
                        route = "chat/{botId}",
                        arguments = listOf(navArgument("botId") { type = NavType.LongType })
                    ) { entry ->
                        val botId = entry.arguments?.getLong("botId") ?: 0L
                        val bot by vm.observeBot(botId).collectAsState(initial = null)
                        val messages by vm.observeMessages(botId).collectAsState(initial = emptyList())
                        val memories by vm.observeMemories(botId).collectAsState(initial = emptyList())
                        val routines by vm.observeRoutines(botId).collectAsState(initial = emptyList())

                        BotChatScreen(
                            bot = bot,
                            messages = messages,
                            memories = memories,
                            routines = routines,
                            isSending = isSending,
                            onBack = { navController.popBackStack() },
                            onEditBot = { navController.navigate("editor/$botId") },
                            onSendMessage = { text -> vm.sendMessage(botId, text) },
                            onResolveApproval = { msg, approved -> vm.resolveApproval(msg, approved) },
                            onAddMemory = { fact -> vm.addMemory(botId, fact) },
                            onDeleteMemory = { fact -> vm.deleteMemory(fact) },
                            onSaveRoutine = { routine -> vm.saveRoutine(routine) },
                            onToggleRoutine = { routine, enabled -> vm.toggleRoutine(routine, enabled) },
                            onDeleteRoutine = { routine -> vm.deleteRoutine(routine) }
                        )
                    }

                    composable(
                        route = "editor/{botId}",
                        arguments = listOf(navArgument("botId") { type = NavType.LongType })
                    ) { entry ->
                        val botId = entry.arguments?.getLong("botId") ?: 0L
                        val existingBot = if (botId > 0L) {
                            vm.observeBot(botId).collectAsState(initial = null).value
                        } else null

                        BotEditorScreen(
                            existingBot = existingBot,
                            onBack = { navController.popBackStack() },
                            onSave = { updated ->
                                vm.saveBot(updated) { savedId ->
                                    navController.popBackStack()
                                    if (botId == 0L) {
                                        navController.navigate("chat/$savedId")
                                    }
                                }
                            },
                            onDelete = if (existingBot != null) {
                                {
                                    vm.deleteBot(existingBot) {
                                        navController.popBackStack("home", inclusive = false)
                                    }
                                }
                            } else null
                        )
                    }

                    composable("settings") {
                        SettingsScreen(
                            planLabel = vm.entitlements.getPlanLabel(),
                            getApiKey = { vm.getApiKey(it) },
                            onSaveApiKey = { id, key -> vm.saveApiKey(id, key) },
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
