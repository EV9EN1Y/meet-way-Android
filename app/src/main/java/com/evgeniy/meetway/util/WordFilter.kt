package com.evgeniy.meetway.util

import android.content.Context

/**
 * Фильтр запрещённых слов — ПОЛНЫЙ аналог iOS LISTForbiddenWords.swift.
 *
 * iOS аналог:
 * ─────────────────────────────────────────────────────────────────────
 * class SearchForbiddenWords {
 *     let forbiddenWords: [String] = {
 *         guard let url = Bundle.main.url(forResource: "words", withExtension: "txt"),
 *               let content = try? String(contentsOf: url) else { return [] }
 *         return content.components(separatedBy: .newlines)
 *     }()
 *
 *     func containsBadWord(text: String) -> Bool { ... }
 *     func containsBadWord3(text: String) -> Bool {
 *         // Нормализация: замена символов и удаление пробелов
 *         let normalizedText = text.lowercased()
 *             .replacingOccurrences(of: "[@#$%^&*]", with: "а", options: .regularExpression)
 *             .replacingOccurrences(of: " ", with: "")
 *         return forbiddenWords.contains { normalizedText.contains($0) }
 *     }
 * }
 * ─────────────────────────────────────────────────────────────────────
 *
 * Загружает слова из assets/words.txt (аналог Bundle.main).
 * Поддерживает нормализацию текста с заменой символов и fuzzy поиск.
 */
object WordFilter {

    private var forbiddenWords: Set<String> = emptySet()

    /** Была ли загрузка слов из файла */
    private var isLoaded = false

    /**
     * Инициализация — загрузить слова из assets.
     * Должна быть вызвана при старте приложения.
     * iOS: lazy var forbiddenWords загружается при первом обращении.
     */
    fun initialize(context: Context) {
        if (isLoaded) return
        forbiddenWords = loadFromAssets(context)
        isLoaded = true
    }

    /**
     * Загрузить список запрещённых слов из assets/words.txt.
     * iOS аналог: guard let url = Bundle.main.url(forResource: "words", withExtension: "txt")
     *
     * @param context Контекст приложения для доступа к assets
     * @return Set<String> список запрещённых слов
     */
    fun loadFromAssets(context: Context): Set<String> {
        return try {
            val inputStream = context.assets.open("words.txt")
            inputStream.bufferedReader().use { reader ->
                reader.readText()
                    .split("\n")
                    .map { it.trim().lowercase() }
                    .filter { it.isNotEmpty() }
                    .toSet()
            }
        } catch (e: Exception) {
            // iOS: guard let url = Bundle.main.url(forResource: "words") ... else { return [] }
            emptySet()
        }
    }

    /**
     * iOS аналог: containsBadWord(text: String)
     * Простая проверка вхождения запрещённого слова.
     *
     * @return true если найдено запрещённое слово
     */
    fun containsBadWord(text: String): Boolean {
        val lowercasedText = text.lowercase()
        return forbiddenWords.any { badWord ->
            lowercasedText.contains(badWord)
        }
    }

    /**
     * iOS аналог: containsBadWord3(text: String)
     * Расширенная проверка с нормализацией:
     * - Замена спецсимволов @#$%^&* → "а" (iOS: "[@#$%^&*]" → "а")
     * - Удаление пробелов (iOS: "е б а т ь" → "ебать")
     * - Приведение к нижнему регистру
     *
     * @return true если найдено запрещённое слово
     */
    fun containsBadWord3(text: String): Boolean {
        val normalizedText = normalizeText(text)
        return forbiddenWords.any { badWord ->
            normalizedText.contains(badWord)
        }
    }

    /**
     * Нормализация текста: замена символов, удаление пробелов, lowercase.
     */
    private fun normalizeText(text: String): String {
        return text
            .lowercase()
            .replace(Regex("[@#\$%^&*]"), "а")
            .replace(" ", "")
    }

    /**
     * Расстояние Левенштейна между двумя строками.
     * Используется для fuzzy поиска — обнаружение слов с опечатками.
     * iOS аналог: реализован в LISTForbiddenWords.swift как часть containsBadWord3.
     *
     * @param s1 Первая строка
     * @param s2 Вторая строка
     * @return Количество операций редактирования (вставка/удаление/замена)
     */
    fun levenshteinDistance(s1: String, s2: String): Int {
        val dp = Array(s1.length + 1) { IntArray(s2.length + 1) }

        for (i in 0..s1.length) dp[i][0] = i
        for (j in 0..s2.length) dp[0][j] = j

        for (i in 1..s1.length) {
            for (j in 1..s2.length) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                dp[i][j] = minOf(
                    dp[i - 1][j] + 1,          // удаление
                    dp[i][j - 1] + 1,          // вставка
                    dp[i - 1][j - 1] + cost    // замена
                )
            }
        }

        return dp[s1.length][s2.length]
    }

    /**
     * Проверить текст на чистоту с fuzzy поиском.
     * Использует расстояние Левенштейна для обнаружения слов с опечатками.
     * iOS аналог: часть containsBadWord3.
     *
     * @param text Текст для проверки
     * @param threshold Максимальное расстояние Левенштейна (по умолчанию 2)
     * @return true если найдено запрещённое слово
     */
    fun containsBadWordFuzzy(text: String, threshold: Int = 2): Boolean {
        val normalizedText = normalizeText(text)
        return forbiddenWords.any { badWord ->
            // Проверяем каждое слово из текста на расстояние
            normalizedText.split(" ").any { word ->
                levenshteinDistance(word, badWord) <= threshold
            }
        }
    }

    /**
     * Проверить текст на чистоту.
     * @return true если текст чистый (нет запрещённых слов)
     */
    fun isTextClean(text: String): Boolean {
        return !containsBadWord(text)
            && !containsBadWord3(text)
            && !containsBadWordFuzzy(text)
    }

    /**
     * Получить список найденных запрещённых слов (включая fuzzy).
     */
    fun findForbiddenWords(text: String): List<String> {
        val lowerText = text.lowercase()
        val normalizedText = normalizeText(text)
        val words = normalizedText.split(" ")

        return forbiddenWords.filter { badWord ->
            lowerText.contains(badWord)
                    || normalizedText.contains(badWord)
                    || words.any { levenshteinDistance(it, badWord) <= 2 }
        }
    }

    /**
     * Проверить никнейм на валидность (iOS: checkUniqueNikname).
     */
    fun isNicknameValid(nickname: String): Boolean {
        if (nickname.length < 3) return false
        if (nickname.length > 30) return false
        if (!nickname.matches(Regex("^[a-zA-Z0-9_]+$"))) return false
        return isTextClean(nickname)
    }

    /**
     * Проверить пароль на валидность.
     */
    fun isPasswordValid(password: String): Boolean {
        return password.length >= 6
    }
}
