package com.evgeniy.meetway.util

/**
 * Android-аналог iOS ++Extentions.swift.
 * Добавляет поддержку свайпа назад (жестом) для экранов без ActionBar.
 *
 * iOS аналог:
 * extension View {
 *     func addSwipeBackGesture(action: @escaping () -> Void) -> some View {
 *         self.gesture(DragGesture().onEnded { value in
 *             if value.startLocation.x < 50 && value.translation.width > 80 { action() }
 *         })
 *     }
 * }
 */
object SwipeBackUtils {

    /**
     * Минимальное расстояние свайпа (в пикселях) для активации.
     * iOS: translation.width > 80
     */
    const val MIN_SWIPE_DISTANCE = 200f

    /**
     * Зона начала жеста от левого края (в пикселях).
     * iOS: startLocation.x < 50
     */
    const val EDGE_THRESHOLD = 150f

    /**
     * Проверить, является ли жест свайпом назад.
     *
     * @param startX Координата X начала касания
     * @param translationX Горизонтальное смещение
     * @return true если жест распознан как свайп назад
     */
    fun isSwipeBack(startX: Float, translationX: Float): Boolean {
        return startX < EDGE_THRESHOLD && translationX > MIN_SWIPE_DISTANCE
    }
}
