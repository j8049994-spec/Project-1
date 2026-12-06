package com.pocketbot.app

import android.Manifest
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.pocketbot.app.data.local.BotPageEntity
import com.pocketbot.app.domain.ProviderPresets
import com.pocketbot.app.ui.MainViewModel
import com.pocketbot.app.ui.screens.BotBrowserScreen
import com.pocketbot.app.ui.screens.BotChatScreen
import com.pocketbot.app.ui.screens.BotEditorScreen
import com.pocketbot.app.ui.screens.BotsHomeScreen
import com.pocketbot.app.ui.screens.GroupChatScreen
import com.pocketbot.app.ui.screens.OnboardingWizardScreen
import com.pocketbot.app.ui.screens.PageViewerScreen
import com.pocketbot.app.ui.screens.ParallelCompareScreen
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
                val groupThreads by vm.groupThreads.collectAsState()
                val isSending by vm.isSending.collectAsState()
                val streamingText by vm.streamingText.collectAsState()
                val parallelResults by vm.parallelResults.collectAsState()

                val startDestination = when {
                    initialBotId > 0L -> "chat/$initialBotId"
                    !vm.hasAnyKey() && bots.isEmpty() -> "onboarding"
                    else -> "home"
                }

                NavHost(navController = navController, startDestination = startDestination) {
                    composable("onboarding") {
                        OnboardingWizardScreen(
                            onTestConnection = { pid, url, key, model ->
                                vm.testConnection(pid, url, key, model)
                            },
                            onComplete = { preset, apiKey ->
                                vm.completeOnboarding(preset, apiKey) {
                                    navController.navigate("home") {
                                        popUpTo("onboarding") { inclusive = true }
                                    }
                                }
                            }
                        )
                    }

                    composable("home") {
                        BotsHomeScreen(
                            bots = bots,
                            groupThreads = groupThreads,
                            hasAnyKey = vm.hasAnyKey(),
                            onOpenBot = { id -> navController.navigate("chat/$id") },
                            onOpenGroup = { threadId -> navController.navigate("group/$threadId") },
                            onOpenParallel = { navController.navigate("parallel") },
                            onCreateBotInChat = {
                                vm.createConversationalBot { newBotId ->
                                    navController.navigate("chat/$newBotId")
                                }
                            },
                            onCreateBotManual = { navController.navigate("editor/0") },
                            onOpenSettings = { navController.navigate("settings") }
                        )
                    }

                    composable("parallel") {
                        ParallelCompareScreen(
                            bots = bots,
                            results = parallelResults,
                            isRunning = isSending,
                            onBack = { navController.popBackStack() },
                            onRunParallel = { ids, prompt -> vm.runParallelScenario(ids, prompt) }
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
                        val pages by vm.observePages(botId).collectAsState(initial = emptyList())
                        val tools by vm.observeTools(botId).collectAsState(initial = emptyList())
                        val auditLogs by vm.observeAuditLogs(botId).collectAsState(initial = emptyList())

                        BotChatScreen(
                            bot = bot,
                            messages = messages,
                            memories = memories,
                            routines = routines,
                            pages = pages,
                            tools = tools,
                            auditLogs = auditLogs,
                            isSending = isSending,
                            streamingText = streamingText,
                            onBack = { navController.popBackStack() },
                            onEditBot = { navController.navigate("editor/$botId") },
                            onClearChat = { vm.clearChat(botId) },
                            onOpenBrowser = { url ->
                                navController.navigate("browser/$botId?url=${Uri.encode(url)}")
                            },
                            onOpenPage = { pageId -> navController.navigate("page/$pageId") },
                            onSendMessage = { text -> vm.sendMessage(botId, text) },
                            onResolveApproval = { msg, approved -> vm.resolveApproval(msg, approved) },
                            onAddMemory = { fact -> vm.addMemory(botId, fact) },
                            onDeleteMemory = { fact -> vm.deleteMemory(fact) },
                            onSaveRoutine = { routine -> vm.saveRoutine(routine) },
                            onToggleRoutine = { routine, enabled -> vm.toggleRoutine(routine, enabled) },
                            onRunRoutineNow = { routine -> vm.runRoutineNow(routine) },
                            onDeleteRoutine = { routine -> vm.deleteRoutine(routine) },
                            onDeletePage = { page -> vm.deletePage(page) },
                            onSaveTool = { tool -> vm.saveTool(tool) },
                            onDeleteTool = { tool -> vm.deleteTool(tool) }
                        )
                    }

                    composable(
                        route = "browser/{botId}?url={url}",
                        arguments = listOf(
                            navArgument("botId") { type = NavType.LongType },
                            navArgument("url") { type = NavType.StringType; defaultValue = "https://duckduckgo.com" }
                        )
                    ) { entry ->
                        val botId = entry.arguments?.getLong("botId") ?: 0L
                        val url = entry.arguments?.getString("url") ?: "https://duckduckgo.com"
                        BotBrowserScreen(
                            botId = botId,
                            initialUrl = url,
                            onBack = { navController.popBackStack() },
                            onSendSnapshotToBot = { pageUrl, pageText ->
                                vm.sendBrowserSnapshot(botId, pageUrl, pageText)
                            },
                            onSaveTaughtRoutine = { routine -> vm.saveRoutine(routine) }
                        )
                    }

                    composable(
                        route = "page/{pageId}",
                        arguments = listOf(navArgument("pageId") { type = NavType.LongType })
                    ) { entry ->
                        val pageId = entry.arguments?.getLong("pageId") ?: 0L
                        var page by remember { mutableStateOf<BotPageEntity?>(null) }
                        LaunchedEffect(pageId) { page = vm.getPage(pageId) }
                        PageViewerScreen(page = page, onBack = { navController.popBackStack() })
                    }

                    composable(
                        route = "group/{threadId}",
                        arguments = listOf(navArgument("threadId") { type = NavType.LongType })
                    ) { entry ->
                        val threadId = entry.arguments?.getLong("threadId") ?: 0L
                        val thread by vm.observeGroupThread(threadId).collectAsState(initial = null)
                        val messages by vm.observeGroupMessages(threadId).collectAsState(initial = emptyList())
                        GroupChatScreen(
                            thread = thread,
                            messages = messages,
                            isSending = isSending,
                            onBack = { navController.popBackStack() },
                            onSendMessage = { text -> vm.sendGroupMessage(threadId, text) }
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
                        val activeProviderId = bots.firstOrNull()?.providerId ?: ProviderPresets.OPENAI.id

                        BotEditorScreen(
                            existingBot = existingBot,
                            defaultProviderId = activeProviderId,
                            onFetchModels = { pid, url -> vm.fetchModels(pid, url) },
                            onBack = { navController.popBackStack() },
                            onSave = { updated ->
                                vm.saveBot(updated) { savedId ->
                                    navController.popBackStack()
                                    if (botId == 0L) navController.navigate("chat/$savedId")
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
                            onTestConnection = { pid, url, key, model ->
                                vm.testConnection(pid, url, key, model)
                            },
                            onApplyProviderToAllBots = { preset -> vm.applyProviderToAllBots(preset) },
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
