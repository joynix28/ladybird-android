// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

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
    data object Passwords : Screen

    /** Passwords that the user should change. */
    @Serializable
    data object PasswordCheck : Screen

    /** Sites that are an exception to a setting. */
    @Serializable
    data class Sites(val list: SiteList) : Screen

    /** What the user takes to another device, or brings from another browser. */
    @Serializable
    data object Transfer : Screen

    @Serializable
    data class Settings(val page: SettingsPage = SettingsPage.Main) : Screen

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
    data object Extensions : Screen

    @Serializable
    data class Extension(val id: String) : Screen

    /** Extensions that others made. */
    @Serializable
    data object Catalogue : Screen

    @Serializable
    data class Reader(val isSpeaking: Boolean = false) : Screen

    /** A PDF, at an address that the system gives to the browser. */
    @Serializable
    data class Document(val uri: String, val name: String) : Screen

    /** Reads a code with the camera. */
    @Serializable
    data object Scan : Screen

    @Serializable
    data object Welcome : Screen
}

/** The parts of the settings. */
@Serializable
enum class SettingsPage {
    Main,
    Search,
    Tabs,
    Home,
    Customize,
    Buttons,
    Accessibility,
    Languages,
    Sites,
    Data,
    Dangers,
    Dns,
    Proxy,
    PrivateTabs,
    Downloads,
    Links,
    Trials,
    Log,
    Licenses,
}
