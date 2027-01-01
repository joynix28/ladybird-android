package io.github.joynix28.browser.ui

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** What the window shows. */
@Serializable
sealed interface Screen : NavKey {
    @Serializable
    data object Page : Screen

    /** [text] is what the field holds to start with, such as the address of the page. */
    @Serializable
    data class Address(val text: String) : Screen

    @Serializable
    data object Tabs : Screen

    @Serializable
    data object Bookmarks : Screen

    @Serializable
    data object History : Screen

    @Serializable
    data object Downloads : Screen

    @Serializable
    data object Settings : Screen

    @Serializable
    data object Reader : Screen

    @Serializable
    data object Welcome : Screen
}
