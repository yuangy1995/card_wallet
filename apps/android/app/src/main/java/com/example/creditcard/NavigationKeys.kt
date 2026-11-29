package com.example.creditcard

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable
import java.util.concurrent.atomic.AtomicReference

/**
 * 路由导航 Key 定义
 */
@Serializable data object Main : NavKey

@Serializable data object CardReminders : NavKey

@Serializable data class CardDetail(val cardId: String) : NavKey

@Serializable data class CardForm(
    val cardId: String? = null,
    val cardCategory: String = "credit",
    val hasPrefill: Boolean = false
) : NavKey

internal data class CardFormPrefill(
    val cardNumber: String,
    val valid: String
)

internal object CardFormPrefillStore {
    private val pending = AtomicReference<CardFormPrefill?>(null)

    fun stage(cardNumber: String, valid: String) {
        pending.set(CardFormPrefill(cardNumber = cardNumber, valid = valid))
    }

    fun consume(): CardFormPrefill? = pending.getAndSet(null)

    fun clear() {
        pending.set(null)
    }
}
