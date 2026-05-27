package com.evgeniy.meetway.service

import android.util.Log
import com.evgeniy.meetway.data.model.UserAuth
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.tasks.await

/**
 * Firebase сервисы — аналог FireBaseManager из iOS.
 *
 * ⚠️ Используем non-KTX API (Firebase BoM 34+ не содержит KTX модулей).
 */
object FirebaseService {

    private const val TAG = "FirebaseService"

    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val firestore: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    // ─── Auth ───────────────────────────────────────────────────

    /**
     * Регистрация нового пользователя.
     * Аналог registrNewUser() из iOS FireBaseManager.
     */
    suspend fun registerUser(userData: UserAuth): Result<String> {
        return try {
            val result = auth.createUserWithEmailAndPassword(
                userData.email, userData.password
            ).await()

            result.user?.sendEmailVerification()?.await()

            val uid = result.user?.uid
            if (uid != null) {
                val userMap = mapOf(
                    "name" to userData.name,
                    "email" to userData.email,
                    "nickName" to userData.nickName,
                    "created_at" to System.currentTimeMillis()
                )
                firestore.collection("users").document(uid).set(userMap).await()
                Result.success(uid)
            } else {
                Result.failure(Exception("UID is null after registration"))
            }
        } catch (e: FirebaseAuthException) {
            Log.e(TAG, "Registration failed: ${e.errorCode}", e)
            Result.failure(e)
        } catch (e: Exception) {
            Log.e(TAG, "Registration failed", e)
            Result.failure(e)
        }
    }

    /**
     * Вход по email/паролю.
     */
    suspend fun login(email: String, password: String): Result<String> {
        return try {
            val result = auth.signInWithEmailAndPassword(email, password).await()
            val uid = result.user?.uid
            if (uid != null) {
                Result.success(uid)
            } else {
                Result.failure(Exception("UID is null after login"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Login failed", e)
            Result.failure(e)
        }
    }

    /**
     * Восстановление пароля — iOS аналог resetPassword(email:) в FireBaseManager.
     *
     * iOS:
     * func resetPassword(email: String, completion: @escaping (Bool) -> Void) {
     *     Auth.auth().sendPasswordReset(withEmail: email) { error in
     *         completion(error == nil)
     *     }
     * }
     */
    suspend fun resetPassword(email: String): Result<Unit> {
        return try {
            auth.sendPasswordResetEmail(email).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Password reset failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Выход.
     */
    fun logout() {
        auth.signOut()
    }

    /**
     * Текущий UID.
     */
    fun currentUid(): String? = auth.currentUser?.uid

    /**
     * Проверить, авторизован ли пользователь.
     */
    fun isLoggedIn(): Boolean = auth.currentUser != null

    // ─── Firestore ──────────────────────────────────────────────

    /**
     * Получить данные пользователя из Firestore.
     */
    suspend fun getUserData(uid: String): Result<Map<String, Any?>> {
        return try {
            val doc = firestore.collection("users").document(uid).get().await()
            if (doc.exists()) {
                @Suppress("UNCHECKED_CAST")
                Result.success(doc.data as? Map<String, Any?> ?: emptyMap())
            } else {
                Result.failure(Exception("User document not found"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Обновить данные пользователя.
     */
    suspend fun updateUserData(uid: String, data: Map<String, Any?>): Result<Unit> {
        return try {
            firestore.collection("users").document(uid).update(data).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ─── Push / Messaging ───────────────────────────────────────

    /**
     * Получить FCM токен.
     */
    suspend fun getFcmToken(): Result<String> {
        return try {
            val token = FirebaseMessaging.getInstance().token.await()
            Result.success(token)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Подписаться на топик (для уведомлений).
     */
    suspend fun subscribeToTopic(topic: String): Result<Unit> {
        return try {
            FirebaseMessaging.getInstance().subscribeToTopic(topic).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
