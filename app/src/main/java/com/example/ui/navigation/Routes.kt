package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object InspectorRoute

@Serializable
data object HistoryRoute

@Serializable
data object SettingsRoute

@Serializable
data object AboutRoute

@Serializable
data class VerdictDetailRoute(val fullName: String)
