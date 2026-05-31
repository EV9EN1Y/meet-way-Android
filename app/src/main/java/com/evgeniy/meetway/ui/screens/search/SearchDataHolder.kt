package com.evgeniy.meetway.ui.screens.search

import com.evgeniy.meetway.service.CloudFunctionService
import android.graphics.Bitmap

/**
 * Хранилище результатов поиска — аналог iOS viewModel.arraySearchRezalt + viewModel.keysSearch.
 *
 * Используется для передачи данных между SearchScreen и LisAfterSearchScreen,
 * как в iOS viewModel используется как singleton для обмена данными между экранами.
 *
 * ⚠️ Thread-safe: синхронизированный доступ для избежания ConcurrentModificationException.
 */
object SearchDataHolder {
    /** ID выбранного пользователя для перехода в FirstScreenUserView */
    var selectedUserId: String = ""
    /** МОИ ключевые слова для расчёта совместимости (iOS: viewModel.keysSearch) */
    var mySearchKeys: List<String> = emptyList()
    private val lock = Any()

    private val _searchResults = mutableListOf<CloudFunctionService.SearchUserResult>()
    private val _keysSearch = mutableListOf<String>()
    private val _loadedImagesAvatarSearch = mutableMapOf<String, Bitmap>()

    val searchResults: List<CloudFunctionService.SearchUserResult>
        get() = synchronized(lock) { _searchResults.toList() }

    val keysSearch: List<String>
        get() = synchronized(lock) { _keysSearch.toList() }

    fun addResult(user: CloudFunctionService.SearchUserResult) {
        synchronized(lock) { _searchResults.add(user) }
    }

    fun addAllResults(users: List<CloudFunctionService.SearchUserResult>) {
        synchronized(lock) { _searchResults.addAll(users) }
    }

    fun clearResults() {
        synchronized(lock) { _searchResults.clear() }
    }

    fun setKeys(keys: List<String>) {
        synchronized(lock) {
            _keysSearch.clear()
            _keysSearch.addAll(keys)
        }
    }

    fun clearAll() {
        synchronized(lock) {
            _searchResults.clear()
            _keysSearch.clear()
            _loadedImagesAvatarSearch.clear()
        }
        selectedUserId = ""
        mySearchKeys = emptyList()
    }
}
