package com.evgeniy.meetway.service

import com.evgeniy.meetway.data.local.SecureStorage
import com.evgeniy.meetway.data.model.*
import com.evgeniy.meetway.data.remote.NetworkModule
import com.evgeniy.meetway.util.AppConfig
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import okhttp3.Request
import okhttp3.RequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * ПОЛНЫЙ ПОРТ YandexDBManager.swift (Swift ~4826 + JS server-side).
 *
 * Единый сервис для вызовов Yandex Cloud Functions.
 * Все запросы → POST на https://functions.yandexcloud.net/d4efavboiige7c7leqkf
 * Body: JSON с action + параметры
 *
 * Перенесено 100% функций из YandexDBManager.swift:
 * - JWT авторизация с кэшированием
 * - Yandex OAuth логин/регистрация
 * - CRUD пользователей, целей, локаций
 * - Поиск с пагинацией
 * - Посты (CRUD + реакции + пагинация)
 * - Чаты (сообщения, реакции, шифрование, пагинация)
 * - Push-уведомления
 * - Жалобы
 * - Управление аккаунтом
 */
object CloudFunctionService {

    private const val TAG = "CloudFunctionService"
    private const val BASE_URL = AppConfig.YANDEX_CLOUD_FUNCTIONS_URL
    private const val JWT_CACHE_DURATION_MS = 7200_000L // 2 часа (как в iOS)
    private const val MAX_RETRIES = 5  // как в iOS executeWithRetry

    /** Callback: вызывается когда JWT невалиден — нужно перелогиниться */
    var onJwtInvalid: (() -> Unit)? = null

