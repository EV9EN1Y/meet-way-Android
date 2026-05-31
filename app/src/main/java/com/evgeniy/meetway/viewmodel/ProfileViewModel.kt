package com.evgeniy.meetway.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.evgeniy.meetway.data.local.SecureStorage
import com.evgeniy.meetway.data.model.*
import com.evgeniy.meetway.service.CloudFunctionService
import com.evgeniy.meetway.service.FirebaseService
import com.evgeniy.meetway.service.ObjectStorageService
import com.evgeniy.meetway.ui.theme.AppColorScheme
import com.evgeniy.meetway.ui.theme.getAppColorScheme
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

class ProfileViewModel(application: Application) : AndroidViewModel(application) {

    private val TAG = "ProfileViewModel"

    // ─── Профиль ─────────────────────────────────────────────────
    private val _userProfile = MutableStateFlow(UserDataProfile())
    val userProfile: StateFlow<UserDataProfile> = _userProfile.asStateFlow()

    private val _myAvatar = MutableStateFlow<Bitmap?>(null)
    val myAvatar: StateFlow<Bitmap?> = _myAvatar.asStateFlow()

    // ─── Цели ────────────────────────────────────────────────────
    private val _cellAllInfo = MutableStateFlow<List<List<List<GoalCell>>>>(emptyList())
    val cellAllInfo: StateFlow<List<List<List<GoalCell>>>> = _cellAllInfo.asStateFlow()

    private val _items = MutableStateFlow<List<Item>>(emptyList())
    val items: StateFlow<List<Item>> = _items.asStateFlow()

    private val _arrayCells = MutableStateFlow<List<List<GoalCell>>>(emptyList())
    val arrayCells: StateFlow<List<List<GoalCell>>> = _arrayCells.asStateFlow()

    // ─── Места ──────────────────────────────────────────────────
    private val _userLocales = MutableStateFlow(LocatesUser())
    val userLocales: StateFlow<LocatesUser> = _userLocales.asStateFlow()

    // ─── Чужой профиль ──────────────────────────────────────────
    private val _alienProfile = MutableStateFlow(UserDataProfile())
    val alienProfile: StateFlow<UserDataProfile> = _alienProfile.asStateFlow()
    private val _alienCellAllInfo = MutableStateFlow<List<List<List<GoalCell>>>>(emptyList())
    val alienCellAllInfo: StateFlow<List<List<List<GoalCell>>>> = _alienCellAllInfo.asStateFlow()
    private val _alienLocales = MutableStateFlow(LocatesUser())
    val alienLocales: StateFlow<LocatesUser> = _alienLocales.asStateFlow()
    private val _alienAvatar = MutableStateFlow<Bitmap?>(null)
    val alienAvatar: StateFlow<Bitmap?> = _alienAvatar.asStateFlow()
    private val _alienWinsCount = MutableStateFlow(0)
    val alienWinsCount: StateFlow<Int> = _alienWinsCount.asStateFlow()
    private val _alienPlacesCount = MutableStateFlow(0)
    val alienPlacesCount: StateFlow<Int> = _alienPlacesCount.asStateFlow()
    private val _alienGoalsCount = MutableStateFlow(0)
    val alienGoalsCount: StateFlow<Int> = _alienGoalsCount.asStateFlow()

    // ─── Тема ────────────────────────────────────────────────────
    private val _currentThemeColor = MutableStateFlow("cyan")
    val currentThemeColor: StateFlow<String> = _currentThemeColor.asStateFlow()
    val currentTheme: AppColorScheme get() = getAppColorScheme(_currentThemeColor.value)

    // ─── Состояния ───────────────────────────────────────────────
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
    private val _myUid = MutableStateFlow("")
    val myUid: StateFlow<String> = _myUid.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    // ID чужого профиля (аналог iOS AlienidProffile)
    private val _alienUid = MutableStateFlow("")
    val alienUid: StateFlow<String> = _alienUid.asStateFlow()

    fun setAlienUid(uid: String) {
        _alienUid.value = uid
    }

