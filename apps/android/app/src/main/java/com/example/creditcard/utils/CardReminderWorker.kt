package com.example.creditcard.utils

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.creditcard.data.DatabaseHelper
import com.example.creditcard.ui.wallet.WalletPreferences

/**
 * 离线每日卡片提醒后台任务：
 * 仅在至少一项提醒开启且拥有系统通知权限时检查本地卡片并发送不含敏感卡号/银行名的通用汇总通知；
 * 若应用当前处于锁屏状态，读取完成后立即释放并覆零内存 DEK 缓存。
 */
class CardReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val preferences = WalletPreferences.readReminderPreferences(applicationContext)
        if (!preferences.anyEnabled || !CardSystemNotifier.canNotify(applicationContext)) {
            return Result.success()
        }
        val wasLocked = SecurityLockManager.state.value.locked || SecurityLockManager.hasPassword(applicationContext)
        return try {
            val cards = DatabaseHelper(applicationContext).use { it.getAllCards() }
            if (cards.isNotEmpty()) {
                CardSystemNotifier.notifyDailySummary(applicationContext, cards, preferences = preferences)
            }
            Result.success()
        } catch (_: Exception) {
            Result.success()
        } finally {
            if (wasLocked) {
                AndroidLocalDataCipher.clearCachedKeys()
            }
        }
    }
}
