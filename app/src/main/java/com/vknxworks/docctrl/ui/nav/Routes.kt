package com.vknxworks.docctrl.ui.nav

import kotlinx.serialization.Serializable

// Tabs
@Serializable data object RecentRoute
@Serializable data object LibraryRoute

// Opened from the profile picture: the You page, and Settings from there
@Serializable data object YouRoute
@Serializable data object SettingsRoute

/** A document: its content URI, its name, and the page to open at (-1: where you were). */
@Serializable data class ReaderRoute(val uri: String, val name: String = "", val page: Int = -1)
