package com.evgeniy.meetway.data.remote

import com.evgeniy.meetway.data.model.PostAchievement
import com.evgeniy.meetway.data.model.UserAuth
import com.evgeniy.meetway.data.model.UserDataProfile
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.*

/**
 * Retrofit API для Yandex Cloud Functions.
 * Базовый URL: https://functions.yandexcloud.net/d4efavboiige7c7leqkf
 *
 * Все запросы — POST с JSON body, содержащим action и параметры.
 * iOS аналог: YandexDBManager.swift (24,160 строк).
 */
interface ApiService {

    // ─── Auth ───────────────────────────────────────────────────

    @POST("/")
    suspend fun exchangeYandexToken(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): Map<String, @JvmSuppressWildcards Any>

    @POST("/")
    suspend fun registerUser(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): Map<String, @JvmSuppressWildcards Any>

    @POST("/")
    suspend fun checkNickname(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): Map<String, @JvmSuppressWildcards Any>

    @POST("/")
    suspend fun loginWithYandex(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): Map<String, @JvmSuppressWildcards Any>

    // ─── User Profile ──────────────────────────────────────────

    /** getUserData — загрузить профиль, цели, места */
    @POST("/")
    suspend fun getUserData(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): Map<String, @JvmSuppressWildcards Any>

    /** updateUserData — обновить профиль (сервер отвечает 204 No Content) */
    @POST("/")
    suspend fun updateUserData(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): retrofit2.Response<Map<String, @JvmSuppressWildcards Any>>

    /** updateCellAllInfo — обновить цели/ячейки (сервер отвечает 204 No Content) */
    @POST("/")
    suspend fun updateCellAllInfo(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): retrofit2.Response<Map<String, @JvmSuppressWildcards Any>>

    /** updateLocates — обновить места (сервер отвечает 204 No Content) */
    @POST("/")
    suspend fun updateLocates(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): retrofit2.Response<Map<String, @JvmSuppressWildcards Any>>

    /** addPost — создать новый пост */
    @POST("/")
    suspend fun addPost(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): retrofit2.Response<Map<String, @JvmSuppressWildcards Any>>

    /** setReaction — поставить реакцию на пост */
    @POST("/")
    suspend fun setReaction(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): retrofit2.Response<Map<String, @JvmSuppressWildcards Any>>

    /** deletePost — удаление поста */
    @POST("/")
    suspend fun deletePost(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): retrofit2.Response<Map<String, @JvmSuppressWildcards Any>>

    /** updatePost — обновить пост */
    @POST("/")
    suspend fun updatePost(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): retrofit2.Response<Map<String, @JvmSuppressWildcards Any>>

    /** sendMessage — отправить сообщение */
    @POST("/")
    suspend fun sendMessage(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): retrofit2.Response<Map<String, @JvmSuppressWildcards Any>>

    /** registerPushToken — регистрация FCM/CNS токена */
    @POST("/")
    suspend fun registerPushToken(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): retrofit2.Response<Map<String, @JvmSuppressWildcards Any>>

    /** rateUser — оценить пользователя */
    @POST("/")
    suspend fun rateUser(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): retrofit2.Response<Map<String, @JvmSuppressWildcards Any>>

    /** complaintUser — пожаловаться на пользователя/пост */
    @POST("/")
    suspend fun complaintUser(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): retrofit2.Response<Map<String, @JvmSuppressWildcards Any>>

    /** handleUserReaction — реакция на пост */
    @POST("/")
    suspend fun handleUserReaction(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): retrofit2.Response<Map<String, @JvmSuppressWildcards Any>>

    /** markMessagesAsRead — отметить прочитанным */
    @POST("/")
    suspend fun markMessagesAsRead(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): retrofit2.Response<Map<String, @JvmSuppressWildcards Any>>

    // ─── Posts ─────────────────────────────────────────────────

    // ⚠️ ВАЖНО: Сервер ВСЕГДА возвращает {success, data/...}, НЕ чистый массив!
    // Поэтому все функции возвращают Map, а список извлекается в ViewModel/CloudFunctionService.

    /** searchPostsByType — поиск постов по типу */
    @POST("/")
    suspend fun searchPostsByType(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): Map<String, @JvmSuppressWildcards Any>

    /** loadMorePosts — пагинация постов */
    @POST("/")
    suspend fun loadMorePosts(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): Map<String, @JvmSuppressWildcards Any>

    // ─── Chats ─────────────────────────────────────────────────

    /** loadChats — загрузить список чатов */
    @POST("/")
    suspend fun loadChats(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): Map<String, @JvmSuppressWildcards Any>

    /** loadMessages — загрузить сообщения чата */
    @POST("/")
    suspend fun loadMessages(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): Map<String, @JvmSuppressWildcards Any>

    // ─── Search ────────────────────────────────────────────────

    /** searchUsers — поиск пользователей по ключам */
    @POST("/")
    suspend fun searchUsers(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): Map<String, @JvmSuppressWildcards Any>

    /** getSearchKeys — получить ключи поиска */
    @POST("/")
    suspend fun getSearchKeys(
        @Body request: Map<String, @JvmSuppressWildcards Any>
    ): Map<String, @JvmSuppressWildcards Any>

    companion object {
        fun create(): ApiService {
            return NetworkModule.createApiService(ApiService::class.java)
        }
    }
}
