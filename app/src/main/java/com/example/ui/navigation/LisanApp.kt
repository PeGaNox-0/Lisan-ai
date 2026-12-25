package com.example.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.core.common.LisanServiceLocator
import com.example.core.domain.model.ThemeMode
import com.example.feature.dictionary.DictionaryScreen
import com.example.feature.dictionary.DictionaryViewModel
import com.example.feature.documents.DocumentsScreen
import com.example.feature.documents.DocumentsViewModel
import com.example.feature.history.HistoryScreen
import com.example.feature.history.HistoryViewModel
import com.example.feature.home.HomeScreen
import com.example.feature.models.ModelsScreen
import com.example.feature.models.ModelsViewModel
import com.example.feature.settings.SettingsScreen
import com.example.feature.translator.TranslatorScreen
import com.example.feature.translator.TranslatorViewModel
import com.example.ui.components.LisanAmbientBackground
import com.example.ui.theme.LocalLisanGlassPalette

@Composable
fun LisanApp(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    navController: NavHostController = rememberNavController()
) {
    val context = LocalContext.current
    val services = remember(context) { LisanServiceLocator.getInstance(context) }

    val translatorViewModel: TranslatorViewModel = viewModel(
        factory = remember(services) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return TranslatorViewModel(
                        translationEngine = services.translationEngine,
                        terminologyRepository = services.terminologyRepository,
                        domainPipeline = services.domainPipeline,
                        historyRepository = services.historyRepository
                    ) as T
                }
            }
        }
    )

    val dictionaryViewModel: DictionaryViewModel = viewModel(
        factory = remember(services) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return DictionaryViewModel(services.roomTerminologyRepository) as T
                }
            }
        }
    )

    val historyViewModel: HistoryViewModel = viewModel(
        factory = remember(services) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HistoryViewModel(services.historyRepository) as T
                }
            }
        }
    )

    val coroutineScope = rememberCoroutineScope()
    val allHistory by remember(services) {
        services.historyRepository.allHistory
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val allGlossary by remember(services) {
        services.roomTerminologyRepository.allEntriesFlow
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val allDocuments by remember(services) {
        services.documentRepository.documentsFlow
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val recentHistory = remember(allHistory) { allHistory.take(3) }

    val modelsViewModel: ModelsViewModel = viewModel(
        factory = remember(services) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ModelsViewModel(
                        modelManager = services.modelManager,
                        onnxEngine = services.onnxTranslationEngine,
                        modelDownloader = services.modelDownloader,
                        liteRtModelManager = services.liteRtModelManager,
                        liteRtGemmaEngine = services.liteRtGemmaEngine,
                        liteRtE2bModelManager = services.liteRtE2bModelManager,
                        liteRtE2bEngine = services.liteRtE2bEngine,
                        switchingEngine = services.translationEngine
                    ) as T
                }
            }
        }
    )

    val documentsViewModel: DocumentsViewModel = viewModel(
        factory = remember(services) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return DocumentsViewModel(
                        documentRepository = services.documentRepository,
                        translationEngine = services.translationEngine,
                        overridesProvider = { translatorViewModel.uiState.value.sessionOverrides }
                    ) as T
                }
            }
        }
    )

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: LisanRoutes.HOME
    val showTopLevelNav = currentRoute in topLevelDestinations.map { it.route }
    val glass = LocalLisanGlassPalette.current

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LisanAmbientBackground {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (useRail && showTopLevelNav) {
                    NavigationRail(
                        containerColor = glass.surfaceStrong,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        topLevelDestinations.forEach { destination ->
                            val selected = currentRoute == destination.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(destination.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                                        contentDescription = stringResource(destination.labelRes)
                                    )
                                },
                                label = { Text(stringResource(destination.labelRes)) },
                                modifier = Modifier.testTag(destination.testTag)
                            )
                        }
                    }
                }

                Scaffold(
                    modifier = Modifier.weight(1f),
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        if (!useRail && showTopLevelNav) {
                            NavigationBar(
                                containerColor = glass.surfaceStrong,
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                topLevelDestinations.forEach { destination ->
                                    val selected = currentRoute == destination.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTopLevel(destination.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                                                contentDescription = stringResource(destination.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(destination.labelRes)) },
                                        modifier = Modifier.testTag(destination.testTag)
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = LisanRoutes.HOME,
                        enterTransition = { fadeIn(animationSpec = tween(220)) },
                        exitTransition = { fadeOut(animationSpec = tween(180)) }
                    ) {
                        composable(LisanRoutes.HOME) {
                            HomeScreen(
                                recentHistory = recentHistory,
                                onReopenHistory = { item ->
                                    translatorViewModel.reopenFromHistory(
                                        sourceText = item.sourceText,
                                        translatedText = item.translatedText,
                                        sourceLangCode = item.sourceLang,
                                        targetLangCode = item.targetLang,
                                        domainId = item.domain
                                    )
                                    navigateTopLevel(LisanRoutes.TRANSLATOR)
                                },
                                onLaunchTranslator = { source, target, domain ->
                                    translatorViewModel.applyQuickPreset(source, target, domain)
                                    navigateTopLevel(LisanRoutes.TRANSLATOR)
                                },
                                onOpenDocuments = { navigateTopLevel(LisanRoutes.DOCUMENTS) },
                                onOpenModels = { navController.navigate(LisanRoutes.MODELS) },
                                onOpenSettings = { navController.navigate(LisanRoutes.SETTINGS) },
                                contentPadding = innerPadding
                            )
                        }
                        composable(LisanRoutes.TRANSLATOR) {
                            TranslatorScreen(
                                viewModel = translatorViewModel,
                                onOpenModels = { navController.navigate(LisanRoutes.MODELS) },
                                contentPadding = innerPadding
                            )
                        }
                        composable(LisanRoutes.DOCUMENTS) {
                            DocumentsScreen(
                                viewModel = documentsViewModel,
                                onOpenModels = { navController.navigate(LisanRoutes.MODELS) },
                                contentPadding = innerPadding
                            )
                        }
                        composable(LisanRoutes.DICTIONARY) {
                            DictionaryScreen(
                                viewModel = dictionaryViewModel,
                                contentPadding = innerPadding
                            )
                        }
                        composable(LisanRoutes.HISTORY) {
                            HistoryScreen(
                                viewModel = historyViewModel,
                                onReopenTranslation = { item ->
                                    translatorViewModel.reopenFromHistory(
                                        sourceText = item.sourceText,
                                        translatedText = item.translatedText,
                                        sourceLangCode = item.sourceLang,
                                        targetLangCode = item.targetLang,
                                        domainId = item.domain
                                    )
                                    navigateTopLevel(LisanRoutes.TRANSLATOR)
                                },
                                contentPadding = innerPadding
                            )
                        }
                        composable(LisanRoutes.MODELS) {
                            ModelsScreen(
                                viewModel = modelsViewModel,
                                onBack = { navController.popBackStack() },
                                contentPadding = innerPadding
                            )
                        }
                        composable(LisanRoutes.SETTINGS) {
                            SettingsScreen(
                                themeMode = themeMode,
                                onThemeModeChange = onThemeModeChange,
                                onBack = { navController.popBackStack() },
                                contentPadding = innerPadding,
                                historyCount = allHistory.size,
                                glossaryCount = allGlossary.size,
                                documentCount = allDocuments.size,
                                onOpenModels = { navController.navigate(LisanRoutes.MODELS) },
                                onClearHistory = {
                                    coroutineScope.launch {
                                        services.historyRepository.clearAll()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
