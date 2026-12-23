package com.example.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R

object LisanRoutes {
    const val HOME = "home"
    const val TRANSLATOR = "translator"
    const val DOCUMENTS = "documents"
    const val DICTIONARY = "dictionary"
    const val HISTORY = "history"
    const val MODELS = "models"
    const val SETTINGS = "settings"
}

data class TopLevelDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

val topLevelDestinations = listOf(
    TopLevelDestination(
        route = LisanRoutes.HOME,
        labelRes = R.string.nav_home,
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_home_tab"
    ),
    TopLevelDestination(
        route = LisanRoutes.TRANSLATOR,
        labelRes = R.string.nav_translator,
        selectedIcon = Icons.Filled.Translate,
        unselectedIcon = Icons.Outlined.Translate,
        testTag = "nav_translator_tab"
    ),
    TopLevelDestination(
        route = LisanRoutes.DOCUMENTS,
        labelRes = R.string.nav_documents,
        selectedIcon = Icons.Filled.Description,
        unselectedIcon = Icons.Outlined.Description,
        testTag = "nav_documents_tab"
    ),
    TopLevelDestination(
        route = LisanRoutes.DICTIONARY,
        labelRes = R.string.nav_dictionary,
        selectedIcon = Icons.Filled.Book,
        unselectedIcon = Icons.Outlined.Book,
        testTag = "nav_dictionary_tab"
    ),
    TopLevelDestination(
        route = LisanRoutes.HISTORY,
        labelRes = R.string.nav_history,
        selectedIcon = Icons.Filled.History,
        unselectedIcon = Icons.Outlined.History,
        testTag = "nav_history_tab"
    )
)
