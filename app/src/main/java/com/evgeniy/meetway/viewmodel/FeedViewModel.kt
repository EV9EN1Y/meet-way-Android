package com.evgeniy.meetway.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.evgeniy.meetway.data.local.SecureStorage
import com.evgeniy.meetway.data.model.PostAchievement
import com.evgeniy.meetway.service.CloudFunctionService
import com.evgeniy.meetway.service.ObjectStorageService
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * FeedViewModel — ПОЛНЫЙ ПОРТ iOS ViewModel (лента целей/достижений + событий).
 *
 * ОСНОВНОЕ ИЗМЕНЕНИЕ: использует CloudFunctionService (OkHttp) вместо ApiService (Retrofit).
 * Все запросы идут напрямую в Yandex Cloud Function через POST с JSON-телом.
 *
 * iOS оригинал: ViewModel.swift (getAllPosts, loadMorePosts, setReaction, addPost)
 */
class FeedViewModel(application: Application) : AndroidViewModel(application) {

    private val TAG = "FeedViewModel"

    // ════════════════════════════════════════════════════════════════════
    // STATE (iOS: @Published var)
    // ════════════════════════════════════════════════════════════════════

    /** Посты целей и достижений (iOS: arrayPostGoalAndAchievement) */
    private val _goalPosts = MutableStateFlow<List<PostAchievement>>(emptyList())
    val goalPosts: StateFlow<List<PostAchievement>> = _goalPosts.asStateFlow()

    /** Посты событий (iOS: arrayActionsPost) */
    private val _actionPosts = MutableStateFlow<List<PostAchievement>>(emptyList())
    val actionPosts: StateFlow<List<PostAchievement>> = _actionPosts.asStateFlow()

    /** Результаты поиска (iOS: используется только для поиска событий по городу) */
    private val _searchResults = MutableStateFlow<List<PostAchievement>>(emptyList())
    val searchResults: StateFlow<List<PostAchievement>> = _searchResults.asStateFlow()

    /** Загруженные изображения постов (iOS: loadedImagesAvatarChats) */
    private val _loadedImages = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val loadedImages: StateFlow<Map<String, Bitmap>> = _loadedImages.asStateFlow()

    /** Загруженные аватары (iOS: loadedImagesAvatarChats) */
    private val _loadedAvatars = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val loadedAvatars: StateFlow<Map<String, Bitmap>> = _loadedAvatars.asStateFlow()

    /** Индикатор загрузки */
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    /** Индикатор догрузки пагинации (iOS: isLoadingMore) */
    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    /** Можно ли догрузить ещё (iOS: canLoadMorePosts) */
    private val _canLoadMore = MutableStateFlow(true)
    val canLoadMore: StateFlow<Boolean> = _canLoadMore.asStateFlow()

    /** Ошибка */
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    // ════════════════════════════════════════════════════════════════════
    // ПАГИНАЦИЯ (iOS: lastDocumentGoal / lastDocumentAction)
    // ════════════════════════════════════════════════════════════════════

    /** Курсор для пагинации goal-постов (iOS: lastDocumentGoal) */
    private var lastDocumentGoal: String? = null

    /** Курсор для пагинации action-постов (iOS: lastDocumentAction) */
    private var lastDocumentAction: String? = null

    private val gson = Gson()

    /** Страница для целей (iOS: offset) */
    private var goalPage = 0

    /** Страница для событий (iOS: offset) */
    private var actionPage = 0

    /** Константа лимита (iOS: limit=5) */
    companion object {
        private const val PAGE_LIMIT = 10
    }

    // ────────────────────────────────────────────────────────────────────
    // ╔══════════════════════════════════════════════════════════════════╗
    // ║   ЗАГРУЗКА ПОСТОВ  (iOS: getAllPosts + loadMorePosts)          ║
    // ╚══════════════════════════════════════════════════════════════════╝
    // ────────────────────────────────────────────────────────────────────

    /**
     * Первая загрузка постов целей и достижений (iOS: getAllPosts для postAchivementsData).
     *
     * Аналог в iOS:
     *   viewModel.getAllPosts(typePostDocument: "postAchivementsData") { posts, lastDoc in
     *       viewModel.arrayPostGoalAndAchievement = posts
     *   }
     */
    fun loadGoalPosts() {
        Log.i(TAG, "=== loadGoalPosts ===")
        _isLoading.value = true
        _canLoadMore.value = true
        goalPage = 0

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                CloudFunctionService.fetchPostsWithPagination(
                    tableName = "postAchivementsData",
                    limit = PAGE_LIMIT,
                    offset = 0
                )
            }

