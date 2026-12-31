package com.healthstats.app.ui.m3

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.healthstats.app.R

/** Top level screens. Settings is a tab only in the wide layout (side rail). */
enum class AppTab(val outlined: ImageVector, val filled: ImageVector, @StringRes private val title: Int) {
    Summary(Icons.Outlined.Favorite, Icons.Rounded.Favorite, R.string.nav_home),
    Activities(Icons.Outlined.DirectionsRun, Icons.Rounded.DirectionsRun, R.string.nav_activities),
    Browse(Icons.Outlined.GridView, Icons.Rounded.GridView, R.string.nav_browse),
    Charts(Icons.AutoMirrored.Outlined.ShowChart, Icons.AutoMirrored.Rounded.ShowChart, R.string.nav_charts),
    Settings(Icons.Outlined.Settings, Icons.Rounded.Settings, R.string.nav_settings);

    val label: String
        @Composable get() = stringResource(title)

    companion object {
        /** Tabs shown in the bottom bar (every tab but Settings). */
        const val NARROW_COUNT = 4
    }
}