    /** Загрузка чужого профиля (iOS: getUserDataWithTokenRefresh) */
    fun loadAlienUserData(uid: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            _alienUid.value = uid
            try {
                // Используем CloudFunctionService (OkHttp) — как loadUserData
                val result = CloudFunctionService.getUserData(uid)
                result.onSuccess { userData ->
                    Log.i(TAG, "✅ Данные чужого профиля загружены через CloudFunctionService для uid=$uid")
                    userData.profile?.let { profile ->
                        _alienProfile.value = profile
                        Log.i(TAG, "📦 alien profile.name=${profile.name}")
                    }
                    if (userData.cells != null) {
                        _alienCellAllInfo.value = userData.cells
                    } else {
                        _alienCellAllInfo.value = UserDataCellsInfo.defaultCellsInfo()
                    }
                    if (userData.locales != null) {
                        _alienLocales.value = LocatesUser(arrayLocateInfo = userData.locales)
                    } else {
                        _alienLocales.value = LocatesUser(arrayLocateInfo = LocatesUser.defaultLocations())
                    }
                    
                    // Подсчёт метрик (iOS: countNumbWinAndGoal)
                    _alienWinsCount.value = userData.cells?.sumOf { cat -> cat.sumOf { row -> row.count { it.numbWin > 0 } } } ?: 0
                    _alienGoalsCount.value = userData.cells?.sumOf { cat -> cat.sumOf { row -> row.count { it.numbGoal > 0 } } } ?: 0
                    _alienPlacesCount.value = userData.locales?.sumOf { it.place.size } ?: 0
                    
                    // Загрузка аватарки
                    val avatarUrl = userData.profile?.avatar
                    if (!avatarUrl.isNullOrEmpty() && avatarUrl != "ссылка на фото") {
                        val photoUuid = avatarUrl.substringAfterLast("/").removeSuffix(".jpg")
                        val avatarResult = ObjectStorageService.downloadImage(photoUuid, uid)
                        avatarResult.onSuccess { bitmap ->
                            _alienAvatar.value = bitmap
                        }
                    }
                }.onFailure { e ->
                    Log.w(TAG, "CloudFunctionService.getUserData failed: ${e.message}")
                    // Fallback на Firebase
                    val fbResult = FirebaseService.getUserData(uid)
                    fbResult.onSuccess { data ->
                        _alienProfile.value = UserDataProfile(
                            name = data["name"] as? String ?: "Пользователь",
                            nickName = data["nickName"] as? String ?: "",
                            profession = data["profession"] as? String ?: "",
                            rating = data["rating"] as? String ?: "0",
                            themeColor = data["themeColor"] as? String ?: "cyan"
                        )
                        _alienCellAllInfo.value = UserDataCellsInfo.defaultCellsInfo()
                        _alienLocales.value = LocatesUser(arrayLocateInfo = LocatesUser.defaultLocations())
                    }
                    _error.value = "Ошибка загрузки данных: ${e.message}"
                }
            } catch (e: Exception) {
                Log.e(TAG, "❌ Ошибка загрузки чужого профиля: ${e.message}", e)
                _error.value = "Ошибка загрузки данных пользователя: ${e.message}"
            }
            _isLoading.value = false
        }
    }

    // ─── Загрузка своих данных (iOS: seett) ─────────────────────

    /** Загрузка данных пользователя (iOS: seett + getUserDataWithTokenRefresh).
     * Использует CloudFunctionService (OkHttp), а не ApiService (Retrofit).
     * Причина: Retrofit добавляет trailing slash к URL, что несовместимо с Yandex Cloud Functions.
     */
    fun loadUserData(uid: String) {
        if (_myUid.value == uid && _userProfile.value.name != "Имя") return
        _myUid.value = uid
        _isLoading.value = true
        _error.value = null

        viewModelScope.launch {
            try {
                // 1. CloudFunctionService (OkHttp без Retrofit) — работает с Yandex Cloud Functions
                val result = CloudFunctionService.getUserData(uid)
                result.onSuccess { userData ->
                    Log.i(TAG, "✅ Данные загружены через CloudFunctionService для uid=$uid")
                    userData.profile?.let { profile ->
                        _userProfile.value = profile
                        _currentThemeColor.value = profile.themeColor
                        Log.i(TAG, "📦 profile.name=${profile.name}, nickName=${profile.nickName}")
                    }
                    if (userData.cells != null) {
                        _cellAllInfo.value = userData.cells
                        Log.i(TAG, "📦 cells: ${userData.cells.size} категорий")
                    } else {
                        _cellAllInfo.value = UserDataCellsInfo.defaultCellsInfo()
                    }
                    if (userData.locales != null) {
                        _userLocales.value = LocatesUser(arrayLocateInfo = userData.locales)
                    } else {
                        _userLocales.value = LocatesUser(arrayLocateInfo = LocatesUser.defaultLocations())
                    }
                    // iOS: после загрузки данных вызываем udateSearchKeys()
                    udateSearchKeys()
                }.onFailure { e ->
                    Log.w(TAG, "CloudFunctionService.getUserData failed: ${e.message}")
                    loadFromFirebaseFallback(uid)
                }

                // 2. Загружаем аватарку
                loadAvatar()
            } catch (e: Exception) {
                Log.e(TAG, "❌ Ошибка загрузки профиля: ${e.message}", e)
                _error.value = "Ошибка загрузки: ${e.message}"
                loadFromFirebaseFallback(uid)
            }
            _isLoading.value = false
        }
    }

    private suspend fun loadFromFirebaseFallback(uid: String) {
        val result = FirebaseService.getUserData(uid)
        result.onSuccess { data ->
            val profile = UserDataProfile(
                name = data["name"] as? String ?: "Имя",
                email = data["email"] as? String ?: "",
                nickName = data["nickName"] as? String ?: "",
                profession = data["profession"] as? String ?: "",
                country = data["country"] as? String ?: "",
                avatar = data["avatar"] as? String ?: "",
                rating = data["rating"] as? String ?: "0",
                language = data["language"] as? String ?: "Русский",
                statusUser = data["statusUser"] as? String ?: "",
                themeColor = data["themeColor"] as? String ?: "cyan"
            )
            _userProfile.value = profile
            _currentThemeColor.value = profile.themeColor
        }
        _cellAllInfo.value = UserDataCellsInfo.defaultCellsInfo()
        _userLocales.value = LocatesUser(arrayLocateInfo = LocatesUser.defaultLocations())
    }

    // ─── Аватар ───────────────────────────────────────────────

    fun loadAvatar() {
        val avatarStr = _userProfile.value.avatar
        if (avatarStr.isEmpty() || avatarStr == "ссылка на фото") return
        viewModelScope.launch {
            // Извлекаем photoUUID из URL или используем как есть
            val photoUuid = if (avatarStr.startsWith("http")) {
                avatarStr.substringAfterLast("/").removeSuffix(".jpg")
            } else avatarStr
            val result = ObjectStorageService.downloadImage(photoUuid, _myUid.value)
            result.onSuccess { bitmap -> _myAvatar.value = bitmap }
        }
    }

    fun updateAvatar(bitmap: Bitmap) {
        _myAvatar.value = bitmap
        viewModelScope.launch {
            val result = ObjectStorageService.uploadImage(bitmap, _myUid.value)
            result.onSuccess { url ->
                _userProfile.value = _userProfile.value.copy(avatar = url)
                saveToServer()
            }
        }
    }

    /** Обновление данных профиля (из экрана настроек, iOS: updateUserDataProfileInfo) */
    fun updateProfileData(
        nickName: String,
        name: String,
        profession: String,
        language: String,
        secondLanguage: String,
        country: String,
        placeOfResidence: String,
        themeColor: String
    ) {
        _userProfile.value = _userProfile.value.copy(
            nickName = nickName,
            name = name,
            profession = profession,
            language = language,
            secondLanguage = secondLanguage,
            country = country,
            placeOfResidence = placeOfResidence
        )
        _currentThemeColor.value = themeColor
        Log.i("ProfileViewModel", "🎨 Тема обновлена: $themeColor")
    }

    // ─── Карточки ─────────────────────────────────────────────

    fun addCard(title: String, description: String, type: String) {
        val current = _cellAllInfo.value.toMutableList()
        // iOS: добавляет НОВУЮ категорию с заголовком + 3 шага
        // Аналог: self.cellAllInfo.append([[GoalCell(title:type:)], [шаг 1], [шаг 2], [шаг 3]])
        val newCategory = listOf(
            listOf(GoalCell(
                title = title, description = description, progress = "50",
                color = _currentThemeColor.value.takeIf { it.isNotEmpty() } ?: "yellow",
                opacity = "1", url = "1qq", url2 = "2qq",
                imd = java.util.UUID.randomUUID().toString(),
                numbWin = 0, numbGoal = 0, identType = type
            )),
            listOf(GoalCell(
                title = "шаг 1", description = " way step by step", progress = "99",
                color = "yellow", opacity = "0.9",
                url = "", url2 = "ссылка на фото", imd = "5",
                numbWin = 0, numbGoal = 1, identType = ""
            )),
            listOf(GoalCell(
                title = "шаг 2", description = " step by step", progress = "98",
                color = "yellow", opacity = "0.8",
                url = "ссылка на фото", url2 = "", imd = "6",
                numbWin = 0, numbGoal = 1, identType = ""
            )),
            listOf(GoalCell(
                title = "шаг 3", description = "About way step by step", progress = "71",
                color = "yellow", opacity = "0.9",
                url = "ссылка на фото", url2 = "", imd = "7",
                numbWin = 0, numbGoal = 1, identType = ""
            ))
        )
        current.add(newCategory)
        _cellAllInfo.value = current
        Log.i(TAG, "✅ Карточка добавлена: type=$type, title=$title, всего категорий=${_cellAllInfo.value.size}")
    }

    /**
     * Добавляет ячейку в указанную колонку категории (iOS: addCell(collon:)).
     * Структура: category[row][column] где row 0 = заголовок, row 1-3 = колонки.
     */
    fun addCardByColumn(categoryIndex: Int, column: Int) {
        val current = _cellAllInfo.value.toMutableList()
        if (categoryIndex >= current.size) return
        val cat = current[categoryIndex].toMutableList()
        val cell = GoalCell(
            title = "step", description = "описание", progress = "90",
            color = "blue", opacity = "1",
            url = "q", url2 = "w", imd = java.util.UUID.randomUUID().toString(),
            numbWin = 0, numbGoal = 0, identType = ""
        )
        // Убедимся что категория имеет хотя бы header + указанную колонку
        while (cat.size <= column) {
            cat.add(mutableListOf())
        }
        cat[column] = cat[column] + cell
        current[categoryIndex] = cat
        _cellAllInfo.value = current
    }

    /**
     * Удаляет ячейку из указанной колонки категории по индексу (iOS: removeCellinRoadmap(collon:indexCell:)).
     */
    fun removeCellByColumnPosition(categoryIndex: Int, column: Int, row: Int) {
        val current = _cellAllInfo.value.toMutableList()
        if (categoryIndex >= current.size) return
        val cat = current[categoryIndex].toMutableList()
        if (column >= cat.size || row >= cat[column].size) return
        if (row == 0) return // нулевой элемент не удаляем (iOS guard)
        val rows = cat[column].toMutableList()
        rows.removeAt(row)
        cat[column] = rows
        current[categoryIndex] = cat
        _cellAllInfo.value = current
    }

    fun removeCell(id: String) {
        _cellAllInfo.value = _cellAllInfo.value.map { category ->
            category.map { row -> row.filter { it.imd != id } }
        }
    }

    fun moveCell(category: Int, from: Int, to: Int) {
        val current = _cellAllInfo.value
        if (category >= current.size) return
        val cat = current[category].toMutableList()
        if (from >= cat.size || to >= cat.size) return
        val item = cat.removeAt(from)
        cat.add(to, item)
        val newList = current.toMutableList()
        newList[category] = cat
        _cellAllInfo.value = newList
    }

    fun updateCellProgress(id: String, progress: Double) {
        _cellAllInfo.value = _cellAllInfo.value.map { category ->
            category.map { row ->
                row.map { cell ->
                    if (cell.imd == id) cell.copy(progress = progress.toInt().toString())
                    else cell
                }
            }
        }
    }

    // ─── Обновление данных (добавлено для FirstScrinScreen) ──

    fun updateStatus(newStatus: String) {
        val current = _userProfile.value
        _userProfile.value = current.copy(statusUser = newStatus)
    }

    fun updateCellTitleDescription(id: String, title: String, description: String) {
        _cellAllInfo.value = _cellAllInfo.value.map { category ->
            category.map { row ->
                row.map { cell ->
                    if (cell.imd == id) cell.copy(title = title, description = description)
                    else cell
                }
            }
        }
    }

    fun updateCellColor(id: String, color: String) {
        _cellAllInfo.value = _cellAllInfo.value.map { category ->
            category.map { row ->
                row.map { cell ->
                    if (cell.imd == id) cell.copy(color = color)
                    else cell
                }
            }
        }
    }

    fun updateCellOpacity(id: String, opacity: Float) {
        _cellAllInfo.value = _cellAllInfo.value.map { category ->
            category.map { row ->
                row.map { cell ->
                    if (cell.imd == id) cell.copy(opacity = "%.2f".format(opacity))
                    else cell
                }
            }
        }
    }

    fun updateLocales(newLocales: List<LocationInfo>) {
        _userLocales.value = _userLocales.value.copy(arrayLocateInfo = newLocales)
    }

    fun updateCellAllInfo(newCells: List<List<List<GoalCell>>>) {
        _cellAllInfo.value = newCells
    }

    fun addPlace(country: String, comment: String, placeName: String) {
        val current = _userLocales.value.arrayLocateInfo.toMutableList()
        current.add(LocationInfo(
            country = country, comment1 = comment,
            place = listOf(Place(place = placeName, comment2 = "", url1 = "", url2 = "",
                idPlace = java.util.UUID.randomUUID().toString())),
            id = java.util.UUID.randomUUID().toString()
        ))
        _userLocales.value = _userLocales.value.copy(arrayLocateInfo = current)
    }

    // ─── Места: добавление в существующую страну (iOS: addPlaseInArrayAllLocates) ──

    fun addPlaceToCountry(
        countryId: String,
        namePlace: String,
        commentPlace: String,
        url1: String,
        url2: String,
        idPlace: String
    ) {
        val current = _userLocales.value.arrayLocateInfo.toMutableList()
        val countryIndex = current.indexOfFirst { it.id == countryId }
        if (countryIndex >= 0) {
            val country = current[countryIndex]
            val updatedPlaces = country.place + Place(
                place = namePlace,
                comment2 = commentPlace,
                url1 = url1,
                url2 = url2,
                idPlace = idPlace
            )
            current[countryIndex] = country.copy(place = updatedPlaces)
            _userLocales.value = _userLocales.value.copy(arrayLocateInfo = current)
        }
    }

    // ─── Места: обновление места в стране ──

    fun updatePlaceInCountry(
        countryIndex: Int,
        placeIndex: Int,
        name: String,
        comment: String,
        url1: String? = null
    ) {
        val current = _userLocales.value.arrayLocateInfo.toMutableList()
        if (countryIndex < current.size && placeIndex < current[countryIndex].place.size) {
            val place = current[countryIndex].place[placeIndex]
            val updatedPlace = place.copy(
                place = name,
                comment2 = comment,
                url1 = url1 ?: place.url1
            )
            val places = current[countryIndex].place.toMutableList()
            places[placeIndex] = updatedPlace
            current[countryIndex] = current[countryIndex].copy(place = places)
            _userLocales.value = _userLocales.value.copy(arrayLocateInfo = current)
        }
    }

    // ─── Места: удаление места из страны ──

    fun removePlaceFromCountry(countryIndex: Int, placeIndex: Int) {
        val current = _userLocales.value.arrayLocateInfo.toMutableList()
        if (countryIndex < current.size && placeIndex < current[countryIndex].place.size) {
            val places = current[countryIndex].place.toMutableList()
            places.removeAt(placeIndex)
            current[countryIndex] = current[countryIndex].copy(place = places)
            _userLocales.value = _userLocales.value.copy(arrayLocateInfo = current)
        }
    }

    // ─── Места: перестановка (drag & drop) ──

    fun movePlaceInCountry(countryIndex: Int, fromIndex: Int, toIndex: Int) {
        val current = _userLocales.value.arrayLocateInfo.toMutableList()
        if (countryIndex < current.size) {
            val places = current[countryIndex].place.toMutableList()
            if (fromIndex in places.indices && toIndex in places.indices) {
                val item = places.removeAt(fromIndex)
                places.add(toIndex, item)
                current[countryIndex] = current[countryIndex].copy(place = places)
                _userLocales.value = _userLocales.value.copy(arrayLocateInfo = current)
            }
        }
    }

    // ─── Загрузка изображения места из ObjectStorage ──

    fun loadPlaceImage(placeId: String, url: String) {
        if (_loadedImages.value.containsKey(placeId)) return
        viewModelScope.launch {
            val photoUuid = if (url.startsWith("http")) {
                url.substringAfterLast("/").removeSuffix(".jpg")
            } else url
            val result = ObjectStorageService.downloadImage(photoUuid, _myUid.value)
            result.onSuccess { bitmap ->
                val updated = _loadedImages.value.toMutableMap()
                updated[placeId] = bitmap
                _loadedImages.value = updated
            }
        }
    }

    fun loadPlaceImageForUser(placeId: String, url: String, userId: String) {
        if (_loadedImages.value.containsKey(placeId)) return
        viewModelScope.launch {
            val photoUuid = if (url.startsWith("http")) {
                url.substringAfterLast("/").removeSuffix(".jpg")
            } else url
            val result = ObjectStorageService.downloadImage(photoUuid, userId)
            result.onSuccess { bitmap ->
                val updated = _loadedImages.value.toMutableMap()
                updated[placeId] = bitmap
                _loadedImages.value = updated
            }
        }
    }

    // ─── Загруженные изображения мест ──────────────────────────

    private val _loadedImages = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val loadedImages: StateFlow<Map<String, Bitmap>> = _loadedImages.asStateFlow()

    // ─── Подсчёты ─────────────────────────────────────────────

    fun countWins(): Int = _cellAllInfo.value.sumOf { category ->
        category.sumOf { row -> row.count { it.numbWin > 0 } }
    }
    fun countGoals(): Int = _cellAllInfo.value.sumOf { category ->
        category.sumOf { row -> row.count { it.numbGoal > 0 } }
    }
    fun countPlaces(): Int = _userLocales.value.arrayLocateInfo.sumOf { it.place.size }

    // ─── Сохранение на сервер (iOS: updateUserDataProfileInfo + updateUserCells + updateUserLocations) ──
    //
    // iOS формат (YandexDBManager.updateUserDataProfileInfo):
    // {
    //   "action": "updateUserProfile",
    //   "uid": "<uid>",
    //   "updateData": { "profileInfo": "{...JSON string...}" },
    //   "jwt": "<jwt>"
    // }
    //
    // iOS формат (YandexDBManager.updateUserCells):
    // {
    //   "action": "updateUserCells",
    //   "uid": "<uid>",
    //   "updateData": { "cellAllInfo": "[[[...]]]" },
    //   "jwt": "<jwt>"
    // }
    //
    // iOS формат (YandexDBManager.updateUserLocations):
    // {
    //   "action": "updateUserLocations",
    //   "uid": "<uid>",
    //   "updateData": { "localeUserAll": "[{...}]" },
    //   "jwt": "<jwt>"
    // }

    fun saveToServer() {
        viewModelScope.launch {
            try {
                val uid = _myUid.value
                if (uid.isEmpty()) return@launch

                Log.i("ProfileViewModel", "=== 🔍 DEBUG saveToServer (via CloudFunctionService) ===")
                Log.i("ProfileViewModel", "📱 Сохраняем данные для UID: $uid")
                Log.i("ProfileViewModel", "📦 profile.name=${_userProfile.value.name}")
                Log.i("ProfileViewModel", "📦 profile.statusUser=${_userProfile.value.statusUser}")

                val p = _userProfile.value

                // ── 1. Обновление профиля (iOS: updateUserDataProfileInfo) ──
                // iOS: action="updateUserProfile", yandexId=uid, updateData={profileInfo: JSON}
                val profileInfoDict = mapOf(
                    "name" to p.name,
                    "email" to p.email,
                    "avatar" to p.avatar,
                    "profession" to p.profession,
                    "country" to p.country,
                    "achievements" to p.achievements,
                    "rating" to p.rating,
                    "registrationDate" to p.registrationDate,
                    "spamCount" to p.spamCount,
                    "language" to p.language,
                    "themeColor" to _currentThemeColor.value,
                    "themeOpacity" to p.themeOpacity,
                    "locatesNumb" to p.locatesNumb,
                    "statusUser" to p.statusUser,
                    "nickName" to p.nickName,
                    "placeOfResidence" to p.placeOfResidence,
                    "secondLanguage" to p.secondLanguage,
                    "ratingAllInfo" to p.ratingAllInfo,
                    "countActions" to p.countActions,
                    "countComplaint" to p.countComplaint,
                    "allidComplaintUsers" to p.allidComplaintUsers,
                    "accountstatus" to p.accountStatus.value,
                    "dateChangeAccountStatus" to p.dateChangeAccountStatus,
                    "dateOfBirth" to p.dateOfBirth
                )
                Log.i("ProfileViewModel", "📤 SAVE updateUserProfile: uid=$uid")
                val profileResult = CloudFunctionService.updateUserProfile(uid, profileInfoDict)
                profileResult.onSuccess {
                    Log.i("ProfileViewModel", "✅ Профиль обновлён (updateUserProfile)")
                    // iOS: после сохранения профиля обновляем ключи поиска
                    udateSearchKeys()
                }
                profileResult.onFailure { e -> Log.e("ProfileViewModel", "❌ Ошибка updateUserProfile: ${e.message}") }

                // ── 2. Обновление ячеек/целей (iOS: updateUserCells) ──
                Log.i("ProfileViewModel", "📤 SAVE updateUserCells: uid=$uid, cells.size=${_cellAllInfo.value.size}")
                val cellsResult = CloudFunctionService.updateCellAllInfo(uid, _cellAllInfo.value)
                cellsResult.onSuccess { Log.i("ProfileViewModel", "✅ Ячейки обновлены (updateUserCells)") }
                cellsResult.onFailure { e -> Log.e("ProfileViewModel", "❌ Ошибка updateUserCells: ${e.message}") }

                // ── 3. Обновление локаций (iOS: updateUserLocations) ──
                Log.i("ProfileViewModel", "📤 SAVE updateUserLocations: uid=$uid, locales.size=${_userLocales.value.arrayLocateInfo.size}")
                val localesResult = CloudFunctionService.updateLocates(uid, _userLocales.value.arrayLocateInfo)
                localesResult.onSuccess { Log.i("ProfileViewModel", "✅ Локации обновлены (updateUserLocations)") }
                localesResult.onFailure { e -> Log.e("ProfileViewModel", "❌ Ошибка updateUserLocations: ${e.message}") }

                Log.i("ProfileViewModel", "=== END saveToServer ===")

            } catch (e: Exception) {
                Log.e("ProfileViewModel", "❌ Ошибка сохранения: ${e.message}", e)
                _error.value = "Ошибка сохранения: ${e.message}"
            }
        }
    }

    // ─── iOS: updateUserLocations (только локации) ──

    fun updateUserDataLocatesUser(completion: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                val uid = _myUid.value
                if (uid.isEmpty()) return@launch

                Log.i("ProfileViewModel", "📤 updateUserLocations via CloudFunctionService, locales.size=${_userLocales.value.arrayLocateInfo.size}")
                val result = CloudFunctionService.updateLocates(uid, _userLocales.value.arrayLocateInfo)
                result.onSuccess { completion() }
                result.onFailure { e ->
                    Log.e("ProfileViewModel", "❌ Ошибка updateUserLocations: ${e.message}")
                    _error.value = "Ошибка сохранения локаций: ${e.message}"
                }
            } catch (e: Exception) {
                Log.e("ProfileViewModel", "❌ Ошибка сохранения локаций: ${e.message}")
                _error.value = "Ошибка сохранения локаций: ${e.message}"
            }
        }
    }

    // ─── iOS: udateSearchKeys — сбор ключей для поиска ──
    /**
     * Собирает ключевые слова из профиля, ячеек и локаций, сохраняет на сервер.
     * iOS: ViewModel.udateSearchKeys() → updateUserDatakeysSearch()
     */
    fun udateSearchKeys() {
        Log.i(TAG, "🎖️ udateSearchKeys: сбор ключей для поиска")
        val keys = mutableSetOf<String>()

        // 1. Ключи из cellAllInfo (названия карточек)
        for (cat in _cellAllInfo.value) {
            for (col in cat) {
                for (cell in col) {
                    keys.addAll(processStringToWords(cell.title))
                }
            }
        }

        // 2. Ключи из локаций (страны + места)
        for (loc in _userLocales.value.arrayLocateInfo) {
            keys.add(loc.country.lowercase())
            for (place in loc.place) {
                keys.addAll(processStringToWords(place.place))
            }
        }

        // 3. Ключи из профиля
        val p = _userProfile.value
        keys.addAll(processStringToWords(p.language))
        keys.addAll(processStringToWords(p.name))
        keys.addAll(processStringToWords(p.profession))
        keys.addAll(processStringToWords(p.country))
        keys.addAll(processStringToWords(p.statusUser))
        keys.addAll(processStringToWords(p.nickName))
        keys.addAll(processStringToWords(p.placeOfResidence))
        keys.addAll(processStringToWords(p.secondLanguage))

        // Фильтр пустых
        val finalKeys = keys.filter { it.isNotEmpty() }
        Log.i(TAG, "📝 Собрано ${finalKeys.size} ключей: $finalKeys")

        // Сохраняем локально для сравнения при поиске (iOS: viewModel.keysSearch)
        com.evgeniy.meetway.ui.screens.search.SearchDataHolder.mySearchKeys = finalKeys

        // Сохраняем на сервер
        viewModelScope.launch {
            val uid = _myUid.value
            if (uid.isEmpty()) return@launch
            val result = CloudFunctionService.updateSearchKeys(uid, finalKeys)
            result.onSuccess {
                Log.i(TAG, "✅ Ключи поиска обновлены на сервере")
            }
            result.onFailure { e ->
                Log.e(TAG, "❌ Ошибка обновления ключей поиска: ${e.message}")
            }
        }
    }

    /**
     * Разбивает строку на слова в нижнем регистре.
     * iOS: processStringToWords() — trim + lowercase + filter numbers
     */
    private fun processStringToWords(input: String): List<String> {
        return input.split(" ")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() && !it.all { c -> c.isDigit() } }
    }

    /** Очистка данных чужого профиля (iOS: сброс alien данных при logout) */
    fun clearAlienData() {
        _alienProfile.value = UserDataProfile()
        _alienCellAllInfo.value = emptyList()
        _alienLocales.value = LocatesUser()
        _alienAvatar.value = null
        _alienWinsCount.value = 0
        _alienGoalsCount.value = 0
        _alienPlacesCount.value = 0
        _alienUid.value = ""
        Log.i(TAG, "🧹 Alien data cleared")
    }
}