            result.onSuccess { rawPosts ->
                val posts = parsePostsRaw(rawPosts)
                _goalPosts.value = posts
                lastDocumentGoal = if (posts.size >= PAGE_LIMIT) posts.last().idPost else null
                _canLoadMore.value = posts.size >= PAGE_LIMIT
                goalPage = if (posts.size >= PAGE_LIMIT) 1 else 0
                Log.i(TAG, "✅ loadGoalPosts: ${posts.size} постов, canLoadMore=${_canLoadMore.value}")
            }

            result.onFailure { e ->
                Log.e(TAG, "❌ loadGoalPosts: ${e.message}")
                _error.value = "Ошибка загрузки: ${e.message}"
                _goalPosts.value = emptyList()
                _canLoadMore.value = false
            }

            _isLoading.value = false
        }
    }

    /**
     * Первая загрузка постов событий (iOS: getAllPosts для postActionsData).
     *
     * iOS аналог:
     *   viewModel.getAllPosts(typePostDocument: "postActionsData") { posts, lastDoc in
     *       viewModel.arrayActionsPost = posts
     *   }
     */
    fun loadActionPosts(city: String = "") {
        Log.i(TAG, "=== loadActionPosts ===")
        Log.i(TAG, "📤 city=\"$city\"")
        _isLoading.value = true
        _canLoadMore.value = true
        actionPage = 0

        viewModelScope.launch {
            val result = if (city.isNotEmpty()) {
                // iOS: YandexDBManager.shared.searchPostsByType(typePost: city)
                withContext(Dispatchers.IO) {
                    CloudFunctionService.searchPostsByType(
                        tableName = "postActionsData",
                        typePost = city
                    )
                }.map { rawPosts ->
                    parsePostsRaw(rawPosts)
                }
            } else {
                withContext(Dispatchers.IO) {
                    CloudFunctionService.fetchPostsWithPagination(
                        tableName = "postActionsData",
                        limit = PAGE_LIMIT,
                        offset = 0
                    )
                }.map { rawPosts ->
                    parsePostsRaw(rawPosts)
                }
            }

            result.onSuccess { posts ->
                _actionPosts.value = posts
                lastDocumentAction = if (posts.size >= PAGE_LIMIT) posts.last().idPost else null
                _canLoadMore.value = posts.size >= PAGE_LIMIT
                actionPage = if (posts.size >= PAGE_LIMIT) 1 else 0
                Log.i(TAG, "✅ loadActionPosts: ${posts.size} постов")
            }

            result.onFailure { e ->
                Log.e(TAG, "❌ loadActionPosts: ${e.message}")
                _error.value = "Ошибка загрузки событий: ${e.message}"
                _actionPosts.value = emptyList()
                _canLoadMore.value = false
            }

            _isLoading.value = false
        }
    }

    /**
     * Догрузка следующих постов (iOS: loadMorePosts + getAllPosts(isLoadMore: true)).
     *
     * iOS:
     *   viewModel.loadMorePosts(typePostDocument: "postAchivementsData") { newPosts in
     *       viewModel.arrayPostGoalAndAchievement.append(contentsOf: newPosts)
     *   }
     */
    fun loadMore(type: String) {
        Log.i(TAG, "=== loadMore ===")
        if (_isLoadingMore.value || !_canLoadMore.value) {
            Log.i(TAG, "⏹️ Пропускаем: isLoadingMore=${_isLoadingMore.value}, canLoadMore=${_canLoadMore.value}")
            return
        }

        _isLoadingMore.value = true
        val currentPage: Int
        val tableName: String

        if (type == "goal") {
            currentPage = goalPage
            tableName = "postAchivementsData"
        } else {
            currentPage = actionPage
            tableName = "postActionsData"
        }

        Log.i(TAG, "📤 loadMore: type=$type, page=$currentPage, limit=$PAGE_LIMIT")

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                CloudFunctionService.fetchPostsWithPagination(
                    tableName = tableName,
                    limit = PAGE_LIMIT,
                    offset = currentPage * PAGE_LIMIT
                )
            }

            result.onSuccess { rawPosts ->
                val newPosts = parsePostsRaw(rawPosts)
                Log.i(TAG, "✅ loadMore: получено ${newPosts.size} постов")

                if (type == "goal") {
                    val current = _goalPosts.value.toMutableList()
                    current.addAll(newPosts)
                    _goalPosts.value = current
                    if (newPosts.size >= PAGE_LIMIT) {
                        goalPage++
                        lastDocumentGoal = newPosts.last().idPost
                    } else {
                        _canLoadMore.value = false
                        Log.i(TAG, "🎯 Достигнут конец данных для $type")
                    }
                } else {
                    val current = _actionPosts.value.toMutableList()
                    current.addAll(newPosts)
                    _actionPosts.value = current
                    if (newPosts.size >= PAGE_LIMIT) {
                        actionPage++
                        lastDocumentAction = newPosts.last().idPost
                    } else {
                        _canLoadMore.value = false
                        Log.i(TAG, "🎯 Достигнут конец данных для $type")
                    }
                }
            }

            result.onFailure { e ->
                Log.e(TAG, "❌ loadMore: ${e.message}")
            }

            _isLoadingMore.value = false
        }
    }

    // ────────────────────────────────────────────────────────────────────
    // ╔══════════════════════════════════════════════════════════════════╗
    // ║   ДОБАВЛЕНИЕ ПОСТА  (iOS: addPost)                             ║
    // ╚══════════════════════════════════════════════════════════════════╝
    // ────────────────────────────────────────────────────────────────────

    /**
     * Добавить пост (iOS: viewModel.addPost(newPost:, typePostDocument:)).
     *
     * iOS:
     *   viewModel.addPost(newPost: newPost, typePostDocument: "postAchivementsData")
     *
     * Определяет tableName по typePost ("goal"/"achievement" → postAchivementsData,
     * "action" → postActionsData).
     */
    fun addPost(post: PostAchievement) {
        Log.i(TAG, "=== addPost ===")
        Log.i(TAG, "📤 typePost=\"${post.typePost}\", idPost=\"${post.idPost}\"")

        // Локальное обновление (оптимистичный UI) — как в iOS:
        // viewModel.arrayActionsPost.insert(newPost, at: 0) / .insert(…, at: 0)
        when {
            post.typePost == "goal" || post.typePost == "achievement" -> {
                _goalPosts.value = listOf(post) + _goalPosts.value
            }
            post.typePost == "action" -> {
                _actionPosts.value = listOf(post) + _actionPosts.value
            }
            else -> {
                // Если typePost — это город (для событий) — добавляем в actionPosts
                _actionPosts.value = listOf(post) + _actionPosts.value
            }
        }

        val tableName = when (post.typePost) {
            "goal", "achievement" -> "postAchivementsData"
            "action" -> "postActionsData"
            else -> "postActionsData"
        }

        val postData = mapOf<String, Any>(
            "idPost" to post.idPost,
            "nameAutor" to post.nameAutor,
            "idAutor" to post.idAutor,
            "urlImageAutor" to post.urlImageAutor,
            "professionAutor" to post.professionAutor,
            "townAutor" to post.townAutor,
            "counrtyAutor" to post.counrtyAutor,
            "ratingAutor" to post.ratingAutor,
            "typePost" to post.typePost,
            "titlePost" to post.titlePost,
            "descriptionPost" to post.descriptionPost,
            "urlImagePost" to post.urlImagePost,
            "isPhoto" to post.isPhoto,
            "reactionsInfo" to gson.toJson(post.reactionsInfo),
            "countReactions" to post.countReactions,
            "dataCreated" to post.dataCreated
        )

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                CloudFunctionService.addPost(postData = postData, tableName = tableName)
            }

            result.onSuccess { postId ->
                Log.i(TAG, "✅ Пост $postId добавлен на сервер")
            }

            result.onFailure { e ->
                Log.e(TAG, "❌ Ошибка добавления поста: ${e.message}")
                // iOS не делает rollback при ошибке — просто логирует
            }
        }
    }

    // ────────────────────────────────────────────────────────────────────
    // ╔══════════════════════════════════════════════════════════════════╗
    // ║   РЕАКЦИИ  (iOS: setReaction)                                   ║
    // ╚══════════════════════════════════════════════════════════════════╝
    // ────────────────────────────────────────────────────────────────────

    /**
     * Поставить/убрать реакцию на пост (iOS: viewModel.setReaction).
     *
     * iOS работает и с arrayActionsPost и с arrayPostGoalAndAchievement,
     * определяя по typePost ("action" vs остальное).
     *
     * iOS:
     *   viewModel.setReaction(indexPost: index, typePost: "goal",
     *                         nameCollection: "postAchivementsData", idPost: post.idPost)
     *
     * Определяем коллекцию по postId — ищем в _goalPosts и _actionPosts.
     */
    fun toggleReaction(postId: String, emoji: String) {
        Log.i(TAG, "=== toggleReaction ===")
        Log.i(TAG, "📤 postId=\"$postId\", emoji=\"$emoji\"")

        val userId = myId
        if (userId.isEmpty()) {
            Log.w(TAG, "❌ Не удалось получить yandex_id из JWT")
            return
        }

        // ═══ Оптимистичное обновление (как в iOS: "true"/"false") ═══
        val goalUpdated = _goalPosts.value.map { post ->
            if (post.idPost == postId) {
                val reactions = post.reactionsInfo.toMutableMap()
                val currentCount = post.countReactions.toIntOrNull() ?: 0
                if (reactions[userId] == "true") {
                    // ❌ УБИРАЕМ ЛАЙК (как iOS/сервер: устанавливаем "false")
                    reactions[userId] = "false"
                    post.copy(reactionsInfo = reactions, countReactions = maxOf(0, currentCount - 1).toString())
                } else {
                    // ✅ СТАВИМ ЛАЙК (как iOS/сервер: устанавливаем "true")
                    reactions[userId] = "true"
                    post.copy(reactionsInfo = reactions, countReactions = (currentCount + 1).toString())
                }
            } else post
        }

        val actionUpdated = _actionPosts.value.map { post ->
            if (post.idPost == postId) {
                val reactions = post.reactionsInfo.toMutableMap()
                val currentCount = post.countReactions.toIntOrNull() ?: 0
                if (reactions[userId] == "true") {
                    reactions[userId] = "false"
                    post.copy(reactionsInfo = reactions, countReactions = maxOf(0, currentCount - 1).toString())
                } else {
                    reactions[userId] = "true"
                    post.copy(reactionsInfo = reactions, countReactions = (currentCount + 1).toString())
                }
            } else post
        }

        if (goalUpdated != _goalPosts.value) {
            _goalPosts.value = goalUpdated
        }
        if (actionUpdated != _actionPosts.value) {
            _actionPosts.value = actionUpdated
        }

        // ═══ Определяем имя коллекции ═══
        val isGoal = _goalPosts.value.any { it.idPost == postId }
        val tableName = if (isGoal) "postAchivementsData" else "postActionsData"

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                CloudFunctionService.handleUserReaction(tableName = tableName, postId = postId)
            }

            result.onSuccess { reactionResult ->
                Log.i(TAG, "✅ Реакция на пост $postId: newCount=${reactionResult.newCount}")
                // Обновляем с серверными данными (как в iOS: .reactionsInfo = reactionData.reactions)
                if (tableName == "postAchivementsData") {
                    _goalPosts.value = _goalPosts.value.map { post ->
                        if (post.idPost == postId) {
                            post.copy(
                                reactionsInfo = reactionResult.reactions,
                                countReactions = reactionResult.newCount.toString()
                            )
                        } else post
                    }
                } else {
                    _actionPosts.value = _actionPosts.value.map { post ->
                        if (post.idPost == postId) {
                            post.copy(
                                reactionsInfo = reactionResult.reactions,
                                countReactions = reactionResult.newCount.toString()
                            )
                        } else post
                    }
                }
            }

            result.onFailure { e ->
                Log.e(TAG, "❌ Ошибка реакции: ${e.message}")
                // iOS: восстанавливает старое состояние при ошибке —
                // на Android для простоты оставляем без отката (оптимистичный UI)
            }
        }
    }

    // ────────────────────────────────────────────────────────────────────
    // ╔══════════════════════════════════════════════════════════════════╗
    // ║   ПОИСК ПО ГОРОДУ  (iOS: searchPostsByType)                     ║
    // ╚══════════════════════════════════════════════════════════════════╝
    // ────────────────────────────────────────────────────────────────────

    /**
     * Поиск событий по городу (iOS: YandexDBManager.shared.searchPostsByType).
     *
     * iOS:
     *   YandexDBManager.shared.searchPostsByType(typePost: textFieldPlaceActions) { result in
     *       viewModel.arrayActionsPost = allPosts
     *   }
     */
    fun searchByCity(city: String) {
        Log.i(TAG, "=== searchByCity ===")
        Log.i(TAG, "📤 city=\"$city\"")
        if (city.isBlank()) {
            loadActionPosts()
            return
        }

        _isLoading.value = true

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                CloudFunctionService.searchPostsByType(
                    tableName = "postActionsData",
                    typePost = city.lowercase().replace(" ", "")
                )
            }

            result.onSuccess { rawPosts ->
                val posts = parsePostsRaw(rawPosts)
                _searchResults.value = posts
                _actionPosts.value = posts
                _canLoadMore.value = false
                Log.i(TAG, "✅ searchByCity: ${posts.size} постов по городу \"$city\"")
            }

            result.onFailure { e ->
                Log.e(TAG, "❌ searchByCity: ${e.message}")
            }

            _isLoading.value = false
        }
    }

    // ────────────────────────────────────────────────────────────────────
    // ╔══════════════════════════════════════════════════════════════════╗
    // ║   МОИ ПОСТЫ  (iOS: findPostsByAuthor)                           ║
    // ╚══════════════════════════════════════════════════════════════════╝
    // ────────────────────────────────────────────────────────────────────

    /**
     * Показать мои посты (iOS: YandexDBManager.shared.findPostsByAuthor).
     *
     * iOS:
     *   YandexDBManager.shared.findPostsByAuthor(idUser: viewModel.myidProffile,
     *       typeDocument: "postAchivementsData") { result in
     *       viewModel.arrayPostGoalAndAchievement = allMyPosts
     *   }
     */
    fun loadMyPosts(type: String) {
        Log.i(TAG, "=== loadMyPosts ===")
        Log.i(TAG, "📤 type=$type")

        val tableName = if (type == "goal") "postAchivementsData" else "postActionsData"
        _isLoading.value = true

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                CloudFunctionService.findPostsByAuthor(tableName = tableName, authorId = myId)
            }

            result.onSuccess { rawPosts ->
                val posts = parsePostsRaw(rawPosts)
                Log.i(TAG, "✅ loadMyPosts: ${posts.size} постов")
                if (type == "goal") {
                    _goalPosts.value = posts
                } else {
                    _actionPosts.value = posts
                }
                _canLoadMore.value = false
            }

            result.onFailure { e ->
                Log.e(TAG, "❌ loadMyPosts: ${e.message}")
            }

            _isLoading.value = false
        }
    }

    // ────────────────────────────────────────────────────────────────────
    // ╔══════════════════════════════════════════════════════════════════╗
    // ║   ЗАГРУЗКА ИЗОБРАЖЕНИЙ (iOS: storage.downloadImage)             ║
    // ╚══════════════════════════════════════════════════════════════════╝
    // ────────────────────────────────────────────────────────────────────

    /**
     * Загрузить изображение поста (iOS: storage.downloadImage для поста).
     */
    fun loadPostImage(url: String, postId: String) {
        if (_loadedImages.value.containsKey(postId)) return
        Log.i(TAG, "=== loadPostImage ===")
        Log.i(TAG, "📤 postId=\"$postId\", url=\"$url\"")

        viewModelScope.launch {
            // Извлекаем userId и photoUuid из URL
            // URL: .../users/{userId}/{photoUuid}.jpg
            val parts = url.split("/")
            val userId = if (parts.size >= 2) parts[parts.size - 2] else ""
            val photoUuid = url.substringAfterLast("/").removeSuffix(".jpg")
            Log.d(TAG, "📥 Загрузка фото поста: userId=$userId, uuid=$photoUuid")
            val result = withContext(Dispatchers.IO) {
                ObjectStorageService.downloadImage(photoUuid, userId)
            }

            result.onSuccess { bitmap ->
                val updated = _loadedImages.value.toMutableMap()
                updated[postId] = bitmap
                _loadedImages.value = updated
                Log.i(TAG, "✅ Изображение поста $postId загружено")
            }

            result.onFailure { e ->
                Log.e(TAG, "❌ Ошибка загрузки изображения поста $postId: ${e.message}")
            }
        }
    }

    /**
     * Загрузить аватар пользователя (iOS: storage.downloadImage для аватара).
     */
    fun loadAvatar(userId: String, url: String) {
        if (_loadedAvatars.value.containsKey(userId) || url.isEmpty()) return
        Log.i(TAG, "=== loadAvatar ===")
        Log.i(TAG, "📤 userId=\"$userId\", url=\"$url\"")

        viewModelScope.launch {
            // Извлекаем userId и photoUuid из URL
            // URL: .../users/{authorId}/{photoUuid}.jpg
            val parts = url.split("/")
            val authorId = if (parts.size >= 2) parts[parts.size - 2] else ""
            val photoUuid = url.substringAfterLast("/").removeSuffix(".jpg")
            Log.d(TAG, "📥 Загрузка аватара: authorId=$authorId, uuid=$photoUuid")
            val result = withContext(Dispatchers.IO) {
                ObjectStorageService.downloadImage(photoUuid, authorId)
            }

            result.onSuccess { bitmap ->
                val updated = _loadedAvatars.value.toMutableMap()
                updated[userId] = bitmap
                _loadedAvatars.value = updated
                Log.i(TAG, "✅ Аватар $userId загружен")
            }

            result.onFailure { e ->
                Log.e(TAG, "❌ Ошибка загрузки аватара $userId: ${e.message}")
            }
        }
    }

    // ────────────────────────────────────────────────────────────────────
    // ╔══════════════════════════════════════════════════════════════════╗
    // ║   ЖАЛОБА  (iOS: sendComplaintAllBaseData)                       ║
    // ╚══════════════════════════════════════════════════════════════════╝
    // ────────────────────────────────────────────────────────────────────

    /**
     * Отправить жалобу (iOS: YandexDBManager.shared.sendComplaintAllBaseData).
     */
    fun sendComplaint(postId: String, reason: String) {
        Log.i(TAG, "=== sendComplaint ===")
        Log.i(TAG, "📤 postId=\"$postId\", reason=\"$reason\"")

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                CloudFunctionService.sendComplaint(
                    complaintData = mapOf(
                        "postId" to postId,
                        "reason" to reason,
                        "userId" to myId
                    )
                )
            }

            result.onSuccess {
                Log.i(TAG, "✅ Жалоба на пост $postId отправлена")
            }

            result.onFailure { e ->
                Log.e(TAG, "❌ Ошибка отправки жалобы: ${e.message}")
            }
        }
    }

    // ────────────────────────────────────────────────────────────────────
    // ╔══════════════════════════════════════════════════════════════════╗
    // ║   УДАЛЕНИЕ / ОБНОВЛЕНИЕ ПОСТА  (iOS: deletePost, updatePost)    ║
    // ╚══════════════════════════════════════════════════════════════════╝
    // ────────────────────────────────────────────────────────────────────

    /**
     * Удалить пост (iOS: YandexDBManager.shared.deletePost).
     *
     * iOS:
     *   YandexDBManager.shared.deletePost(typePostDocument: "postAchivementsData",
     *       idPost: idSelectedPost) { _ in }
     *   viewModel.arrayPostGoalAndAchievement.remove(at: index)
     */
    fun deletePost(postId: String, collection: String) {
        Log.i(TAG, "=== deletePost ===")
        Log.i(TAG, "📤 postId=\"$postId\", collection=\"$collection\"")

        // Локальное удаление (iOS: .remove(at:) )
        _goalPosts.value = _goalPosts.value.filter { it.idPost != postId }
        _actionPosts.value = _actionPosts.value.filter { it.idPost != postId }

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                CloudFunctionService.deletePost(tableName = collection, postId = postId)
            }

            result.onSuccess {
                Log.i(TAG, "✅ Пост $postId удалён с сервера")
            }

            result.onFailure { e ->
                Log.e(TAG, "❌ Ошибка удаления поста: ${e.message}")
            }
        }
    }

    /**
     * Обновить пост (iOS: YandexDBManager.shared.updatePost).
     *
     * iOS:
     *   YandexDBManager.shared.updatePost(
     *       nameCollection: "postAchivementsData", postId: idSelectedPost,
     *       updatedData: newPost, completion: { (error) in })
     */
    fun updatePost(postId: String, collection: String, title: String, description: String, typePost: String) {
        Log.i(TAG, "=== updatePost ===")
        Log.i(TAG, "📤 postId=\"$postId\", collection=\"$collection\"")

        // Локальное обновление
        _goalPosts.value = _goalPosts.value.map { post ->
            if (post.idPost == postId) {
                post.copy(titlePost = title, descriptionPost = description, typePost = typePost)
            } else post
        }
        _actionPosts.value = _actionPosts.value.map { post ->
            if (post.idPost == postId) {
                post.copy(titlePost = title, descriptionPost = description, typePost = typePost)
            } else post
        }

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                CloudFunctionService.updatePost(
                    tableName = collection,
                    postId = postId,
                    updateData = mapOf(
                        "titlePost" to title,
                        "descriptionPost" to description,
                        "typePost" to typePost
                    )
                )
            }

            result.onSuccess {
                Log.i(TAG, "✅ Пост $postId обновлён на сервере")
            }

            result.onFailure { e ->
                Log.e(TAG, "❌ Ошибка обновления поста: ${e.message}")
            }
        }
    }

    // ────────────────────────────────────────────────────────────────────
    // ╔══════════════════════════════════════════════════════════════════╗
    // ║   ID ТЕКУЩЕГО ПОЛЬЗОВАТЕЛЯ  (iOS: viewModel.myidProffile)      ║
    // ╚══════════════════════════════════════════════════════════════════╝
    // ────────────────────────────────────────────────────────────────────

    /** ID текущего пользователя (iOS: viewModel.myidProffile) */
    val myId: String
        get() = SecureStorage.getJwt()?.let { jwt ->
            try {
                val parts = jwt.split(".")
                if (parts.size == 3) {
                    val payload = String(Base64.decode(parts[1], Base64.URL_SAFE))
                    val json = JsonParser.parseString(payload).asJsonObject
                    // Сервер пишет yandex_id (не sub) — см. server.js: payload.yandex_id
                    json.get("yandex_id")?.asString
                        ?: json.get("sub")?.asString
                        ?: ""
                } else ""
            } catch (_: Exception) { "" }
        } ?: ""

    // ────────────────────────────────────────────────────────────────────
    // ╔══════════════════════════════════════════════════════════════════╗
    // ║   ПАРСИНГ ПОСТОВ  (iOS: parsePostsFromYDB)                      ║
    // ╚══════════════════════════════════════════════════════════════════╝
    // ────────────────────────────────────────────────────────────────────

    /**
     * Парсинг сырых Map-данных из CloudFunctionService в PostAchievement.
     *
     * iOS аналог: YandexDBManager.parsePostsFromYDB(postsData:)
     * Разбирает атрибуты как строки, а reactionsInfo как Map<String, String>.
     */
    private fun parsePostsRaw(rawPosts: List<Map<String, Any>>): List<PostAchievement> {
        return rawPosts.mapNotNull { item ->
            try {
                PostAchievement(
                    nameAutor = item["nameAutor"] as? String ?: return@mapNotNull null,
                    idAutor = item["idAutor"] as? String ?: "",
                    urlImageAutor = item["urlImageAutor"] as? String ?: "",
                    professionAutor = item["professionAutor"] as? String ?: "",
                    townAutor = item["townAutor"] as? String ?: "",
                    counrtyAutor = item["counrtyAutor"] as? String ?: "",
                    ratingAutor = item["ratingAutor"] as? String ?: "0",
                    typePost = item["typePost"] as? String ?: "",
                    titlePost = item["titlePost"] as? String ?: "",
                    descriptionPost = item["descriptionPost"] as? String ?: "",
                    urlImagePost = item["urlImagePost"] as? String ?: "",
                    isPhoto = item["isPhoto"] as? String ?: "false",
                    reactionsInfo = parseReactions(item["reactionsInfo"]),
                    countReactions = item["countReactions"] as? String ?: "0",
                    idPost = item["idPost"] as? String ?: "",
                    dataCreated = item["dataCreated"] as? String ?: ""
                )
            } catch (e: Exception) {
                Log.w(TAG, "⚠️ Пропущен кривой пост: ${e.message}")
                null
            }
        }
    }

    /**
     * Парсинг reactionsInfo: может прийти как JSON-строка или как Map.
     *
     * iOS: server пишет reactionsInfo как JSON-строку, а парсит в [String: String].
     */
    @Suppress("UNCHECKED_CAST")
    private fun parseReactions(raw: Any?): Map<String, String> {
        return when (raw) {
            null -> emptyMap()
            is Map<*, *> -> {
                raw.mapKeys { it.key.toString() }
                    .mapValues { it.value.toString() }
            }
            is String -> {
                if (raw.isBlank() || raw == "{}") return emptyMap()
                try {
                    val type = object : TypeToken<Map<String, String>>() {}.type
                    gson.fromJson(raw, type) ?: emptyMap()
                } catch (_: Exception) { emptyMap() }
            }
            else -> emptyMap()
        }
    }
}
