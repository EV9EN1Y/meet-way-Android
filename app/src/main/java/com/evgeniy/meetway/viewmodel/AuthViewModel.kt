package com.evgeniy.meetway.viewmodel

import android.app.Application
import android.util.Base64
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.evgeniy.meetway.data.local.SecureStorage
import com.evgeniy.meetway.data.model.UserAuth
import com.evgeniy.meetway.data.model.UserDataProfile
import com.evgeniy.meetway.data.remote.ApiService
import com.evgeniy.meetway.service.CloudFunctionService
import com.evgeniy.meetway.service.FirebaseService
import com.google.gson.JsonParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * AuthViewModel — аналог части ViewModel из iOS (регистрация, логин, JWT).
 */
class AuthViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "AuthViewModel"
    }

    // ─── State ───────────────────────────────────────────────────
    private val _isLoggedIn = MutableStateFlow(false)
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    private val _currentUid = MutableStateFlow("")
    val currentUid: StateFlow<String> = _currentUid.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** USER_NOT_REGISTERED — пользователь есть в Firebase, но не в YDB */
    private val _needsRegistration = MutableStateFlow(false)
    val needsRegistration: StateFlow<Boolean> = _needsRegistration.asStateFlow()

    private val _appAlertMessage = MutableStateFlow<List<String>>(emptyList())
    val appAlertMessage: StateFlow<List<String>> = _appAlertMessage.asStateFlow()

    // Registration fields (iOS: mailRegistration, passwRegistration)
    var email: String = ""
    var password: String = ""
    var name: String = ""
    var nickName: String = ""

    // ─── Init ────────────────────────────────────────────────────
    init {
        checkSavedSession()
    }

    private fun checkSavedSession() {
        Log.i(TAG, "=== checkSavedSession ===")
        val jwt = SecureStorage.getJwt()
        if (jwt != null) {
            Log.i(TAG, "✅ Найден сохранённый JWT, восстанавливаем сессию")
            // Извлекаем yandex_id из JWT
            try {
                val parts = jwt.split(".")
                if (parts.size == 3) {
                    val payload = String(Base64.decode(parts[1], Base64.URL_SAFE))
                    val json = JsonParser.parseString(payload).asJsonObject
                    val yandexId = json.get("yandex_id")?.asString ?: json.get("sub")?.asString ?: ""
                    if (yandexId.isNotEmpty()) {
                        SecureStorage.saveMyId(yandexId)
                        _currentUid.value = yandexId
                        Log.i(TAG, "✅ yandex_id восстановлен из JWT: $yandexId")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "❌ Ошибка извлечения yandex_id из JWT: ${e.message}")
            }
            _isLoggedIn.value = true
        } else {
            Log.i(TAG, "ℹ️ Сохранённый JWT не найден")
        }
    }

    // ─── Public methods ──────────────────────────────────────────

    fun loginWithEmail(email: String, password: String) {
        _isLoading.value = true
        _error.value = null
        _needsRegistration.value = false
        viewModelScope.launch {
            val result = FirebaseService.login(email, password)
            result.onSuccess { uid ->
                _currentUid.value = uid
                SecureStorage.saveCredentials(email, password)
                val ydbCheck = CloudFunctionService.getUserData(uid)
                ydbCheck.onSuccess {
                    _isLoggedIn.value = true
                }.onFailure { e ->
                    val msg = e.message ?: ""
                    if (msg.contains("USER_NOT_REGISTERED")) {
                        _needsRegistration.value = true
                    } else {
                        _isLoggedIn.value = true
                    }
                }
            }.onFailure { e ->
                _error.value = e.message
            }
            _isLoading.value = false
        }
    }

    fun register(userData: UserAuth) {
        _isLoading.value = true
        _error.value = null
        _needsRegistration.value = false
        viewModelScope.launch {
            val result = FirebaseService.registerUser(userData)
            result.onSuccess { uid ->
                _currentUid.value = uid
                _isLoggedIn.value = true
            }.onFailure { e ->
                _error.value = e.message
            }
            _isLoading.value = false
        }
    }

    fun logout() {
        SecureStorage.clearAll()
        FirebaseService.logout()
        CloudFunctionService.logout()
        _isLoggedIn.value = false
        _currentUid.value = ""
        _needsRegistration.value = false
    }

    suspend fun loginWithYandexToken(yandexToken: String, userData: Map<String, Any> = emptyMap()) {
        _isLoading.value = true
        _error.value = null
        _needsRegistration.value = false
        try {
            val result = CloudFunctionService.loginWithYandex(yandexToken, userData)
            result.onSuccess { loginResult ->
                if (loginResult.isNotRegistered) {
                    _currentUid.value = loginResult.yandexId ?: ""
                    _needsRegistration.value = true
                    _error.value = "USER_NOT_REGISTERED: Аккаунт не зарегистрирован"
                } else if (loginResult.jwt != null) {
                    _currentUid.value = loginResult.yandexId ?: ""
                    _isLoggedIn.value = true
                }
            }.onFailure { e ->
                _error.value = e.message
            }
        } catch (e: Exception) {
            _error.value = e.message
        }
        _isLoading.value = false
    }

    fun handleYandexLogin(jwt: String) {
        SecureStorage.saveJwt(jwt)
        try {
            val parts = jwt.split(".")
            if (parts.size == 3) {
                val payload = String(Base64.decode(parts[1], Base64.URL_SAFE))
                val json = JsonParser.parseString(payload).asJsonObject
                val yandexId = json.get("yandex_id")?.asString ?: json.get("sub")?.asString ?: ""
                if (yandexId.isNotEmpty()) {
                    SecureStorage.saveMyId(yandexId)
                    _currentUid.value = yandexId
                }
            }
        } catch (_: Exception) { }
        _isLoggedIn.value = true
    }
}
