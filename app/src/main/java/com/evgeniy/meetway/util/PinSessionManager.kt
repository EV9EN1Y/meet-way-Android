package com.evgeniy.meetway.util

import com.evgeniy.meetway.data.local.SecureStorage
import java.security.SecureRandom

/**
 * PIN-код для сессии — аналог iOS PinSessionManager.swift.
 * Защищает чаты/приложение при переходе в фоновый режим.
 */
object PinSessionManager {

    private const val PIN_KEY = "session_pin"
    private const val MAX_ATTEMPTS = 5
    private const val LOCKOUT_MINUTES = 5

    var isPinRequired: Boolean = false
    var isLocked: Boolean = false
    private var failedAttempts = 0
    private var lockUntil: Long = 0

    fun hasPin(): Boolean = SecureStorage.getPassphrase()?.let {
        it.length >= 4
    } ?: false

    fun setPin(pin: String) {
        if (pin.length >= 4) {
            SecureStorage.savePassphrase(pin)
        }
    }

    fun validatePin(pin: String): Boolean {
        val saved = SecureStorage.getPassphrase() ?: return false
        if (pin == saved) {
            failedAttempts = 0
            return true
        }
        failedAttempts++
        if (failedAttempts >= MAX_ATTEMPTS) {
            isLocked = true
            lockUntil = System.currentTimeMillis() + LOCKOUT_MINUTES * 60 * 1000
        }
        return false
    }

    fun isLockedOut(): Boolean {
        if (!isLocked) return false
        if (System.currentTimeMillis() > lockUntil) {
            isLocked = false
            failedAttempts = 0
            return false
        }
        return true
    }

    fun generateRandomPin(): String {
        val random = SecureRandom()
        val pin = (0..3).map { random.nextInt(10) }.joinToString("")
        setPin(pin)
        return pin
    }
}
