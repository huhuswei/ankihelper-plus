package com.bilibili.pure.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.graphics.vector.ImageVector
import com.bilibili.pure.R

sealed class Screen(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector
) {
    data object Search : Screen("search", R.string.str_nav_search, Icons.Default.Search)
    data object Profile : Screen("profile", R.string.str_nav_profile, Icons.Default.Person)
}

object Routes {
    const val DETAIL = "detail/{bvid}"
    const val PLAYER = "player/{bvid}"
    const val PLAYER_CID = "player/{bvid}/{cid}"
    const val DOWNLOAD_PLAY = "download/{bvid}/{cid}"
    const val LOGIN = "login"
    const val HISTORY = "history"
    const val CHANNEL = "channel/{mid}"
    const val FAVORITES = "favorites"
    const val FOLLOWING = "following"
    const val DOWNLOADS = "downloads"
    const val SETTINGS = "settings"
    const val NOTE = "note/{cvid}"

    fun detail(bvid: String): String {
        if (bvid.isBlank()) throw IllegalArgumentException("BVID cannot be empty")
        return "detail/$bvid"
    }
    fun note(cvid: String): String {
        return "note/$cvid"
    }
    fun player(bvid: String, cid: Long? = null): String {
        if (bvid.isBlank()) throw IllegalArgumentException("BVID cannot be empty")
        return if (cid != null) "player/$bvid/$cid" else "player/$bvid"
    }
    fun downloadPlay(bvid: String, cid: Long): String {
        if (bvid.isBlank()) throw IllegalArgumentException("BVID cannot be empty")
        return "download/$bvid/$cid"
    }
    fun channel(mid: Long) = "channel/$mid"
}

val bottomNavItems = listOf(Screen.Search, Screen.Profile)
