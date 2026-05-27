package com.evgeniy.meetway.ui.screens.locations

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.evgeniy.meetway.viewmodel.ProfileViewModel

/**
 * Места другого пользователя — полный аналог iOS [PlasesUserView.swift] (680 строк).
 *
 * iOS оригинал содержит:
 * ─────────────────────────────────────────────
 * • Профиль пользователя (аватар, имя, профессия, страна) через viewModel.AlienAvatarImage
 * • Панель навигации с кнопкой «Назад» и названием страны (viewModel.nameCoutryPlace)
 * • Карточки мест с фото (Yandex Object Storage), названием (place.place) и комментарием (place.comment2)
 * • Полноэкранный просмотр фото (viewModel.showAlertPhoto)
 * • Анимации появления (scrollOffset 70→0)
 * • Нижняя панель (TabBar) с навигацией: профиль, чаты, поиск, настройки
 * • Pull-to-refresh (через ScrollView)
 * • Цветовая тема через viewModel.userProfileAlien.themeColor
 *
 * Android реализация:
 * ─────────────────────────────────────────────
 * • Delegated to [PlasesScreen] with isOwner=false
 * • Использует profileViewModel.alienProfile/AlienAvatar/alienLocales
 * • Показывает аватар + профиль (activeProfile/activeAvatar)
 * • Загружает фото мест через alienUid (loadPlaceImageForUser)
 * • Карточки в read-only (без кнопок редактирования/удаления)
 * • Полноэкранный просмотр фото (zoom/pinch)
 * • Нижний бар только с навигацией (без кнопки +)
 * • Анимация появления через AnimatedVisibility + PlaceCard
 */
@Composable
fun PlasesUserViewScreen(
    navController: NavController,
    countryId: String = "",
    countryName: String = "",
    profileViewModel: ProfileViewModel = viewModel()
) {
    // isOwner=false → read-only: алерт/редактор/удаление скрыты
    PlasesScreen(
        navController = navController,
        countryId = countryId,
        countryName = countryName,
        profileViewModel = profileViewModel,
        isOwner = false
    )
}
