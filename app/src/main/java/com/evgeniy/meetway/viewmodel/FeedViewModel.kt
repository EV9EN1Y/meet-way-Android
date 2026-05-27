package com.evgeniy.meetway.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.evgeniy.meetway.data.local.SecureStorage
import com.evgeniy.meetway.data.model.PostAchievement
import com.evgeniy.meetway.data.remote.ApiService
import com.evgeniy.meetway.service.ObjectStorageService
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class FeedViewModel(application: Application) : AndroidViewModel(application) {

    private val TAG = "FeedViewModel"

    private val _goalPosts = MutableStateFlow<List<PostAchievement>>(emptyList())
    val goalPosts: StateFlow<List<PostAchievement>> = _goalPosts.asStateFlow()

    private val _actionPosts = MutableStateFlow<List<PostAchievement>>(emptyList())
    val actionPosts: StateFlow<List<PostAchievement>> = _actionPosts.asStateFlow()

    private val _searchResults = MutableStateFlow<List<PostAchievement>>(emptyList())
    val searchResults: StateFlow<List<PostAchievement>> = _searchResults.asStateFlow()

    private val _loadedImages = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val loadedImages: StateFlow<Map<String, Bitmap>> = _loadedImages.asStateFlow()

    private val _loadedAvatars = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val loadedAvatars: StateFlow<Map<String, Bitmap>> = _loadedAvatars.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    private val _canLoadMore = MutableStateFlow(true)
    val canLoadMore: StateFlow<Boolean> = _canLoadMore.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var lastDocumentGoal: String? = null
    private var lastDocumentAction: String? = null

    private val api = ApiService.create()
    private val gson = Gson()

    // ═══════════════════════════════════════════════════════════
    // ЗАГРУЗКА ПОСТОВ (iOS: getAllPosts)
    // ═══════════════════════════════════════════════════════════

    fun loadGoalPosts() {
        Log.i(TAG, "=== loadGoalPosts ===")
        _isLoading.value = true
        viewModelScope.launch {
            try {
                Log.i(TAG, "📤 Запрос goal-постов")
                val jwt = SecureStorage.getJwt()
                val response = api.searchPostsByType(mutableMapOf<String, Any>(
                    "action" to "searchPostsByType",
                    "tableName" to "postAchivementsData",
                    "typePost" to "goal",
                    "jwt" to (jwt ?: ""),
                    "limit" to 20
                ))
                val postsData = (response["posts"] as? List<Map<String, @JvmSuppressWildcards Any>>) ?: emptyList()
                val posts = parsePostsResponse(postsData)
                _goalPosts.value = posts
                _canLoadMore.value = posts.size >= 20
                Log.i(TAG, "✅ Загружено ${posts.size} goal-постов")
            } catch (e: Exception) {
                Log.e(TAG, "❌ Ошибка загрузки goal-постов: ${e.message}")
                _error.value = "Ошибка загрузки: ${e.message}"
                _goalPosts.value = demoGoalPosts()
            }
            _isLoading.value = false
        }
    }

    fun loadActionPosts(city: String = "") {
        Log.i(TAG, "=== loadActionPosts ===")
        Log.i(TAG, "📤 Параметры: city=\"$city\"")
        _isLoading.value = true
        viewModelScope.launch {
            try {
                val jwt = SecureStorage.getJwt()
                val response = api.searchPostsByType(mutableMapOf<String, Any>(
                    "action" to "searchPostsByType",
                    "tableName" to "postActionsData",
                    "typePost" to "action",
                    "city" to city,
                    "jwt" to (jwt ?: ""),
                    "limit" to 20
                ))
                val postsData = (response["posts"] as? List<Map<String, @JvmSuppressWildcards Any>>) ?: emptyList()
                _actionPosts.value = parsePostsResponse(postsData)
                Log.i(TAG, "✅ Загружено ${_actionPosts.value.size} action-постов")
            } catch (e: Exception) {
                Log.e(TAG, "❌ Ошибка загрузки action-постов: ${e.message}")
                _error.value = "Ошибка загрузки событий: ${e.message}"
                _actionPosts.value = demoActionPosts()
            }
            _isLoading.value = false
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun parsePostsResponse(response: List<Map<String, Any>>): List<PostAchievement> {
        return response.mapNotNull { item ->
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
                    reactionsInfo = (item["reactionsInfo"] as? Map<String, String>) ?: emptyMap(),
                    countReactions = item["countReactions"] as? String ?: "0",
                    idPost = item["idPost"] as? String ?: "",
                    dataCreated = item["dataCreated"] as? String ?: ""
                )
            } catch (_: Exception) { null }
        }
    }

    // ═══════════════════════════════════════════════════════════
    // ПАГИНАЦИЯ (iOS: loadMorePosts)
    // ═══════════════════════════════════════════════════════════

    fun loadMore(type: String) {
        Log.i(TAG, "=== loadMore ===")
        Log.i(TAG, "📤 Параметры: type=\"$type\", isLoadingMore=$_isLoadingMore.value, canLoadMore=$_canLoadMore.value")
        if (_isLoadingMore.value || !_canLoadMore.value) return
        _isLoadingMore.value = true
        viewModelScope.launch {
            try {
                val jwt = SecureStorage.getJwt()
                val lastDoc = if (type == "goal") lastDocumentGoal else lastDocumentAction
                val response = api.loadMorePosts(mutableMapOf<String, Any>(
                    "action" to "fetchPostsWithPagination",
                    "tableName" to type,
                    "limit" to 20,
                    "offset" to (lastDoc?.toIntOrNull() ?: 0),
                    "jwt" to (jwt ?: "")
                ))
                val postsData = (response["posts"] as? List<Map<String, @JvmSuppressWildcards Any>>) ?: emptyList()
                val newPosts = parsePostsResponse(postsData)
                Log.i(TAG, "✅ loadMore: получено ${newPosts.size} новых постов типа \"$type\"")
                if (newPosts.isEmpty()) {
                    _canLoadMore.value = false
                    Log.i(TAG, "ℹ️ Больше нет постов для загрузки")
                } else {
                    if (type == "goal") {
                        _goalPosts.value = _goalPosts.value + newPosts
                    } else {
                        _actionPosts.value = _actionPosts.value + newPosts
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "❌ Ошибка loadMore: ${e.message}")
            }
            _isLoadingMore.value = false
        }
    }

    // ═══════════════════════════════════════════════════════════
    // ДОБАВЛЕНИЕ ПОСТА (iOS: addPost)
    // ═══════════════════════════════════════════════════════════

    fun addPost(post: PostAchievement) {
        Log.i(TAG, "=== addPost ===")
        Log.i(TAG, "📤 Параметры: typePost=\"${post.typePost}\", idPost=\"${post.idPost}\", titlePost=\"${post.titlePost}\"")
        when (post.typePost) {
            "goal", "achievement" -> _goalPosts.value = listOf(post) + _goalPosts.value
            "action" -> _actionPosts.value = listOf(post) + _actionPosts.value
        }
        viewModelScope.launch {
            try {
                val jwt = SecureStorage.getJwt()
                api.addPost(mutableMapOf<String, Any>(
                    "action" to "addPost",
                    "postData" to mapOf(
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
                    ),
                    "tableName" to "postAchivementsData",
                    "jwt" to (jwt ?: "")
                ))
                Log.i(TAG, "✅ Пост ${post.idPost} добавлен на сервер")
            } catch (e: Exception) {
                Log.e(TAG, "❌ Ошибка добавления поста: ${e.message}")
            }
        }
    }

    // ═══════════════════════════════════════════════════════════
    // РЕАКЦИИ (iOS: setReaction)
    // ═══════════════════════════════════════════════════════════

    fun toggleReaction(postId: String, emoji: String) {
        Log.i(TAG, "=== toggleReaction ===")
        Log.i(TAG, "📤 Параметры: postId=\"$postId\", emoji=\"$emoji\"")
        viewModelScope.launch {
            try {
                val userId = "current_user"
                // Локальное обновление (оптимистичное UI)
                _goalPosts.value = _goalPosts.value.map { post ->
                    if (post.idPost == postId) {
                        val reactions = post.reactionsInfo.toMutableMap()
                        if (reactions.containsKey(userId) && reactions[userId] == emoji) {
                            reactions.remove(userId)
                        } else {
                            reactions[userId] = emoji
                        }
                        post.copy(reactionsInfo = reactions, countReactions = reactions.size.toString())
                    } else post
                }
                // Отправка на сервер
                val jwt = SecureStorage.getJwt()
                api.setReaction(mutableMapOf<String, Any>(
                    "action" to "handleUserReaction",
                    "tableName" to "postAchivementsData",
                    "postId" to postId,
                    "jwt" to (jwt ?: "")
                ))
                Log.i(TAG, "✅ Реакция на пост $postId отправлена на сервер")
            } catch (e: Exception) {
                Log.e(TAG, "❌ Ошибка реакции: ${e.message}")
            }
        }
    }

    // ═══════════════════════════════════════════════════════════
    // ПОИСК (iOS: searchPostsByType)
    // ═══════════════════════════════════════════════════════════

    fun searchByCity(city: String) {
        Log.i(TAG, "=== searchByCity ===")
        Log.i(TAG, "📤 Параметры: city=\"$city\"")
        _isLoading.value = true
        viewModelScope.launch {
            try {
                val jwt = SecureStorage.getJwt()
                val response = api.searchPostsByType(mutableMapOf<String, Any>(
                    "action" to "searchPostsByType",
                    "typePost" to city,
                    "jwt" to (jwt ?: ""),
                    "limit" to 50
                ))
                val postsData = (response["posts"] as? List<Map<String, @JvmSuppressWildcards Any>>) ?: emptyList()
                _searchResults.value = parsePostsResponse(postsData)
                _actionPosts.value = parsePostsResponse(postsData)
                Log.i(TAG, "✅ Найдено ${_searchResults.value.size} постов по городу \"$city\"")
            } catch (e: Exception) {
                Log.e(TAG, "❌ Ошибка поиска по городу: ${e.message}")
            }
            _isLoading.value = false
        }
    }

    // ═══════════════════════════════════════════════════════════
    // ЗАГРУЗКА ИЗОБРАЖЕНИЙ
    // ═══════════════════════════════════════════════════════════

    fun loadPostImage(url: String, postId: String) {
        if (_loadedImages.value.containsKey(postId)) return
        Log.i(TAG, "=== loadPostImage ===")
        Log.i(TAG, "📤 Параметры: postId=\"$postId\", url=\"$url\"")
        viewModelScope.launch {
            try {
                val result = ObjectStorageService.downloadImage(postId, "posts")
                result.onSuccess { bitmap ->
                    val updated = _loadedImages.value.toMutableMap()
                    updated[postId] = bitmap
                    _loadedImages.value = updated
                    Log.i(TAG, "✅ Изображение поста $postId загружено")
                }
                result.onFailure { e ->
                    Log.e(TAG, "❌ Ошибка загрузки изображения поста $postId: ${e.message}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "❌ Ошибка при загрузке изображения: ${e.message}")
            }
        }
    }

    // ═══════════════════════════════════════════════════════════
    // ЖАЛОБА (iOS: complaint через YandexDBManager)
    // ═══════════════════════════════════════════════════════════

    fun sendComplaint(postId: String, reason: String) {
        Log.i(TAG, "=== sendComplaint ===")
        Log.i(TAG, "📤 Параметры: postId=\"$postId\", reason=\"$reason\"")
        viewModelScope.launch {
            try {
                com.evgeniy.meetway.service.CloudFunctionService.sendComplaint(
                    complaintData = mapOf(
                        "postId" to postId,
                        "reason" to reason,
                        "userId" to "current_user"
                    )
                )
                Log.i(TAG, "✅ Жалоба на пост $postId отправлена")
            } catch (e: Exception) {
                Log.e(TAG, "❌ Ошибка отправки жалобы: ${e.message}")
            }
        }
    }

    // ═══════════════════════════════════════════════════════════
    // ID ТЕКУЩЕГО ПОЛЬЗОВАТЕЛЯ (iOS: viewModel.myidProffile)
    // ═══════════════════════════════════════════════════════════

    val myId: String
        get() = SecureStorage.getJwt()?.let { jwt ->
            try {
                val parts = jwt.split(".")
                if (parts.size == 3) {
                    val payload = String(android.util.Base64.decode(parts[1], android.util.Base64.URL_SAFE))
                    val json = com.google.gson.JsonParser.parseString(payload).asJsonObject
                    json.get("sub")?.asString ?: "current_user"
                } else "current_user"
            } catch (_: Exception) { "current_user" }
        } ?: "current_user"

    // ═══════════════════════════════════════════════════════════
    // ЗАГРУЗКА АВАТАРА (iOS: storage.downloadImage)
    // ═══════════════════════════════════════════════════════════

    fun loadAvatar(userId: String, url: String) {
        if (_loadedAvatars.value.containsKey(userId) || url.isEmpty()) return
        Log.i(TAG, "=== loadAvatar ===")
        Log.i(TAG, "📤 Параметры: userId=\"$userId\", url=\"$url\"")
        viewModelScope.launch {
            try {
                val result = ObjectStorageService.downloadImage(userId, "avatars")
                result.onSuccess { bitmap ->
                    val updated = _loadedAvatars.value.toMutableMap()
                    updated[userId] = bitmap
                    _loadedAvatars.value = updated
                    Log.i(TAG, "✅ Аватар $userId загружен")
                }
                result.onFailure { e ->
                    Log.e(TAG, "❌ Ошибка загрузки аватара $userId: ${e.message}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "❌ Ошибка при загрузке аватара: ${e.message}")
            }
        }
    }

    // ═══════════════════════════════════════════════════════════
    // УДАЛЕНИЕ ПОСТА (iOS: YandexDBManager.deletePost)
    // ═══════════════════════════════════════════════════════════

    fun deletePost(postId: String, collection: String) {
        Log.i(TAG, "=== deletePost ===")
        Log.i(TAG, "📤 Параметры: postId=\"$postId\", collection=\"$collection\"")
        // Удаляем локально
        _goalPosts.value = _goalPosts.value.filter { it.idPost != postId }
        _actionPosts.value = _actionPosts.value.filter { it.idPost != postId }

        viewModelScope.launch {
            try {
                val jwt = SecureStorage.getJwt()
                api.deletePost(mutableMapOf<String, Any>(
                    "action" to "deletePost",
                    "idPost" to postId,
                    "collection" to collection,
                    "jwt" to (jwt ?: "")
                ))
                Log.i(TAG, "✅ Пост $postId удалён с сервера")
            } catch (e: Exception) {
                Log.e(TAG, "❌ Ошибка удаления поста: ${e.message}")
            }
        }
    }

    // ═══════════════════════════════════════════════════════════
    // ОБНОВЛЕНИЕ ПОСТА (iOS: YandexDBManager.updatePost)
    // ═══════════════════════════════════════════════════════════

    fun updatePost(postId: String, collection: String, title: String, description: String, typePost: String) {
        Log.i(TAG, "=== updatePost ===")
        Log.i(TAG, "📤 Параметры: postId=\"$postId\", collection=\"$collection\", title=\"$title\", typePost=\"$typePost\"")
        viewModelScope.launch {
            try {
                val jwt = SecureStorage.getJwt()
                api.updatePost(mutableMapOf<String, Any>(
                    "action" to "updatePost",
                    "idPost" to postId,
                    "collection" to collection,
                    "titlePost" to title,
                    "descriptionPost" to description,
                    "typePost" to typePost,
                    "jwt" to (jwt ?: "")
                ))
                Log.i(TAG, "✅ Пост $postId обновлён на сервере")
            } catch (e: Exception) {
                Log.e(TAG, "❌ Ошибка обновления поста: ${e.message}")
            }
        }
    }

    // ─── Demo data fallback ──────────────────────────────────────

    private fun demoGoalPosts() = listOf(
        PostAchievement("Евгений", "user1", "", "iOS Developer", "СПб", "Россия", "4.8",
            "achievement", "Написал курсовую", "Защитил на отлично!", "", "false",
            mapOf("❤️" to ""), "12", "1", "2026-05-20"),
        PostAchievement("Евгений", "user1", "", "iOS Developer", "СПб", "Россия", "4.8",
            "goal", "100 дней кода", "День 47/100", "", "false",
            mapOf("💪" to ""), "5", "2", "2026-05-18")
    )

    private fun demoActionPosts() = listOf(
        PostAchievement("Анна", "user2", "", "Дизайнер", "Москва", "Россия", "4.5",
            "action", "Выставка", "Открытие выставки", "", "false",
            mapOf("🎨" to ""), "8", "3", "2026-05-25")
    )
}
