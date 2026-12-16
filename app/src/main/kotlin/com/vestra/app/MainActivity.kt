package com.vestra.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.vestra.app.di.AppContainer
import com.vestra.app.navigation.TopLevelDestination
import com.vestra.app.ui.home.HomeScreen
import com.vestra.app.ui.home.HomeViewModel
import com.vestra.app.ui.onboarding.OnboardingScreen
import com.vestra.app.ui.outfits.OutfitsScreen
import com.vestra.app.ui.outfits.OutfitsViewModel
import com.vestra.app.ui.profile.ProfileScreen
import com.vestra.app.ui.profile.ProfileViewModel
import com.vestra.app.ui.studio.StudioScreen
import com.vestra.app.ui.studio.StudioViewModel
import com.vestra.app.ui.wardrobe.WardrobeScreen
import com.vestra.app.ui.wardrobe.WardrobeViewModel
import com.vestra.core.designsystem.VestraColors
import com.vestra.core.designsystem.VestraTheme
import com.vestra.core.model.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as VestraApplication).container
        setContent {
            VestraTheme {
                VestraRootApp(container = container)
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) {
            (application as VestraApplication).container.stageBitmapCache.evictAll()
        }
    }
}

@Composable
fun VestraRootApp(container: AppContainer) {
    val preferences by container.preferencesRepository.observePreferences()
        .collectAsStateWithLifecycle(initialValue = null, context = Dispatchers.Main)
    val scope = rememberCoroutineScope()

    val currentPrefs = preferences
    if (currentPrefs == null) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }

    if (!currentPrefs.hasCompletedOnboarding) {
        OnboardingScreen(
            onFinishAsGuest = {
                scope.launch {
                    container.preferencesRepository.updatePreferences { prefs: UserPreferences ->
                        prefs.copy(
                            hasCompletedOnboarding = true,
                            privacyNoticeAcknowledged = true
                        )
                    }
                }
            }
        )
    } else {
        VestraMainShell(container = container)
    }
}

@Composable
private fun VestraMainShell(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: TopLevelDestination.HOME.route

    val homeViewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.Factory(
            profileRepository = container.profileRepository,
            wardrobeRepository = container.wardrobeRepository,
            outfitRepository = container.outfitRepository
        )
    )
    val pendingRestoreId by container.pendingOutfitRestoreId.collectAsStateWithLifecycle()

    val navigateTab: (TopLevelDestination) -> Unit = { dest ->
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = VestraColors.WarmOffWhite,
        bottomBar = {
            NavigationBar(
                containerColor = VestraColors.CleanWhite,
                contentColor = VestraColors.DeepCharcoal
            ) {
                TopLevelDestination.entries.forEach { destination ->
                    val selected = currentRoute == destination.route
                    NavigationBarItem(
                        selected = selected,
                        onClick = { navigateTab(destination) },
                        icon = {
                            Icon(
                                imageVector = destination.icon,
                                contentDescription = destination.label
                            )
                        },
                        label = {
                            Text(
                                text = destination.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = VestraColors.DeepCharcoal,
                            selectedTextColor = VestraColors.DeepCharcoal,
                            indicatorColor = VestraColors.MutedBeige,
                            unselectedIconColor = VestraColors.CharcoalMuted,
                            unselectedTextColor = VestraColors.CharcoalMuted
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopLevelDestination.HOME.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(TopLevelDestination.HOME.route) {
                HomeScreen(
                    viewModel = homeViewModel,
                    onOpenStudio = { navigateTab(TopLevelDestination.STUDIO) },
                    onOpenWardrobe = { navigateTab(TopLevelDestination.WARDROBE) },
                    onOpenProfile = { navigateTab(TopLevelDestination.PROFILE) },
                    onOpenOutfits = { navigateTab(TopLevelDestination.OUTFITS) }
                )
            }
            composable(TopLevelDestination.WARDROBE.route) {
                val wardrobeViewModel: WardrobeViewModel = viewModel(
                    factory = WardrobeViewModel.Factory(
                        wardrobeRepository = container.wardrobeRepository,
                        imageImportProcessor = container.imageImportProcessor,
                        assetFileStore = container.assetFileStore
                    )
                )
                WardrobeScreen(viewModel = wardrobeViewModel)
            }
            composable(TopLevelDestination.STUDIO.route) {
                val studioViewModel: StudioViewModel = viewModel(
                    factory = StudioViewModel.Factory(
                        profileRepository = container.profileRepository,
                        wardrobeRepository = container.wardrobeRepository,
                        outfitRepository = container.outfitRepository,
                        preferencesRepository = container.preferencesRepository,
                        bitmapCache = container.stageBitmapCache,
                        assetFileStore = container.assetFileStore,
                        imageImportProcessor = container.imageImportProcessor,
                        outfitExportService = container.outfitExportService,
                        dressingEngine = container.dressingEngine
                    )
                )
                StudioScreen(
                    viewModel = studioViewModel,
                    pendingRestoreOutfitId = pendingRestoreId,
                    onRestoreConsumed = { container.consumePendingOutfitRestore() },
                    onNavigateToProfile = { navigateTab(TopLevelDestination.PROFILE) },
                    onNavigateToWardrobe = { navigateTab(TopLevelDestination.WARDROBE) }
                )
            }
            composable(TopLevelDestination.OUTFITS.route) {
                val outfitsViewModel: OutfitsViewModel = viewModel(
                    factory = OutfitsViewModel.Factory(
                        outfitRepository = container.outfitRepository,
                        wardrobeRepository = container.wardrobeRepository,
                        profileRepository = container.profileRepository,
                        assetFileStore = container.assetFileStore,
                        outfitExportService = container.outfitExportService
                    )
                )
                OutfitsScreen(
                    viewModel = outfitsViewModel,
                    onOpenInStudio = { outfitId ->
                        container.requestOpenOutfitInStudio(outfitId)
                        navigateTab(TopLevelDestination.STUDIO)
                    },
                    onGoToStudio = { navigateTab(TopLevelDestination.STUDIO) }
                )
            }
            composable(TopLevelDestination.PROFILE.route) {
                val profileViewModel: ProfileViewModel = viewModel(
                    factory = ProfileViewModel.Factory(
                        profileRepository = container.profileRepository,
                        preferencesRepository = container.preferencesRepository,
                        imageImportProcessor = container.imageImportProcessor,
                        assetFileStore = container.assetFileStore
                    )
                )
                ProfileScreen(viewModel = profileViewModel)
            }
        }
    }
}
