package com.evgeniy.meetway.viewmodel

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * ViewModel для Registration-экрана.
 *
 * iOS аналог: VMRegistration.swift
 * ─────────────────────────────────────────────────
 * class VMRegistration: ObservableObject {
 *     @Published var showAlert: Bool = false
 *     @Published var showAlert2: Bool = false
 *     @Published var navigateToEnterAccount: Bool = false
 *
 *     func setShowAlert(_ value: Bool) { DispatchQueue.main.async { self.showAlert = value } }
 *     func setShowAlert2(_ value2: Bool) { DispatchQueue.main.async { self.showAlert2 = value2 } }
 * }
 * ─────────────────────────────────────────────────
 *
 * Управляет состояниями алертов регистрации и навигацией на EnterAccount.
 */
class VMRegistration {

    // ─── State ───────────────────────────────────────────────────

    /** iOS: showAlert — первый алерт (например, ошибка/успех) */
    private val _showAlert = MutableStateFlow(false)
    val showAlert: StateFlow<Boolean> = _showAlert.asStateFlow()

    /** iOS: showAlert2 — второй алерт (например, о несовпадении паролей) */
    private val _showAlert2 = MutableStateFlow(false)
    val showAlert2: StateFlow<Boolean> = _showAlert2.asStateFlow()

    /** iOS: navigateToEnterAccount — флаг навигации на EnterAccount */
    private val _navigateToEnterAccount = MutableStateFlow(false)
    val navigateToEnterAccount: StateFlow<Boolean> = _navigateToEnterAccount.asStateFlow()

    // ─── Setters (iOS аналоги) ──────────────────────────────────

    /**
     * iOS: func setShowAlert(_ value: Bool)
     * DispatchQueue.main.async гарантирует Main Actor.
     * В Kotlin Flow — main-safe через StateFlow.
     */
    fun setShowAlert(value: Boolean) {
        _showAlert.value = value
    }

    /**
     * iOS: func setShowAlert2(_ value2: Bool)
     */
    fun setShowAlert2(value: Boolean) {
        _showAlert2.value = value
    }

    /**
     * Установить флаг навигации на EnterAccount.
     */
    fun setNavigateToEnterAccount(value: Boolean) {
        _navigateToEnterAccount.value = value
    }

    // ─── Reset ──────────────────────────────────────────────────

    /** Сбросить все состояния */
    fun reset() {
        _showAlert.value = false
        _showAlert2.value = false
        _navigateToEnterAccount.value = false
    }
}
