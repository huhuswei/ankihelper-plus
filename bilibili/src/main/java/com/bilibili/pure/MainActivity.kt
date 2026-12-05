package com.bilibili.pure

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.bilibili.pure.ui.channel.ChannelScreen
import com.bilibili.pure.ui.detail.DetailScreen
import com.bilibili.pure.ui.detail.NoteScreen
import com.bilibili.pure.ui.downloads.DownloadsScreen
import com.bilibili.pure.ui.favorites.FavoritesScreen
import com.bilibili.pure.ui.following.FollowingListScreen
import com.bilibili.pure.ui.history.HistoryScreen
import com.bilibili.pure.ui.login.LoginScreen
import com.bilibili.pure.ui.navigation.Routes
import com.bilibili.pure.ui.navigation.Screen
import com.bilibili.pure.ui.navigation.bottomNavItems
import com.bilibili.pure.ui.player.AnkihelperLookup
import com.bilibili.pure.ui.player.PlayerScreen
import com.bilibili.pure.ui.player.PlaybackSource
import com.bilibili.pure.ui.player.WordLookupRequest
import com.bilibili.pure.ui.profile.ProfileScreen
import com.bilibili.pure.ui.search.SearchScreen
import com.bilibili.pure.ui.settings.SettingsScreen
import com.bilibili.pure.ui.theme.BilibiliPureTheme
import com.bilibili.pure.ui.theme.bilibiliBackgroundColor

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val openDownloadsRequest = MutableStateFlow(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        BilibiliApp.refreshDarkTheme(this)
        setupSystemBars()
        requestNotificationPermissionIfNeeded()
        handleOpenDownloadsIntent(intent)
        setContent {
            BilibiliPureTheme {
                MainScreen(openDownloadsRequest)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 宿主设置切换后返回本页时立即跟随（本 Activity 不受 AppCompatDelegate 控制）
        BilibiliApp.refreshDarkTheme(this)
        setupSystemBars()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOpenDownloadsIntent(intent)
    }

    private fun handleOpenDownloadsIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_DOWNLOADS, false) == true) {
            openDownloadsRequest.value++
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /** 状态栏跟随 App 暗黑状态：颜色取 Compose 主题背景色，图标浅色模式=深色、深色模式=浅色。 */
    private fun setupSystemBars() {
        val night = BilibiliApp.isDarkTheme
        // 状态栏背景若不显式设置，会沿用按「系统深浅」选中的 windowBackground，与 App 设置不一致
        val background = bilibiliBackgroundColor(night)
        window.statusBarColor = background
        window.navigationBarColor = background
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !night
            isAppearanceLightNavigationBars = !night
        }
    }

    companion object {
        const val EXTRA_OPEN_DOWNLOADS = "open_downloads"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    openDownloadsRequest: StateFlow<Int> = MutableStateFlow(0)
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    // 播放页字幕选词查词统一走 ankihelper PopupActivity
    val contextForLookup = LocalContext.current
    val playerWordLookup: (WordLookupRequest) -> Unit = { req ->
        AnkihelperLookup.open(contextForLookup, req)
    }

    val openDownloadsTrigger by openDownloadsRequest.collectAsState()
    var handledOpenDownloads by remember { mutableStateOf(0) }
    LaunchedEffect(openDownloadsTrigger) {
        if (openDownloadsTrigger != handledOpenDownloads) {
            handledOpenDownloads = openDownloadsTrigger
            navController.navigate(Routes.DOWNLOADS) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    // 个人页的二级页面也保留底部导航栏：否则切换时底部栏消失、内容区高度突变，
    // 看起来就是「向上跳一下」。
    val profileSubRoutes = listOf(
        Routes.HISTORY,
        Routes.FOLLOWING,
        Routes.FAVORITES,
        Routes.DOWNLOADS,
        Routes.SETTINGS
    )
    val showBottomBar = currentDestination?.route in
        (listOf(Screen.Search.route, Screen.Profile.route) + profileSubRoutes)

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomNavItems.forEach { screen ->
                        NavigationBarItem(
                            icon = { Icon(screen.icon, contentDescription = stringResource(screen.labelRes)) },
                            label = { Text(stringResource(screen.labelRes)) },
                            // 二级页面（个人页下）仍然把「个人」标为选中
                            selected = currentDestination?.hierarchy?.any {
                                it.route == screen.route
                            } == true || (
                                screen.route == Screen.Profile.route &&
                                    currentDestination?.route in profileSubRoutes
                                ),
                            onClick = {
                                navController.navigate(screen.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Search.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Search.route) {
                SearchScreen(
                    onVideoClick = { bvid ->
                        navController.navigate(Routes.detail(bvid))
                    }
                )
            }

            composable(Screen.Profile.route) {
                ProfileScreen(
                    onLoginClick = { navController.navigate(Routes.LOGIN) },
                    onHistoryClick = { navController.navigate(Routes.HISTORY) },
                    onFavoritesClick = { navController.navigate(Routes.FAVORITES) },
                    onFollowingClick = { navController.navigate(Routes.FOLLOWING) },
                    onDownloadsClick = { navController.navigate(Routes.DOWNLOADS) },
                    onSettingsClick = { navController.navigate(Routes.SETTINGS) }
                )
            }

            composable(
                route = Routes.DETAIL,
                arguments = listOf(navArgument("bvid") { type = NavType.StringType })
            ) { backStackEntry ->
                val bvid = backStackEntry.arguments?.getString("bvid") ?: return@composable
                DetailScreen(
                    bvid = bvid,
                    onBack = { navController.popBackStack() },
                    onPlay = { b -> navController.navigate(Routes.player(b)) },
                    onUploaderClick = { mid -> navController.navigate(Routes.channel(mid)) },
                    onUserClick = { mid -> navController.navigate(Routes.channel(mid)) },
                    onCollectionVideoClick = { b -> navController.navigate(Routes.detail(b)) },
                    onPlayPage = { b, cid -> navController.navigate(Routes.player(b, cid)) },
                    onOpenNote = { cvid -> navController.navigate(Routes.note(cvid)) }
                )
            }

            composable(
                route = Routes.PLAYER,
                arguments = listOf(navArgument("bvid") { type = NavType.StringType }),
                popExitTransition = { slideOutHorizontally { it } }
            ) { backStackEntry ->
                val bvid = backStackEntry.arguments?.getString("bvid") ?: return@composable
                PlayerScreen(
                    bvid = bvid,
                    onBack = { navController.popBackStack() },
                    source = PlaybackSource.ONLINE,
                    onWordLookup = playerWordLookup
                )
            }

            composable(
                route = Routes.PLAYER_CID,
                arguments = listOf(
                    navArgument("bvid") { type = NavType.StringType },
                    navArgument("cid") { type = NavType.LongType }
                ),
                popExitTransition = { slideOutHorizontally { it } }
            ) { backStackEntry ->
                val bvid = backStackEntry.arguments?.getString("bvid") ?: return@composable
                val cid = backStackEntry.arguments?.getLong("cid") ?: 0L
                PlayerScreen(
                    bvid = bvid,
                    onBack = { navController.popBackStack() },
                    startCid = if (cid != 0L) cid else null,
                    source = PlaybackSource.ONLINE,
                    onWordLookup = playerWordLookup
                )
            }

            composable(
                route = Routes.DOWNLOAD_PLAY,
                arguments = listOf(
                    navArgument("bvid") { type = NavType.StringType },
                    navArgument("cid") { type = NavType.LongType }
                ),
                popExitTransition = { slideOutHorizontally { it } }
            ) { backStackEntry ->
                val bvid = backStackEntry.arguments?.getString("bvid") ?: return@composable
                val cid = backStackEntry.arguments?.getLong("cid") ?: 0L
                PlayerScreen(
                    bvid = bvid,
                    onBack = { navController.popBackStack() },
                    startCid = if (cid != 0L) cid else null,
                    source = PlaybackSource.LOCAL,
                    onWordLookup = playerWordLookup
                )
            }

            composable(route = Routes.LOGIN) {
                LoginScreen(
                    onBack = { navController.popBackStack() },
                    onLoginSuccess = {
                        navController.navigate(Screen.Profile.route) {
                            popUpTo(Routes.LOGIN) { inclusive = true }
                        }
                    }
                )
            }

            composable(route = Routes.HISTORY) {
                HistoryScreen(
                    onBack = { navController.popBackStack() },
                    onVideoClick = { bvid ->
                        navController.navigate(Routes.detail(bvid))
                    },
                    onNoteClick = { cvid ->
                        navController.navigate(Routes.note(cvid))
                    }
                )
            }

            composable(route = Routes.FAVORITES) {
                FavoritesScreen(
                    onBack = { navController.popBackStack() },
                    onVideoClick = { bvid ->
                        navController.navigate(Routes.detail(bvid))
                    }
                )
            }

            composable(route = Routes.FOLLOWING) {
                FollowingListScreen(
                    onBack = { navController.popBackStack() },
                    onUploaderClick = { mid ->
                        navController.navigate(Routes.channel(mid))
                    }
                )
            }

            composable(route = Routes.DOWNLOADS) {
                DownloadsScreen(
                    onBack = { navController.popBackStack() },
                    onPlay = { bvid, cid ->
                        navController.navigate(Routes.downloadPlay(bvid, cid))
                    },
                    onDetail = { bvid ->
                        navController.navigate(Routes.detail(bvid))
                    }
                )
            }

            composable(route = Routes.SETTINGS) {
                SettingsScreen(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.NOTE,
                arguments = listOf(navArgument("cvid") { type = NavType.StringType })
            ) { backStackEntry ->
                val cvid = backStackEntry.arguments?.getString("cvid") ?: return@composable
                NoteScreen(
                    cvid = cvid,
                    onBack = { navController.popBackStack() },
                    onPlay = { bvid -> navController.navigate(Routes.player(bvid)) }
                )
            }

            composable(
                route = Routes.CHANNEL,
                arguments = listOf(navArgument("mid") { type = NavType.LongType })
            ) { backStackEntry ->
                val mid = backStackEntry.arguments?.getLong("mid") ?: return@composable
                ChannelScreen(
                    mid = mid,
                    onBack = { navController.popBackStack() },
                    onVideoClick = { bvid ->
                        navController.navigate(Routes.detail(bvid))
                    }
                )
            }
        }
    }
}
