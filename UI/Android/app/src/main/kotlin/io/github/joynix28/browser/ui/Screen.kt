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

    /** Where the user decides how the browser looks. */
    @Serializable
    data class Studio(val part: StudioPart = StudioPart.Themes) : Screen

    /** What the web is searched with. */
    @Serializable
    data object SearchEngines : Screen

    /** Who vouches for a site. */
    @Serializable
    data class Certificate(val host: String, val port: Int) : Screen

    /** Later versions of the browser. */
    @Serializable
    data object Updates : Screen

    /** What the user is kept from, and what sites may do. */
    @Serializable
    data object Protection : Screen

    @Serializable
    data object FilterLists : Screen

    @Serializable
    data object FilterRules : Screen

    @Serializable
    data object Reader : Screen

    @Serializable
    data object Welcome : Screen
}

/** What the user can change in the studio. */
@Serializable
enum class StudioPart { Themes, Colors, Shapes, Toolbar, Tabs, NewTab, Menu }
