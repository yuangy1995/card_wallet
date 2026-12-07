package com.example.creditcard.ui.wallet

import android.content.Context
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class WalletPreferencesTest {
    private val preferences get() = RuntimeEnvironment.getApplication()
        .getSharedPreferences(WalletPreferences.FILE, Context.MODE_PRIVATE)

    @Before fun reset() { preferences.edit().clear().commit() }

    @Test fun defaultsToCardsAndShowsChip() {
        val store = WalletPreferences(preferences)
        assertFalse(store.state.isList)
        assertFalse(store.state.favoritesOnly)
        assertTrue(store.state.showCardChip)
        assertFalse(store.state.startupReminderPopupEnabled)
    }

    @Test fun startupReminderPopupPreferencePersistsAcrossRecreation() {
        val store = WalletPreferences(preferences)
        store.setStartupReminderPopupEnabled(true)
        assertTrue(WalletPreferences(preferences).state.startupReminderPopupEnabled)
        store.setStartupReminderPopupEnabled(false)
        assertFalse(WalletPreferences(preferences).state.startupReminderPopupEnabled)
    }

    @Test fun cardChipPreferencePersistsAcrossRecreation() {
        val store = WalletPreferences(preferences)
        store.setShowCardChip(false)
        assertFalse(WalletPreferences(preferences).state.showCardChip)
        store.setShowCardChip(true)
        assertTrue(WalletPreferences(preferences).state.showCardChip)
    }

    @Test fun honorsExistingListModeAndUnrelatedPreferences() {
        preferences.edit().putBoolean("card_is_compact_view", true)
            .putString("card_list_sort", "bank_asc").commit()
        val store = WalletPreferences(preferences)
        assertTrue(store.state.isList)
        store.setListMode(false)
        assertFalse(WalletPreferences(preferences).state.isList)
        assertEquals("bank_asc", preferences.getString("card_list_sort", null))
    }

    @Test fun observingScreensRefreshImmediately() {
        val home = WalletPreferences(preferences)
        val detail = WalletPreferences(preferences)
        home.start()
        try {
            detail.setFavoritesOnly(true)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            assertTrue(home.state.favoritesOnly)
        } finally { home.stop() }
    }
}
