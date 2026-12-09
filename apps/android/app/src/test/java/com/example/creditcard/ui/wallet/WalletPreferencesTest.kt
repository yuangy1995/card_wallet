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

    @Test fun independentReminderPreferencesDefaultAndMigrateLegacyDisable() {
        // 默认关闭账单提醒，开启年费与卡片过期提醒
        val fresh = WalletPreferences(preferences)
        assertEquals(ReminderPreferences(bill = false, annual = true, expiry = true), fresh.state.reminders)

        // 旧版显式关闭旧弹窗开关时，兼容迁移为三项全部关闭
        fresh.setStartupReminderPopupEnabled(false)
        assertEquals(ReminderPreferences(bill = false, annual = false, expiry = false), WalletPreferences(preferences).state.reminders)

        // 独立配置项互不干扰
        fresh.setReminderBillEnabled(true)
        fresh.setReminderExpiryEnabled(true)
        assertEquals(ReminderPreferences(bill = true, annual = false, expiry = true), WalletPreferences(preferences).state.reminders)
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