    private val gson = Gson()
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        })
        .certificatePinner(NetworkModule.certificatePinner)
        .build()

    // ════════════════════════════════════════════════════════════
    // JWT CACHE (iOS: getJWTForBackground, updateJWTCache, clearJWTCache)
    // ════════════════════════════════════════════════════════════

    private var jwtMemoryCache: String? = null
    private var cacheExpiry: Long = 0

    /** Получить JWT (iOS: getJWTForBackground) */
    fun getJwtForBackground(): String? {
        if (jwtMemoryCache != null && System.currentTimeMillis() < cacheExpiry) {
            return jwtMemoryCache
        }
        val stored = SecureStorage.getJwt()
        if (stored != null && !isJwtExpired(stored)) {
            jwtMemoryCache = stored
            cacheExpiry = System.currentTimeMillis() + JWT_CACHE_DURATION_MS
            return stored
        }
        if (stored != null) return stored
        return null
    }

    /** Обновить кэш JWT (iOS: updateJWTCache) */
    fun updateJwtCache(jwt: String) {
        jwtMemoryCache = jwt
        cacheExpiry = System.currentTimeMillis() + JWT_CACHE_DURATION_MS
    }

    /** Очистить кэш JWT (iOS: clearJWTCache) */
    fun clearJwtCache() {
        jwtMemoryCache = null
        cacheExpiry = 0
    }

    /** Проверить истек ли JWT (iOS: isJWTExpired) */
    private fun isJwtExpired(jwt: String): Boolean {
        return try {
            val parts = jwt.split(".")
            if (parts.size < 2) return true
            val payload = String(android.util.Base64.decode(parts[1], android.util.Base64.URL_SAFE))
            val json = JSONObject(payload)
            val exp = json.optLong("exp", 0)
            exp > 0 && System.currentTimeMillis() / 1000 > exp
        } catch (_: Exception) { true }
    }

    /** Проверить залогинен ли пользователь (iOS: isUserLoggedIn) */
    fun isUserLoggedIn(): Boolean {
        return getJwtForBackground() != null
    }

    /** Разлогиниться (iOS: logout) */
    fun logout() {
        clearJwtCache()
        SecureStorage.clearJwt()
    }

    // ════════════════════════════════════════════════════════════
    // БАЗОВЫЙ ВЫЗОВ CLOUD FUNCTION (iOS: URLSession + dataTask)
    // ════════════════════════════════════════════════════════════

    /** Базовый вызов cloud function (iOS: URLSession dataTask с JSON) */
    private suspend fun <T> callFunction(
        params: Map<String, Any>,
        parse: (JSONObject) -> T?
    ): Result<T> = withContext(Dispatchers.IO) {
        val action = params["action"] as? String ?: "unknown"
        Log.i(TAG, "=== callFunction: $action ===")
        
        // Логируем сырой запрос (без JWT для безопасности)
        val logParams = params.toMutableMap()
        if (logParams.containsKey("jwt")) logParams["jwt"] = "***"
        Log.i(TAG, "📦 REQUEST [$action]: ${gson.toJson(logParams)}")
        
        var lastError: Exception? = null
        for (attempt in 1..MAX_RETRIES) {
            try {
                val jsonBody = gson.toJson(params)
                val request = Request.Builder()
                    .url(BASE_URL)
                    .post(RequestBody.create("application/json".toMediaType(), jsonBody))
                    .addHeader("Content-Type", "application/json")
                    .build()

                val response = client.newCall(request).execute()
                val body = response.body?.string()
                
                // Логируем сырой ответ (первые 500 символов)
                val bodyPreview = if (body != null && body.length > 500) body.take(500) + "..." else (body ?: "null")
                Log.i(TAG, "📤 RAW RESPONSE [$action] (attempt $attempt): code=${response.code}, body=$bodyPreview")

                if (response.code == 401) {
                    Log.w(TAG, "🔥 JWT INVALID [${action}] (attempt $attempt/$MAX_RETRIES)")
                    if (body != null) Log.e(TAG, "❌ ERROR BODY [$action]: $body")
                    
                    if (attempt < MAX_RETRIES) {
                        // Просто ретраим — как в iOS: несколько попыток при неудаче
                        val delay = (attempt * 500L).coerceAtMost(2000L)
                        Log.i(TAG, "⏳ Повторная попытка $action через ${delay}ms...")
                        clearJwtCache()
                        Thread.sleep(delay)
                        continue
                    }
                    
                    Log.w(TAG, "🔥 Все $MAX_RETRIES попыток исчерпаны — требуется перелогин")
                    clearJwtCache()
                    SecureStorage.clearJwt()
                    onJwtInvalid?.invoke()
                    return@withContext Result.failure(Exception("JWT_INVALID"))
                }

                if (!response.isSuccessful || body == null) {
                    lastError = Exception("HTTP ${response.code} (attempt $attempt): ${response.message}")
                    // При ошибке логируем тело полностью
                    if (body != null) Log.e(TAG, "❌ ERROR BODY [$action]: $body")
                    if (attempt < MAX_RETRIES) {
                        Thread.sleep((attempt * 1000).toLong())
                        continue
                    }
                    return@withContext Result.failure(lastError!!)
                }

                val json = JSONObject(body)
                val result = parse(json)
                if (result != null) {
                    Log.i(TAG, "✅ SUCCESS [$action] -> ${result}")
                    return@withContext Result.success(result)
                }
                lastError = Exception("Parse error (attempt $attempt): $body")
                Log.e(TAG, "❌ PARSE ERROR [$action]: $body")
            } catch (e: Exception) {
                Log.i(TAG, "📤 RAW RESPONSE [$action] (attempt $attempt): ${e.message}")
                Log.e(TAG, "❌ callFunction [$action] exception (attempt $attempt): ${e.message}")
                lastError = e
                if (attempt < MAX_RETRIES) {
                    Thread.sleep((attempt * 1000).toLong())
                }
            }
        }
        Log.e(TAG, "❌ callFunction [$action] exhausted after $MAX_RETRIES attempts")
        Result.failure(lastError ?: Exception("Max retries exceeded"))
    }

    // ════════════════════════════════════════════════════════════
    // 1. YANDEX OAUTH + JWT АВТОРИЗАЦИЯ
    // iOS: loginWithYandex, registerUserWithYandex, exchangeYandexTokenForJWT
    // ════════════════════════════════════════════════════════════

    /**
     * Вход через Яндекс OAuth (iOS: loginWithYandex).
     * @param yandexToken токен от YandexLoginSDK
     * @param userData минимальные данные (email, name)
     * @return Result с yandexId или ошибкой USER_NOT_REGISTERED
     */
    suspend fun loginWithYandex(
        yandexToken: String,
        userData: Map<String, Any> = emptyMap()
    ): Result<LoginResult> {
        Log.i(TAG, "=== loginWithYandex ===")
        Log.i(TAG, "📤 Параметры: yandexToken=${yandexToken.take(20)}..., userData.size=${userData.size}")
        return callFunction(
            mapOf("yandexToken" to yandexToken, "userData" to userData, "action" to "login")
        ) { json ->
            if (json.optBoolean("success")) {
                val jwt = json.optString("jwt")
                val yandexId = json.optString("yandexId")
                if (jwt.isNotEmpty() && yandexId.isNotEmpty()) {
                    SecureStorage.saveJwt(jwt)
                    jwtMemoryCache = jwt
                    cacheExpiry = System.currentTimeMillis() + JWT_CACHE_DURATION_MS
                    LoginResult(
                        yandexId = yandexId,
                        jwt = jwt
                    )
                } else null
            } else {
                val error = json.optString("error", "")
                if (error.contains("USER_NOT_REGISTERED")) {
                    // iOS: userInfo.id всегда доступен (из Яндекс SDK), Android пробует из ответа сервера
                    val yandexId = json.optString("yandexId", json.optString("yandex_id", ""))
                    LoginResult(yandexId = yandexId, jwt = null, isNotRegistered = true)
                } else null
            }
        }
    }

    /**
     * Регистрация через Яндекс OAuth (iOS: registerUserWithYandex).
     * iOS создаёт полный userData через prepareUserDataForYDB() — дублируем здесь.
     * iOS НЕ отправляет action (старый формат без action для регистрации).
     */
    suspend fun registerWithYandex(
        yandexToken: String,
        name: String,
        email: String,
        nickName: String,
        userData: Map<String, Any> = emptyMap()
    ): Result<RegisterResult> {
        Log.i(TAG, "=== registerWithYandex ===")
        Log.i(TAG, "📤 Параметры: name=\"$name\", email=\"$email\", nickName=\"$nickName\"")

        val currentDateString = java.text.SimpleDateFormat(
            "yyyy-MM-dd HH:mm:ss Z", java.util.Locale.US
        ).format(java.util.Date())

        val defaultProfile = UserDataProfile(
            name = name,
            email = email,
            nickName = nickName
        )
        val cellInfo = UserDataCellsInfo().arrayAllCellsInfo
        val locatesInfo = LocatesUser().arrayLocateInfo

        // Сериализация ячеек (iOS: JSONEncoder.encode + String)
        val cellsJson = try { gson.toJson(cellInfo) } catch (e: Exception) { "[]" }

        // Сериализация локаций (iOS: JSONEncoder.encode + String)
        val locatesJson = try { gson.toJson(locatesInfo) } catch (e: Exception) { "[]" }

        // ProfileInfo map — все 27 полей из iOS prepareUserDataForYDB (UserDataProfile)
        val profileInfoMap = mapOf<String, Any>(
            "email" to email,
            "name" to name,
            "name_lowercase" to name.lowercase(),
            "achievements" to defaultProfile.achievements,
            "avatar" to defaultProfile.avatar,
            "country" to defaultProfile.country,
            "language" to defaultProfile.language,
            "locatesNumb" to defaultProfile.locatesNumb,
            "profession" to defaultProfile.profession,
            "rating" to defaultProfile.rating,
            "registrationDate" to currentDateString,
            "spamCount" to defaultProfile.spamCount,
            "themeColor" to defaultProfile.themeColor,
            "themeOpacity" to defaultProfile.themeOpacity,
            "statusUser" to defaultProfile.statusUser,
            "nickName" to nickName,
            "placeOfResidence" to defaultProfile.placeOfResidence,
            "secondLanguage" to defaultProfile.secondLanguage,
            "ratingAllInfo" to defaultProfile.ratingAllInfo,
            "countActions" to defaultProfile.countActions,
            "countComplaint" to defaultProfile.countComplaint,
            "allidComplaintUsers" to defaultProfile.allidComplaintUsers,
            "accountstatus" to defaultProfile.accountStatus.value,
            "dateChangeAccountStatus" to currentDateString,
            "dateOfBirth" to defaultProfile.dateOfBirth
        )

        val profileInfoStr = try { gson.toJson(profileInfoMap) } catch (e: Exception) { "{}" }

        // searchKeywords (iOS: все поля для поиска)
        val searchKeywords = listOf(
            name.lowercase(),
            nickName.lowercase(),
            defaultProfile.country.lowercase(),
            defaultProfile.profession.lowercase(),
            defaultProfile.rating.lowercase(),
            defaultProfile.language.lowercase(),
            defaultProfile.placeOfResidence.lowercase(),
            defaultProfile.secondLanguage.lowercase(),
            defaultProfile.accountStatus.value.lowercase(),
            defaultProfile.dateOfBirth.lowercase()
        ).joinToString(" ")

        val requestUserData = mapOf<String, Any>(
            "email" to email,
            "name" to name,
            "name_lowercase" to name.lowercase(),
            "date" to currentDateString,
            "isValid" to true,
            "profileInfo" to profileInfoStr,
            "cellAllInfo" to cellsJson,
            "localeUserAll" to locatesJson,
            "searchKeywords" to searchKeywords
        )

        return callFunction(
            mapOf("yandexToken" to yandexToken, "userData" to requestUserData)
        ) { json ->
            if (json.optBoolean("success")) {
                val jwt = json.optString("jwt")
                val yandexId = json.optString("yandexId")
                if (jwt.isNotEmpty() && yandexId.isNotEmpty()) {
                    SecureStorage.saveJwt(jwt)
                    jwtMemoryCache = jwt
                    cacheExpiry = System.currentTimeMillis() + JWT_CACHE_DURATION_MS
                    RegisterResult(yandexId = yandexId, jwt = jwt)
                } else null
            } else null
        }
    }

    /**
     * Обмен Yandex токена на JWT (iOS: exchangeYandexTokenForJWT).
     * Поддерживает разные action: "login", "register", "exchangeToken"
     */
    suspend fun exchangeYandexToken(
        yandexToken: String,
        userData: Map<String, Any> = emptyMap(),
        action: String = "exchangeToken"
    ): Result<String> {
        return callFunction(
            mapOf("yandexToken" to yandexToken, "userData" to userData, "action" to action)
        ) { json ->
            if (json.optBoolean("success")) {
                val jwt = json.optString("jwt")
                if (jwt.isNotEmpty()) {
                    SecureStorage.saveJwt(jwt)
                    jwtMemoryCache = jwt
                    cacheExpiry = System.currentTimeMillis() + JWT_CACHE_DURATION_MS
                    jwt
                } else null
            } else null
        }
    }

    /** Проверить уникальность никнейма (iOS: checkUniqueNickname).
     * iOS не требует JWT — любой может проверить никнейм до регистрации.
     * iOS отправляет: action="checkNickname", nickname="..." — без JWT.
     */
    suspend fun checkNickname(nickname: String): Result<Boolean> {
        Log.i(TAG, "=== checkNickname ===")
        Log.i(TAG, "📤 Параметры: nickname=" + nickname)
        // iOS: НЕТ JWT — это публичная проверка (как в checkUniqueNickname)
        return callFunction(
            mapOf("action" to "checkNickname", "nickname" to nickname)
        ) { json ->
            // Сервер возвращает { "success": true, "message": "..." } если свободен
            // iOS: completion(Bool, String) — success флаг + message
            if (json.has("success")) {
                json.optBoolean("success", false)
            } else if (json.has("isAvailable")) {
                json.optBoolean("isAvailable", false)
            } else null
        }
    }

    /** Force clean login (iOS: forceCleanLogin) */
    suspend fun forceCleanLogin(): Result<String> {
        Log.i(TAG, "=== forceCleanLogin ===")
        clearJwtCache()
        SecureStorage.clearJwt()
        return Result.success("Cleaned")
    }

    // ════════════════════════════════════════════════════════════
    // 2. ПОЛЬЗОВАТЕЛЬ (iOS: callGetUserDataFunction, updateUserData*)
    // ════════════════════════════════════════════════════════════

    /**
     * Получить данные пользователя (iOS: callGetUserDataFunction + parseUserDataFromYDB).
     * Автоматически обновляет JWT если истек (iOS: getUserDataWithTokenRefresh)
     */
    suspend fun getUserData(yandexId: String): Result<UserProfileData> {
        Log.i(TAG, "=== getUserData ===")
        Log.i(TAG, "📤 Параметры: yandexId=\"$yandexId\"")
        val jwt = getJwtForBackground()
        if (jwt == null) {
            Log.e(TAG, "❌ getUserData: Нет JWT")
            return Result.failure(Exception("No JWT"))
        }
        return callFunction(
            mapOf("action" to "getUserData", "yandexId" to yandexId, "jwt" to jwt)
        ) { json -> parseUserProfile(json) }
    }

    /** Обновление профиля (iOS: updateUserDataProfileInfo) */
    suspend fun updateUserProfile(
        yandexId: String,
        profileInfo: Map<String, Any>
    ): Result<Boolean> {
        Log.i(TAG, "=== updateUserProfile ===")
        Log.i(TAG, "📤 Параметры: yandexId=" + yandexId)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf(
                "action" to "updateUserProfile",
                "yandexId" to yandexId,
                "jwt" to jwt,
                "updateData" to mapOf("profileInfo" to gson.toJson(profileInfo))
            )
        ) { json -> json.optBoolean("success") }
    }

    /** Обновление целей/ячеек (iOS: updateUserDataCellAllInfo) */
    suspend fun updateCellAllInfo(
        yandexId: String,
        cellData: List<List<List<GoalCell>>>
    ): Result<Boolean> {
        Log.i(TAG, "=== updateCellAllInfo ===")
        Log.i(TAG, "📤 Параметры: yandexId=" + yandexId + ", cellData.size=" + cellData.size)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        val cellsJson = gson.toJson(cellData)
        return callFunction(
            mapOf(
                "action" to "updateUserCells",
                "yandexId" to yandexId,
                "jwt" to jwt,
                "updateData" to mapOf("cellAllInfo" to cellsJson)
            )
        ) { json -> json.optBoolean("success") }
    }

    /** Обновление мест (iOS: updateUserDataLocatesUser) */
    suspend fun updateLocates(
        yandexId: String,
        locatesData: List<LocationInfo>
    ): Result<Boolean> {
        Log.i(TAG, "=== updateLocates ===")
        Log.i(TAG, "📤 Параметры: yandexId=" + yandexId + ", locatesData.size=" + locatesData.size)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        val locatesJson = gson.toJson(locatesData)
        return callFunction(
            mapOf(
                "action" to "updateUserLocations",
                "yandexId" to yandexId,
                "jwt" to jwt,
                "updateData" to mapOf("localeUserAll" to locatesJson)
            )
        ) { json -> json.optBoolean("success") }
    }

    /**
     * Обновление ключей поиска (iOS: updateUserDatakeysSearch).
     * Обновляет search_keywords в YDB для поиска пользователей
     */
    suspend fun updateSearchKeys(
        yandexId: String,
        keys: List<String>
    ): Result<Boolean> {
        Log.i(TAG, "=== updateSearchKeys ===")
        Log.i(TAG, "📤 Параметры: yandexId=" + yandexId + ", keys=" + keys.joinToString(", "))
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        val keysStr = keys.joinToString(" ")
        return callFunction(
            mapOf(
                "action" to "updateUserSearchKeywords",
                "yandexId" to yandexId,
                "jwt" to jwt,
                "updateData" to mapOf("searchKeywords" to keysStr)
            )
        ) { json -> json.optBoolean("success") }
    }

    /**
     * Обновление рейтинга (iOS: updateRatingAllInfo).
     * Обновляет rating и ratingAllInfo в профиле пользователя
     */
    suspend fun updateRating(
        yandexId: String,
        newRating: String,
        ratingData: Map<String, String>
    ): Result<Boolean> {
        Log.i(TAG, "=== updateRating ===")
        Log.i(TAG, "📤 Параметры: yandexId=" + yandexId + ", newRating=" + newRating)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf(
                "action" to "updateUserRating",
                "yandexId" to yandexId,
                "jwt" to jwt,
                "updateData" to mapOf(
                    "profileInfo" to gson.toJson(
                        mapOf("rating" to newRating, "ratingAllInfo" to ratingData)
                    )
                )
            )
        ) { json -> json.optBoolean("success") }
    }

    /**
     * Обновление счетчика действий (iOS: updateCountActions).
     * Увеличивает countActions пользователя
     */
    suspend fun updateCountActions(
        yandexId: String,
        count: Int
    ): Result<Boolean> {
        Log.i(TAG, "=== updateCountActions ===")
        Log.i(TAG, "📤 Параметры: yandexId=" + yandexId + ", count=" + count)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf(
                "action" to "updateUserActions",
                "yandexId" to yandexId,
                "jwt" to jwt,
                "updateData" to mapOf("countActions" to count)
            )
        ) { json -> json.optBoolean("success") }
    }

    // ════════════════════════════════════════════════════════════
    // 3. ПОИСК ПОЛЬЗОВАТЕЛЕЙ
    // iOS: searchUsersByMultipleKeywords + parseSearchResults + sortUsersByRelevance
    // ════════════════════════════════════════════════════════════

    /**
     * Поиск пользователей по ключевым словам (iOS: searchUsersByMultipleKeywords).
     * С сортировкой по релевантности и пагинацией
     */
    suspend fun searchUsers(
        keywords: List<String>,
        limit: Int = 15,
        offset: Int = 0,
        myKeys: List<String> = emptyList()
    ): Result<List<SearchUserResult>> {
        Log.i(TAG, "=== searchUsers ===")
        Log.i(TAG, "📤 Параметры: keywords=" + keywords.joinToString(", ") + ", limit=" + limit + ", offset=" + offset)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf(
                "action" to "searchUsers",
                "keywords" to keywords,
                "jwt" to jwt,
                "limit" to limit,
                "offset" to offset
            )
        ) { json ->
            val arr = json.optJSONArray("users") ?: return@callFunction emptyList()
            (0 until arr.length()).mapNotNull { i ->
                val u = arr.optJSONObject(i) ?: return@mapNotNull null
                // 🐛 DEBUG: все ключи сервера для каждого пользователя
                val rawKeys = u.names()?.let { names ->
                    (0 until names.length()).map { names.optString(it) }.joinToString(", ")
                } ?: "(none)"
                Log.i(TAG, "🔍 RAW user #$i keys: $rawKeys")
                val countRaw = u.optInt("countRelevantToMyKeys", Int.MIN_VALUE)
                Log.i(TAG, "  → countRelevantToMyKeys raw value: $countRaw (found=${u.has("countRelevantToMyKeys")})")
                Log.i(TAG, "  → search_keywords: ${u.optString("search_keywords", "(empty)")}")
                
                // Парсим profile_info (JSON строка) для получения деталей профиля
                val profileStr = u.optString("profile_info", "")
                val profileObj = try {
                    org.json.JSONObject(profileStr)
                } catch (e: Exception) {
                    null
                }
                val searchKeywordsStr = u.optString("search_keywords", "").lowercase()
                // Парсим search_keywords в отдельные слова
                val userWords = parseSearchKeywords(searchKeywordsStr)
                
                // iOS: countCoincidence — intersection моих ключей с ключами юзера
                val myKeySet = myKeys.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
                val theirKeySet = userWords.toSet()
                val countIntersection = if (myKeySet.isNotEmpty() && theirKeySet.isNotEmpty()) {
                    myKeySet.intersect(theirKeySet).size
                } else 0
                val countRelevantPercent = if (myKeySet.isNotEmpty()) {
                    (countIntersection * 100) / myKeySet.size
                } else 0
                
                SearchUserResult(
                    id = u.optString("uid"),
                    yandexId = u.optString("yandex_id"),
                    name = u.optString("name"),
                    profession = profileObj?.optString("profession", "") ?: "",
                    profession2 = u.optString("profession2", ""),
                    avatarURL = profileObj?.optString("avatar", "") ?: "",
                    country = profileObj?.optString("country", "") ?: "",
                    language = profileObj?.optString("language", "") ?: "",
                    nickName = profileObj?.optString("nickName", "") ?: "",
                    rating = profileObj?.optString("rating", "0") ?: "0",
                    ratingAllInfo = parseStringMap(u.optJSONObject("ratingAllInfo")),
                    countRelevant = countRelevantPercent,
                    countRelClear = countIntersection
                )
            }
        }
    }
    
    /**
     * Парсит search_keywords строку в список слов (как в iOS processStringToWords).
     */
    private fun parseSearchKeywords(input: String): List<String> {
        return input.split(" ", ",", ".", "!", "?", "(", ")", "-", "+", "/", "\n")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() && it.length > 1 && !it.all { c -> c.isDigit() } }
    }

    data class SearchUserResult(
        val id: String,
        val yandexId: String = "", // yandex_id для запроса профиля (iOS: person.id = yandex_id)
        val name: String = "",
        val profession: String = "",
        val profession2: String = "",
        val avatarURL: String = "",
        val country: String = "",
        val language: String = "",
        val nickName: String = "",
        val rating: String = "0",
        val ratingAllInfo: Map<String, String> = emptyMap(),
        val countRelevant: Int = 0,
        val countRelClear: Int = 0
    )

    // ════════════════════════════════════════════════════════════
    // 4. ПОСТЫ (iOS: full CRUD + реакции + пагинация)
    // ════════════════════════════════════════════════════════════

    /** Добавить пост (iOS: addPost) */
    suspend fun addPost(
        postData: Map<String, Any>,
        tableName: String = "postAchivementsData"
    ): Result<String> {
        Log.i(TAG, "=== addPost ===")
        Log.i(TAG, "📤 Параметры: tableName=\"$tableName\", postData.size=${postData.size}")
        val jwt = getJwtForBackground()
        if (jwt == null) {
            Log.e(TAG, "❌ addPost: Нет JWT")
            return Result.failure(Exception("No JWT"))
        }
        return callFunction(
            mapOf(
                "action" to "addPost",
                "tableName" to tableName,
                "postData" to postData,
                "jwt" to jwt
            )
        ) { json -> json.optString("postId").takeIf { it.isNotEmpty() } }
    }

    /**
     * Обновить пост (iOS: updatePost).
     * Обновляет существующий пост в YDB
     */
    suspend fun updatePost(
        tableName: String,
        postId: String,
        updateData: Map<String, Any>
    ): Result<Boolean> {
        Log.i(TAG, "=== updatePost ===")
        Log.i(TAG, "📤 Параметры: tableName=" + tableName + ", postId=" + postId)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf(
                "action" to "updatePost",
                "tableName" to tableName,
                "postId" to postId,
                "updateData" to updateData,
                "jwt" to jwt
            )
        ) { json -> json.optBoolean("success") }
    }

    /** Поиск постов по типу (iOS: searchPostsByType) */
    suspend fun searchPostsByType(
        tableName: String = "postAchivementsData",
        typePost: String
    ): Result<List<Map<String, Any>>> {
        Log.i(TAG, "=== searchPostsByType ===")
        Log.i(TAG, "📤 Параметры: tableName=" + tableName + ", typePost=" + typePost)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf(
                "action" to "searchPostsByType",
                "tableName" to tableName,
                "typePost" to typePost,
                "jwt" to jwt
            )
        ) { json ->
            val arr = json.optJSONArray("posts") ?: return@callFunction emptyList()
            parseJsonArrayToMaps(arr)
        }
    }

    /**
     * Обработка реакции пользователя (iOS: handleUserReaction).
     * Ставит/убирает лайк, обновляет счетчик
     */
    suspend fun handleUserReaction(
        tableName: String,
        postId: String
    ): Result<ReactionResult> {
        Log.i(TAG, "=== handleUserReaction ===")
        Log.i(TAG, "📤 Параметры: tableName=" + tableName + ", postId=" + postId)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf(
                "action" to "handleUserReaction",
                "tableName" to tableName,
                "postId" to postId,
                "jwt" to jwt
            )
        ) { json ->
            if (json.optBoolean("success")) {
                val data = json.optJSONObject("data")
                ReactionResult(
                    newCount = data?.optInt("newCount", 0) ?: 0,
                    userAction = data?.optString("userAction", "") ?: "",
                    reactions = parseStringMap(data?.optJSONObject("reactions"))
                )
            } else null
        }
    }

    data class ReactionResult(
        val newCount: Int = 0,
        val userAction: String = "",
        val reactions: Map<String, String> = emptyMap()
    )

    /**
     * Получить посты с пагинацией (iOS: fetchPostsWithPagination).
     * Использует lastDocument для курсорной пагинации
     */
    suspend fun fetchPostsWithPagination(
        tableName: String = "postAchivementsData",
        limit: Int = 5,
        offset: Int = 0
    ): Result<List<Map<String, Any>>> {
        Log.i(TAG, "=== fetchPostsWithPagination ===")
        Log.i(TAG, "📤 Параметры: tableName=" + tableName + ", limit=" + limit + ", offset=" + offset)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf(
                "action" to "fetchPostsWithPagination",
                "tableName" to tableName,
                "limit" to limit,
                "offset" to offset,
                "jwt" to jwt
            )
        ) { json ->
            val arr = json.optJSONArray("posts") ?: return@callFunction emptyList()
            parseJsonArrayToMaps(arr)
        }
    }

    /** Удалить пост (iOS: deletePost) */
    suspend fun deletePost(
        tableName: String,
        postId: String
    ): Result<Boolean> {
        Log.i(TAG, "=== deletePost ===")
        Log.i(TAG, "📤 Параметры: tableName=" + tableName + ", postId=" + postId)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf(
                "action" to "deletePost",
                "tableName" to tableName,
                "postId" to postId,
                "jwt" to jwt
            )
        ) { json -> json.optBoolean("success") }
    }

    /** Поиск постов по автору (iOS: findPostsByAuthor) */
    suspend fun findPostsByAuthor(
        tableName: String,
        authorId: String
    ): Result<List<Map<String, Any>>> {
        Log.i(TAG, "=== findPostsByAuthor ===")
        Log.i(TAG, "📤 Параметры: tableName=" + tableName + ", authorId=" + authorId)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf(
                "action" to "findPostsByAuthor",
                "tableName" to tableName,
                "authorId" to authorId,
                "jwt" to jwt
            )
        ) { json ->
            val arr = json.optJSONArray("posts") ?: return@callFunction emptyList()
            parseJsonArrayToMaps(arr)
        }
    }

    /** Получить пост по ID (iOS: getPostById) */
    suspend fun getPostById(
        tableName: String,
        postId: String
    ): Result<Map<String, Any>?> {
        Log.i(TAG, "=== getPostById ===")
        Log.i(TAG, "📤 Параметры: tableName=" + tableName + ", postId=" + postId)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf(
                "action" to "getPostById",
                "tableName" to tableName,
                "postId" to postId,
                "jwt" to jwt
            )
        ) { json ->
            json.optJSONObject("post")?.let { parseJsonObjectToMap(it) }
        }
    }

    /**
     * Получить алерт для всех пользователей (iOS: getPostById → loadAppAlert).
     * Проверяет наличие глобального сообщения в приложении
     */
    suspend fun getAppAlert(): Result<List<String>> {
        Log.i(TAG, "=== getAppAlert ===")
        return callFunction(mapOf("action" to "loadAppAlert")) { json ->
            val arr = json.optJSONArray("alert") ?: return@callFunction null
            (0 until arr.length()).map { arr.optString(it) }
        }
    }

    // ════════════════════════════════════════════════════════════
    // 5. ЧАТЫ (iOS: getEncryptedMessages, sendEncryptedMessageToChat, ...)
    // ════════════════════════════════════════════════════════════

    /** Получить чаты пользователя (iOS: getUserChats) */
    suspend fun getUserChats(): Result<List<Map<String, Any>>> {
        Log.i(TAG, "=== getUserChats ===")
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf("action" to "getUserChats", "jwt" to jwt)
        ) { json ->
            val arr = json.optJSONArray("chats") ?: return@callFunction emptyList()
            parseJsonArrayToMaps(arr)
        }
    }

    /**
     * Получить чаты с превью (iOS: getUserChatsWithPreview).
     * Возвращает чаты с последними сообщениями
     */
    suspend fun getUserChatsWithPreview(): Result<List<Map<String, Any>>> {
        Log.i(TAG, "=== getUserChatsWithPreview ===")
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf("action" to "getUserChatsWithPreview", "jwt" to jwt)
        ) { json ->
            val arr = json.optJSONArray("chats") ?: return@callFunction emptyList()
            parseJsonArrayToMaps(arr)
        }
    }

    /**
     * Получить сообщения чата (iOS: getEncryptedMessages).
     * Возвращает сообщения с шифрованием
     */
    suspend fun getMessages(
        chatId: String,
        limit: Int = 50,
        offset: Int = 0
    ): Result<List<Map<String, Any>>> {
        Log.i(TAG, "=== getMessages ===")
        Log.i(TAG, "📤 Параметры: chatId=" + chatId + ", limit=" + limit + ", offset=" + offset)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf(
                "action" to "getChatMessages",
                "chatId" to chatId,
                "jwt" to jwt,
                "limit" to limit,
                "offset" to offset
            )
        ) { json ->
            val arr = json.optJSONArray("messages") ?: return@callFunction emptyList()
            parseJsonArrayToMaps(arr)
        }
    }

    /**
     * Получить сообщения с пагинацией (iOS: getEncryptedMessagesWithPagination).
     * С поддержкой курсора
     */
    suspend fun getMessagesWithPagination(
        chatId: String,
        limit: Int = 50,
        offset: Int = 0
    ): Result<Pair<List<Map<String, Any>>, Int?>> {
        Log.i(TAG, "=== getMessagesWithPagination ===")
        Log.i(TAG, "📤 Параметры: chatId=" + chatId + ", limit=" + limit + ", offset=" + offset)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf(
                "action" to "getMessagesWithPagination",
                "chatId" to chatId,
                "jwt" to jwt,
                "limit" to limit,
                "offset" to offset
            )
        ) { json ->
            val arr = json.optJSONArray("messages") ?: return@callFunction null
            val messages = parseJsonArrayToMaps(arr)
            val nextOffset = json.optInt("nextOffset", -1).takeIf { it >= 0 }
            Pair(messages, nextOffset)
        }
    }

    /**
     * Легковесное обновление чата (iOS: refreshChatLightweight).
     * Загружает только новые сообщения без полной перезагрузки
     */
    suspend fun refreshChatLightweight(
        chatId: String,
        lastMessageId: String? = null
    ): Result<List<Map<String, Any>>> {
        Log.i(TAG, "=== refreshChatLightweight ===")
        Log.i(TAG, "📤 Параметры: chatId=" + chatId + ", lastMessageId=" + lastMessageId)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        val params = mutableMapOf<String, Any>(
            "action" to "refreshChatLightweight", "chatId" to chatId, "jwt" to jwt
        )
        lastMessageId?.let { params["lastMessageId"] = it }
        return callFunction(params) { json ->
            val arr = json.optJSONArray("messages") ?: return@callFunction emptyList()
            parseJsonArrayToMaps(arr)
        }
    }

    /**
     * Отправить сообщение (iOS: sendEncryptedMessageToChat).
     * Поддерживает текст, фото, аудио, видео, стикеры
     */
    suspend fun sendMessage(
        chatId: String,
        receiverId: String,
        text: String = "",
        encryptedText: String = "",
        imageUrl: String? = null,
        audioUrl: String? = null,
        videoUrl: String? = null,
        stickerUrl: String? = null,
        senderId: String? = null
    ): Result<Boolean> {
        Log.i(TAG, "=== sendMessage ===")
        Log.i(TAG, "📤 Параметры: chatId=\"$chatId\", receiverId=\"$receiverId\", text.length=${text.length}, hasImage=${imageUrl != null}")
        val jwt = getJwtForBackground()
        if (jwt == null) {
            Log.e(TAG, "❌ sendMessage: Нет JWT")
            return Result.failure(Exception("No JWT"))
        }
        // iOS: запрос как в sendEncryptedMessageToChat — без chatId в теле
        // iOS: text = encrypted, pushText = original, isEncrypted = true
        val params = mutableMapOf<String, Any>(
            "action" to "sendMessage",
            "receiverId" to receiverId,
            // iOS: отправляем зашифрованный текст как "text", оригинал как "pushText"
            "text" to if (encryptedText.isNotEmpty()) encryptedText else text,
            "pushText" to text,
            "isEncrypted" to (encryptedText.isNotEmpty()),
            "jwt" to jwt
        )
        senderId?.let { params["senderId"] = it }
        imageUrl?.let { params["photo_url"] = it }
        audioUrl?.let { params["voice_url"] = it }
        videoUrl?.let { params["video_url"] = it }
        stickerUrl?.let { params["sticker_url"] = it }
        return callFunction(params) { json -> json.optBoolean("success") }
    }

    /**
     * Добавить реакцию на сообщение (iOS: addReactionToEncryptedMessage).
     */
    suspend fun reactToMessage(
        chatId: String,
        messageId: String,
        reaction: String
    ): Result<Boolean> {
        Log.i(TAG, "=== reactToMessage ===")
        Log.i(TAG, "📤 Параметры: chatId=" + chatId + ", messageId=" + messageId + ", reaction=" + reaction)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf(
                "action" to "addReaction",
                "chatId" to chatId,
                "messageId" to messageId,
                "reaction" to reaction,
                "jwt" to jwt
            )
        ) { json -> json.optBoolean("success") }
    }

    /**
     * Пометить сообщения как прочитанные (iOS: markMessagesAsRead).
     * Обновляет last_read_timestamp и is_read
     */
    suspend fun markMessagesAsRead(
        chatId: String,
        userId: String? = null
    ): Result<Boolean> {
        Log.i(TAG, "=== markMessagesAsRead ===")
        Log.i(TAG, "📤 Параметры: chatId=" + chatId + ", userId=" + userId)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        val params = mutableMapOf<String, Any>(
            "action" to "markMessagesAsRead", "chatId" to chatId, "jwt" to jwt
        )
        userId?.let { params["userId"] = it }
        return callFunction(params) { json -> json.optBoolean("success") }
    }

    // ════════════════════════════════════════════════════════════
    // 6. PUSH (iOS: registerAPNSToken → Yandex CNS)
    // ════════════════════════════════════════════════════════════

    /**
     * Регистрация FCM токена (iOS: registerAPNSToken).
     * Сохраняет токен в Yandex CNS для push-уведомлений
     */
    suspend fun registerPushToken(
        fcmToken: String,
        yandexId: String,
        cnsChannelArn: String = ""
    ): Result<Boolean> {
        Log.i(TAG, "=== registerPushToken ===")
        Log.i(TAG, "📤 Параметры: yandexId=" + yandexId + ", fcmToken.length=" + fcmToken.length)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf(
                "action" to "registerDevice",
                "apnsToken" to fcmToken,
                "yandexId" to yandexId,
                "platform" to "android",
                "cnsChannelArn" to cnsChannelArn,
                "jwt" to jwt
            )
        ) { json -> json.optBoolean("success") }
    }

    // ════════════════════════════════════════════════════════════
    // 7. ЖАЛОБЫ (iOS: sendComplaintAllBaseData, getComplaints, updateComplaintStatus)
    // ════════════════════════════════════════════════════════════

    /**
     * Отправить полную жалобу (iOS: sendComplaintAllBaseData).
     * Сохраняет жалобу в YDB со всеми данными
     */
    suspend fun sendComplaint(
        complaintData: Map<String, Any>
    ): Result<Boolean> {
        Log.i(TAG, "=== sendComplaint ===")
        Log.i(TAG, "📤 Параметры: complaintData=$complaintData")
        val jwt = getJwtForBackground()
        if (jwt == null) {
            Log.e(TAG, "❌ sendComplaint: Нет JWT")
            return Result.failure(Exception("No JWT"))
        }
        return callFunction(
            mapOf(
                "action" to "addComplaint",
                "complaintData" to complaintData,
                "jwt" to jwt
            )
        ) { json -> json.optBoolean("success") }
    }

    /**
     * Получить список жалоб (iOS: getComplaints).
     * Для админ-панели с фильтром по статусу
     */
    suspend fun getComplaints(
        status: String = "new",
        limit: Int = 50
    ): Result<List<Map<String, Any>>> {
        Log.i(TAG, "=== getComplaints ===")
        Log.i(TAG, "📤 Параметры: status=" + status + ", limit=" + limit)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf(
                "action" to "getComplaints",
                "status" to status,
                "limit" to limit,
                "jwt" to jwt
            )
        ) { json ->
            val arr = json.optJSONArray("complaints") ?: return@callFunction emptyList()
            parseJsonArrayToMaps(arr)
        }
    }

    /**
     * Обновить статус жалобы (iOS: updateComplaintStatus).
     * Меняет статус (new/in_progress/resolved)
     */
    suspend fun updateComplaintStatus(
        complaintId: String,
        newStatus: String
    ): Result<Boolean> {
        Log.i(TAG, "=== updateComplaintStatus ===")
        Log.i(TAG, "📤 Параметры: complaintId=" + complaintId + ", newStatus=" + newStatus)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf(
                "action" to "updateComplaintStatus",
                "complaintId" to complaintId,
                "newStatus" to newStatus,
                "jwt" to jwt
            )
        ) { json -> json.optBoolean("success") }
    }

    /**
     * Обновить счетчик жалоб пользователя (iOS: updateCountComplaint).
     * Обновляет countComplaint и allidComplaintUsers
     */
    suspend fun updateUserComplaintCount(
        yandexId: String,
        count: Int,
        complainterIds: List<String>
    ): Result<Boolean> {
        Log.i(TAG, "=== updateUserComplaintCount ===")
        Log.i(TAG, "📤 Параметры: yandexId=" + yandexId + ", count=" + count)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf(
                "action" to "updateUserComplaint",
                "yandexId" to yandexId,
                "jwt" to jwt,
                "updateData" to mapOf(
                    "profileInfo" to gson.toJson(
                        mapOf("countComplaint" to count, "allidComplaintUsers" to complainterIds)
                    )
                )
            )
        ) { json -> json.optBoolean("success") }
    }

    // ════════════════════════════════════════════════════════════
    // 8. УПРАВЛЕНИЕ АККАУНТОМ (iOS: DELETE_User_Account)
    // ════════════════════════════════════════════════════════════

    /**
     * Удалить аккаунт (iOS: DELETE_User_Account).
     * Помечает аккаунт как удаленный (is_valid = false)
     */
    suspend fun deleteAccount(): Result<Boolean> {
        Log.i(TAG, "=== deleteAccount ===")
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf("action" to "deleteAccount", "jwt" to jwt)
        ) { json -> json.optBoolean("success") }
    }

    /**
     * Полное удаление аккаунта из БД (iOS: deleteAccountPermanently).
     * Удаляет все данные пользователя в соответствии с 152-ФЗ
     */
    suspend fun deleteAccountPermanently(): Result<Boolean> {
        Log.i(TAG, "=== deleteAccountPermanently ===")
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf("action" to "deleteAccountPermanently", "jwt" to jwt)
        ) { json -> json.optBoolean("success") }
    }

    // ════════════════════════════════════════════════════════════
    // УСТАРЕВШИЕ МЕТОДЫ (совместимость со старым кодом)
    // ════════════════════════════════════════════════════════════

    /**
     * @deprecated используйте addPost(postData, tableName)
     */
    @Deprecated("Use addPost(postData, tableName)")
    suspend fun addPostLegacy(post: String, typePostDocument: String): Result<String> {
        Log.i(TAG, "=== addPostLegacy ===")
        Log.i(TAG, "📤 Параметры: post.length=" + post.length + ", typePostDocument=" + typePostDocument)
        val jwt = getJwtForBackground() ?: return Result.failure(Exception("No JWT"))
        return callFunction(
            mapOf(
                "action" to "addPost",
                "post" to post,
                "typePostDocument" to typePostDocument,
                "jwt" to jwt
            )
        ) { json -> json.optString("postId") }
    }

    /**
     * @deprecated используйте sendMessage(...) с параметрами
     */
    @Deprecated("Use sendMessage with parameters")
    suspend fun sendMessageLegacy(
        chatId: String,
        receiverId: String,
        text: String,
        encryptedText: String,
        senderId: String
    ): Result<Boolean> {
        Log.i(TAG, "=== sendMessageLegacy ===")
        Log.i(TAG, "📤 Параметры: chatId=" + chatId + ", receiverId=" + receiverId)
        return sendMessage(
            chatId = chatId,
            receiverId = receiverId,
            text = text,
            encryptedText = encryptedText,
            senderId = senderId
        )
    }

    // ════════════════════════════════════════════════════════════
    // DATA CLASSES
    // ════════════════════════════════════════════════════════════

    /** Результат логина/регистрации (iOS: Result<LoginResult>) */
    data class LoginResult(
        val yandexId: String?,
        val jwt: String?,
        val isNotRegistered: Boolean = false
    )

    /** Результат регистрации */
    data class RegisterResult(
        val yandexId: String,
        val jwt: String
    )

    /** Профиль пользователя из YDB */
    data class UserProfileData(
        val profile: UserDataProfile?,
        val cells: List<List<List<GoalCell>>>?,
        val locales: List<LocationInfo>?,
        val keys: List<String>?,
        val yandexId: String?
    )

    // ════════════════════════════════════════════════════════════
    // HELPERS (iOS: parseUserDataFromYDB)
    // ════════════════════════════════════════════════════════════

    /** Парсинг профиля из JSON (iOS: parseUserDataFromYDB)
     *
     * Сервер возвращает (см. YandexDBManager.swift — getUserDataFromYDB):
     * {
     *   "success": true,
     *   "userData": {
     *     "uid": "...",
     *     "yandex_id": "...",
     *     "profile_info": "{...JSON string...}",
     *     "cell_all_info": "[[[...]]]",
     *     "locale_user_all": "[{...}]",
     *     "search_keywords": "... space separated ..."
     *   }
     * }
     */
    private fun parseUserProfile(json: JSONObject): UserProfileData? {
        Log.i(TAG, "=== 🔍 parseUserProfile ===")
        Log.i(TAG, "📦 JSON keys from server: ${jsonKeys(json).joinToString(", ")}")
        try {
            // Шаг 1: получаем userData (iOS: json["userData"])
            val userData = json.optJSONObject("userData")
            if (userData == null) {
                Log.e(TAG, "❌ Нет ключа 'userData' в ответе, keys=${jsonKeys(json)}")
                // Fallback: старый плоский формат (response["profile"])
                return parseUserProfileLegacy(json)
            }

            Log.i(TAG, "✅ userData найден. Keys: ${jsonKeys(userData).joinToString(", ")}")

            // ── Парсим profile_info (iOS: userData["profile_info"] as? String) ──
            val profileInfoJson = userData.optString("profile_info", "")
            Log.i(TAG, "📦 profile_info length=${profileInfoJson.length}")
            val profile: UserDataProfile = if (profileInfoJson.isNotEmpty()) {
                try {
                    val profileInfo = JSONObject(profileInfoJson)
                    parseUserProfileData(profileInfo)
                } catch (e: Exception) {
                    Log.e(TAG, "❌ Ошибка парсинга profile_info: ${e.message}")
                    UserDataProfile()
                }
            } else {
                Log.w(TAG, "⚠️ profile_info пустой")
                UserDataProfile()
            }
            Log.i(TAG, "✅ Профиль: name=${profile.name}, statusUser=${profile.statusUser}")

            // ── Парсим cell_all_info (iOS: userData["cell_all_info"] as? String) ──
            var cells: List<List<List<GoalCell>>>? = null
            val cellsStr = userData.optString("cell_all_info", "")
            if (cellsStr.isNotEmpty()) {
                try {
                    cells = gson.fromJson(
                        cellsStr, object : TypeToken<List<List<List<GoalCell>>>>() {}.type
                    )
                    Log.i(TAG, "✅ cell_all_info распарсен: ${cells?.size ?: 0} категорий")
                } catch (e: Exception) {
                    Log.e(TAG, "❌ Ошибка парсинга cell_all_info: ${e.message}")
                }
            } else {
                Log.w(TAG, "⚠️ cell_all_info пустой")
            }

            // ── Парсим locale_user_all (iOS: userData["locale_user_all"] as? String) ──
            var locales: List<LocationInfo>? = null
            val localesStr = userData.optString("locale_user_all", "")
            if (localesStr.isNotEmpty()) {
                try {
                    locales = gson.fromJson(
                        localesStr, object : TypeToken<List<LocationInfo>>() {}.type
                    )
                    Log.i(TAG, "✅ locale_user_all распарсен: ${locales?.size ?: 0} стран")
                } catch (e: Exception) {
                    Log.e(TAG, "❌ Ошибка парсинга locale_user_all: ${e.message}")
                }
            } else {
                Log.w(TAG, "⚠️ locale_user_all пустой")
            }

            // ── Парсим search_keywords (iOS: userData["search_keywords"] as? String) ──
            val keysStr = userData.optString("search_keywords", "")
            val keys = if (keysStr.isNotEmpty()) {
                keysStr.split(" ").filter { it.isNotEmpty() }
            } else null

            // ── Получаем yandex_id/uid (iOS: uid from userData) ──
            val uid = userData.optString("yandex_id", userData.optString("uid", ""))
            Log.i(TAG, "👤 uid/yandex_id = $uid")

            Log.i(TAG, "=== END parseUserProfile ✅ ===")
            return UserProfileData(profile, cells, locales, keys, uid)
        } catch (e: Exception) {
            Log.e(TAG, "❌ parseUserProfile exception: ${e.message}", e)
            return null
        }
    }

    /** Fallback: старый плоский формат (iOS: response["profile"]) */
    private fun parseUserProfileLegacy(json: JSONObject): UserProfileData? {
        Log.w(TAG, "⚠️ Пробуем старый формат (плоский profile)")
        val profileObj = json.optJSONObject("profile")
        if (profileObj == null) {
            Log.e(TAG, "❌ Нет ни 'userData' ни 'profile' в ответе")
            return null
        }
        val profile = parseUserProfileData(profileObj)

        var cells: List<List<List<GoalCell>>>? = null
        val cellsStr = profileObj.optString("cellAllInfo", "")
        if (cellsStr.isNotEmpty()) {
            try {
                cells = gson.fromJson(cellsStr, object : TypeToken<List<List<List<GoalCell>>>>() {}.type)
            } catch (_: Exception) {}
        }

        var locales: List<LocationInfo>? = null
        val localesStr = profileObj.optString("userLocalesInfo", "")
        if (localesStr.isNotEmpty()) {
            try {
                locales = gson.fromJson(localesStr, object : TypeToken<List<LocationInfo>>() {}.type)
            } catch (_: Exception) {}
        }

        val keysArr = profileObj.optJSONArray("keysSearch")
        val keys = keysArr?.let { arr -> (0 until arr.length()).map { arr.optString(it) } }
        val yandexId = profileObj.optString("yandexId", "")

        return UserProfileData(profile, cells, locales, keys, yandexId)
    }

    /** Парсинг UserDataProfile из JSON объекта */
    private fun parseUserProfileData(profileObj: JSONObject): UserDataProfile {
        return UserDataProfile(
            name = profileObj.optString("name", "Имя"),
            email = profileObj.optString("email", ""),
            avatar = profileObj.optString("avatar", ""),
            profession = profileObj.optString("profession", ""),
            country = profileObj.optString("country", ""),
            achievements = profileObj.optString("achievements", "0"),
            rating = profileObj.optString("rating", "0"),
            registrationDate = profileObj.optString("registrationDate", ""),
            language = profileObj.optString("language", "Русский"),
            themeColor = profileObj.optString("themeColor", "cyan"),
            statusUser = profileObj.optString("statusUser", ""),
            nickName = profileObj.optString("nickName", ""),
            placeOfResidence = profileObj.optString("placeOfResidence", ""),
            secondLanguage = profileObj.optString("secondLanguage", ""),
            themeOpacity = profileObj.optString("themeOpacity", "1"),
            locatesNumb = profileObj.optString("locatesNumb", "1"),
            spamCount = profileObj.optString("spamCount", "0"),
            countActions = profileObj.optInt("countActions", 0),
            countComplaint = profileObj.optInt("countComplaint", 0),
            accountStatus = AccountStatus.fromString(
                profileObj.optString("accountstatus", "active")
            ),
            dateChangeAccountStatus = profileObj.optString("dateChangeAccountStatus", ""),
            dateOfBirth = profileObj.optString("dateOfBirth", ""),
            allidComplaintUsers = try {
                val raw = profileObj.optString("allidComplaintUsers", "[]")
                gson.fromJson(raw, Array<String>::class.java)?.toList() ?: emptyList()
            } catch (_: Exception) { emptyList() },
            ratingAllInfo = try {
                val raw = profileObj.optString("ratingAllInfo", "{}")
                gson.fromJson(raw, Map::class.java) as? Map<String, String> ?: emptyMap()
            } catch (_: Exception) { emptyMap() }
        )
    }
    private fun parseJsonArrayToMaps(arr: JSONArray): List<Map<String, Any>> {
        return (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            parseJsonObjectToMap(obj)
        }
    }

    /** Парсинг JSONObject в Map<String, Any> */
    private fun parseJsonObjectToMap(obj: JSONObject): Map<String, Any> {
        val names = obj.names() ?: return emptyMap()
        val keys = (0 until names.length()).map { names.getString(it) }
        val result = mutableMapOf<String, Any>()
        for (key in keys) {
            val v = obj.get(key)
            // КЛЮЧЕВОЙ ФИКС: JSONObject.NULL — это спец. объект-синглтон (не null).
            // Раньше он попадал в else -> v.toString() и превращался в строку "null",
            // что делало все медиа-поля непустыми и рендерило все сообщения как видео.
            if (v === JSONObject.NULL) continue
            result[key] = when (v) {
                is String -> v
                is Number -> v
                is Boolean -> v
                is JSONArray -> {
                    // Конвертируем JSONArray в List (важно для participants) 
                    (0 until v.length()).map { i ->
                        val elem = v.opt(i)
                        when {
                            elem === JSONObject.NULL -> null
                            elem is String -> elem
                            elem is Number -> elem
                            elem is Boolean -> elem
                            elem is JSONObject -> parseJsonObjectToMap(elem)
                            else -> elem?.toString() ?: ""
                        }
                    }
                }
                is JSONObject -> parseJsonObjectToMap(v)
                else -> v.toString()
            }
        }
        return result
    }

    /** Парсинг JSONObject в Map<String, String> */
    private fun parseStringMap(jsonObj: JSONObject?): Map<String, String> {
        if (jsonObj == null) return emptyMap()
        val names = jsonObj.names() ?: return emptyMap()
        val keys = (0 until names.length()).map { names.getString(it) }
        return keys.associateWith { jsonObj.optString(it, "") }
    }
/** Получить ключи JSONObject как список строк (аналог keySet() для API < 19) */
private fun jsonKeys(obj: JSONObject): List<String> {
    val names = obj.names() ?: return emptyList()
    return (0 until names.length()).map { names.optString(it) }
}

}
