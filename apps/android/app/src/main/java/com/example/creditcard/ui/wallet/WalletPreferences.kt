package com.example.creditcard.ui.wallet

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** Presentation preferences only: never changes card timestamps or the shared SyncV4 schema. */
internal data class WalletPreferenceState(
    val isList: Boolean = false,
    val favoritesOnly: Boolean = false,
    val favorites: Set<String> = emptySet(),
    val showCardChip: Boolean = true,
    val startupReminderPopupEnabled: Boolean = false
)

internal class WalletPreferences(private val preferences: SharedPreferences) {
    var state by mutableStateOf(read())
        private set

    private fun read() = WalletPreferenceState(
        isList = preferences.getBoolean(LIST_KEY, false),
        favoritesOnly = preferences.getBoolean(ONLY_FAVORITES_KEY, false),
        // SharedPreferences owns the returned set; never mutate it.
        favorites = preferences.getStringSet(FAVORITES_KEY, emptySet()).orEmpty().toSet(),
        showCardChip = preferences.getBoolean(SHOW_CARD_CHIP_KEY, true),
        startupReminderPopupEnabled = preferences.getBoolean(STARTUP_REMINDER_POPUP_KEY, false)
    )

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null ||
            key == LIST_KEY ||
            key == FAVORITES_KEY ||
            key == ONLY_FAVORITES_KEY ||
            key == SHOW_CARD_CHIP_KEY ||
            key == STARTUP_REMINDER_POPUP_KEY
        ) {
            state = read()
        }
    }

    fun start() {
        preferences.registerOnSharedPreferenceChangeListener(listener)
        state = read()
    }

    fun stop() = preferences.unregisterOnSharedPreferenceChangeListener(listener)

    fun setFavoritesOnly(value: Boolean) {
        preferences.edit().putBoolean(ONLY_FAVORITES_KEY, value).apply()
        state = read()
    }

    fun setListMode(isList: Boolean) {
        preferences.edit().putBoolean(LIST_KEY, isList).apply()
        state = read()
    }

    fun setShowCardChip(show: Boolean) {
        preferences.edit().putBoolean(SHOW_CARD_CHIP_KEY, show).apply()
        state = read()
    }

    fun setStartupReminderPopupEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(STARTUP_REMINDER_POPUP_KEY, enabled).apply()
        state = read()
    }

    fun toggleFavorite(cardId: String) {
        if (cardId.isBlank()) return
        // Read the latest snapshot so changes from the detail screen cannot overwrite another toggle.
        val favorites = read().favorites
        val updated = if (cardId in favorites) favorites - cardId else favorites + cardId
        preferences.edit().putStringSet(FAVORITES_KEY, updated).apply()
        state = read()
    }

    companion object {
        const val ONLY_FAVORITES_KEY = "wallet_favorites_only"
        const val FILE = "card_list_preferences"
        const val LIST_KEY = "card_is_compact_view"
        const val FAVORITES_KEY = "wallet_favorite_card_ids"
        const val SHOW_CARD_CHIP_KEY = "wallet_show_card_chip"
        const val STARTUP_REMINDER_POPUP_KEY = "wallet_startup_reminder_popup_v1"
    }
}

@Composable
internal fun rememberWalletPreferences(): WalletPreferences {
    val context = LocalContext.current.applicationContext
    val preferences = remember(context) {
        WalletPreferences(context.getSharedPreferences(WalletPreferences.FILE, Context.MODE_PRIVATE))
    }
    DisposableEffect(preferences) {
        preferences.start()
        onDispose { preferences.stop() }
    }
    return preferences
}
