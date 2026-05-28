package com.evgeniy.meetway.ui.screens.locations

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.evgeniy.meetway.data.model.LocationInfo
import com.evgeniy.meetway.data.model.LocatesUser
import android.util.Log
import com.evgeniy.meetway.data.model.Place
import com.evgeniy.meetway.service.ObjectStorageService
import com.evgeniy.meetway.ui.theme.AppColorScheme
import com.evgeniy.meetway.ui.theme.LocalAppColors
import com.evgeniy.meetway.viewmodel.ProfileViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.util.UUID
import androidx.activity.result.PickVisualMediaRequest

/**
 * Экран "Места в стране" — полный порт iOS Plases.swift.
 *
 * Функционал:
 * - Аватар + профиль в хедере (как iOS)
 * - Навбар с кнопкой назад и названием страны
 * - Список мест с фото, названием и описанием
 * - PhotosPicker для фото
 * - Yandex OOS загрузка/скачивание/удаление фото
 * - Полноэкранный просмотр фото (zoom/pinch)
 * - Редактирование/удаление места
 * - Добавление нового места
 * - Drag & drop перестановка (кнопками вверх/вниз)
 * - Анимации появления
 * - Loading overlay
 * - Delete confirmation alert
 * - Empty state
 *
 * @param isOwner true = можно редактировать/добавлять/удалять, false = read-only
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlasesScreen(
    navController: NavController,
    countryId: String = "",
    countryName: String = "",
    profileViewModel: ProfileViewModel = viewModel(LocalContext.current as androidx.activity.ComponentActivity),
    isOwner: Boolean = true
) {
    val appColors = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp

    // ─── Состояния из ViewModel ─────────────────────────────────
    val userProfile by profileViewModel.userProfile.collectAsState()
    val myAvatar by profileViewModel.myAvatar.collectAsState()
    val userLocales by profileViewModel.userLocales.collectAsState()
    val myUid by profileViewModel.myUid.collectAsState()
    val loadedImages by profileViewModel.loadedImages.collectAsState()

    // ─── Чужой профиль (аналог iOS viewModel.userProfileAlien/AlienAvatarImage) ─
    val alienProfile by profileViewModel.alienProfile.collectAsState()
    val alienAvatar by profileViewModel.alienAvatar.collectAsState()
    val alienLocales by profileViewModel.alienLocales.collectAsState()
    val alienUid by profileViewModel.alienUid.collectAsState()

    // ─── Активные данные (свои или чужие — iOS: тернарник) ─────
    val activeProfile = if (isOwner) userProfile else alienProfile
    val activeAvatar = if (isOwner) myAvatar else alienAvatar
    val activeLocales = if (isOwner) userLocales else alienLocales

    // ─── Локальные состояния (iOS: @State variables) ────────────
    var showCustomAlert by remember { mutableStateOf(false) }
    var showAlertReadactTownPlace by remember { mutableStateOf(false) }
    var tapDeletePlace by remember { mutableStateOf(false) }
    var isPhotoPickerPresented by remember { mutableStateOf(false) }
    var isLoadingCreatedNewCountry by remember { mutableStateOf(false) }
    var showFullscreenImage by remember { mutableStateOf<Bitmap?>(null) }

    // Поля для добавления/редактирования
    var newPlaceName by remember { mutableStateOf("") }
    var newPlaceComment by remember { mutableStateOf("") }
    var newPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var newPhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Редактирование
    var editPlaceId by remember { mutableStateOf("") }
    var editPlaceName by remember { mutableStateOf("") }
    var editPlaceComment by remember { mutableStateOf("") }
    var editCountryIndex by remember { mutableIntStateOf(0) }
    var editPlaceIndex by remember { mutableIntStateOf(0) }
    var editNewPhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Фокусы
    var fieldFocus1 by remember { mutableStateOf(false) }
    var fieldFocus2 by remember { mutableStateOf(false) }

    // Анимация скролла (iOS: scrollOffset)
    var scrollOffset by remember { mutableFloatStateOf(70f) }

    // ─── PhotoPicker (iOS: PhotosPicker) ─────────────────────────
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            newPhotoUri = uri
            scope.launch {
                val bitmap = loadBitmapFromUri(context, uri)
                newPhotoBitmap = bitmap
            }
        }
    }

    val editPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val bitmap = loadBitmapFromUri(context, uri)
                editNewPhotoBitmap = bitmap
            }
        }
    }

    // ─── Находим выбранную страну (аналог iOS viewModel.idPlase) ──
    val selectedLocation = activeLocales.arrayLocateInfo.find { it.id == countryId }
    Log.d("PlasesScreen", "🔍 isOwner=$isOwner, countryId=$countryId, countryName=$countryName")
    Log.d("PlasesScreen", "📦 activeLocales.count=${activeLocales.arrayLocateInfo.size}")
    activeLocales.arrayLocateInfo.forEach { loc ->
        Log.d("PlasesScreen", "  🏳️ country='${loc.country}' id='${loc.id}' places=${loc.place.size}")
        loc.place.forEach { p ->
            Log.d("PlasesScreen", "    📍 place='${p.place}' url='${p.url1.take(50)}'")
        }
    }
    Log.d("PlasesScreen", "🎯 selectedLocation=${selectedLocation?.country} places=${selectedLocation?.place?.size}")

    // ─── Фон экрана ─────────────────────────────────────────────
    Box(modifier = Modifier.fillMaxSize().background(Color.White)) {

        // ─── Loading overlay (iOS: LoadingOverlay2) ─────────────
        if (isLoadingCreatedNewCountry) {
            LoadingOverlay2()
        }

        Column(modifier = Modifier.fillMaxSize()) {

            // ─── ВЕРХНЯЯ ПАНЕЛЬ: АВАТАР + ПРОФИЛЬ (iOS: HStack в PlasesUserView.swift) ──
            // Показываем для владельца И для чужого профиля
            AnimatedVisibility(
                visible = true,
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 35.dp, start = 10.dp, end = 10.dp)
                        .height(100.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(15.dp)
                ) {
                    // Аватар (iOS: viewModel.AlienAvatarImage / alienAvatar)
                    Box(modifier = Modifier.size(100.dp).padding(top = 0.dp)) {
                        val avatarBitmap = activeAvatar
                        if (avatarBitmap != null) {
                            Image(
                                bitmap = avatarBitmap.asImageBitmap(),
                                contentDescription = "Аватар",
                                modifier = Modifier
                                    .size(100.dp)
                                    .clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(100.dp)
                                    .clip(RoundedCornerShape(30.dp))
                                    .background(Color.Gray.copy(alpha = 0.3f))
                            )
                        }
                    }

                    // Текст справа от аватарки (iOS: name / profession / country)
                    Column(
                        modifier = Modifier.weight(1f).padding(top = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = activeProfile.name,
                            fontWeight = FontWeight.Black,
                            fontSize = 25.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = activeProfile.profession,
                            fontWeight = FontWeight.Medium,
                            fontSize = 18.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = activeProfile.country,
                            fontWeight = FontWeight.Medium,
                            fontSize = 18.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // ─── НАВБАР (iOS: кнопка назад + название страны) ────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .padding(top = 10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .background(
                            color = appColors.barFont,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = appColors.btnBigEmptyBorder,
                            shape = RoundedCornerShape(16.dp)
                        )
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Кнопка назад
                        IconButton(
                            onClick = { navController.popBackStack() },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Назад",
                                tint = Color.Black
                            )
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        // Название страны
                        Text(
                            text = countryName.ifEmpty { "Места" },
                            fontWeight = FontWeight.Black,
                            fontSize = 22.sp,
                            color = appColors.textBlackForeAll
                        )

                        Spacer(modifier = Modifier.weight(1f))

                        // Баланс (пустой spacer как в iOS)
                        Spacer(modifier = Modifier.size(36.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // ─── ОСНОВНОЙ КОНТЕНТ: Список мест ──────────────────
            Box(modifier = Modifier.weight(1f)) {

                if (selectedLocation == null || selectedLocation.place.isEmpty()) {
                    // Empty state
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Default.LocationOff,
                                contentDescription = "Мест нет",
                                modifier = Modifier.size(64.dp),
                                tint = Color.Gray
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text("Нет мест в этой стране", fontSize = 16.sp, color = Color.Gray)
                            if (isOwner) {
                                Text("Нажмите + внизу чтобы добавить", fontSize = 13.sp, color = Color.Gray)
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        // Прозрачный spacer (iOS: Color.clear frame height 50)
                        item { Spacer(modifier = Modifier.height(10.dp)) }

                        itemsIndexed(
                            items = selectedLocation.place,
                            key = { _, place -> place.idPlace }
                        ) { localPlaceIndex, place ->
                            PlaceCard(
                                place = place,
                                appColors = appColors,
                                index = localPlaceIndex,
                                totalCount = selectedLocation.place.size,
                                isOwner = isOwner,
                                onEdit = {
                                    editPlaceId = place.idPlace
                                    editPlaceName = place.place
                                    editPlaceComment = place.comment2
                                    editNewPhotoBitmap = null
                                    // Находим глобальные индексы
                                    val ci = userLocales.arrayLocateInfo.indexOfFirst { it.id == countryId }
                                    if (ci >= 0 && localPlaceIndex < userLocales.arrayLocateInfo[ci].place.size) {
                                        editCountryIndex = ci
                                        editPlaceIndex = localPlaceIndex
                                    }
                                    showAlertReadactTownPlace = true
                                },
                                onDelete = {
                                    editPlaceId = place.idPlace
                                    editPlaceName = place.place
                                    val ci = userLocales.arrayLocateInfo.indexOfFirst { it.id == countryId }
                                    if (ci >= 0 && localPlaceIndex < userLocales.arrayLocateInfo[ci].place.size) {
                                        editCountryIndex = ci
                                        editPlaceIndex = localPlaceIndex
                                    }
                                    tapDeletePlace = true
                                },
                                onImageClick = { bitmap ->
                                    if (bitmap != null) {
                                        showFullscreenImage = bitmap
                                    }
                                },
                                onImageLoad = { placeId, url ->
                                    if (!loadedImages.containsKey(placeId) && url.isNotEmpty()) {
                                        // Для чужого профиля используем alienUid (iOS: AlienidProffile)
                                        if (isOwner) {
                                            profileViewModel.loadPlaceImage(placeId, url)
                                        } else {
                                            profileViewModel.loadPlaceImageForUser(placeId, url, alienUid)
                                        }
                                    }
                                },
                                onMoveUp = {
                                    if (localPlaceIndex > 0) {
                                        val ci = userLocales.arrayLocateInfo.indexOfFirst { it.id == countryId }
                                        profileViewModel.movePlaceInCountry(ci, localPlaceIndex, localPlaceIndex - 1)
                                    }
                                },
                                onMoveDown = {
                                    if (localPlaceIndex < selectedLocation.place.size - 1) {
                                        val ci = userLocales.arrayLocateInfo.indexOfFirst { it.id == countryId }
                                        profileViewModel.movePlaceInCountry(ci, localPlaceIndex, localPlaceIndex + 1)
                                    }
                                }
                            )
                        }

                        item { Spacer(modifier = Modifier.height(70.dp)) }
                    }
                }
            }

            // ─── НИЖНИЙ БАР (iOS: TabBar из PlasesUserView.swift) ──
            // Показываем для владельца (с кнопкой +) и для чужого профиля (только навигация)
            BottomActionBar(
                appColors = appColors,
                isOwner = isOwner,
                onAddClick = {
                    newPlaceName = ""
                    newPlaceComment = ""
                    newPhotoBitmap = null
                    newPhotoUri = null
                    showCustomAlert = true
                },
                onProfileClick = { navController.navigate("first_scrin") { popUpTo("first_scrin") { inclusive = true } } },
                onChatsClick = { navController.navigate("list_all_my_chats") },
                onSearchClick = { navController.navigate("search_screen") },
                onSettingsClick = { navController.navigate("setting_screen") }
            )
        }

        // ─── ДИАЛОГ: Добавить новое место (iOS: showCustomAlert) ──
        if (showCustomAlert) {
            AddPlaceDialog(
                appColors = appColors,
                placeName = newPlaceName,
                onPlaceNameChange = { newPlaceName = it },
                placeComment = newPlaceComment,
                onPlaceCommentChange = { newPlaceComment = it },
                photoBitmap = newPhotoBitmap,
                onPhotoClick = { photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onSave = {
                    if (newPlaceName.isNotBlank()) {
                        isLoadingCreatedNewCountry = true
                        showCustomAlert = false

                        scope.launch {
                            val imageToUpload = newPhotoBitmap
                            if (imageToUpload != null) {
                                val result = withContext(Dispatchers.IO) {
                                    ObjectStorageService.uploadImage(imageToUpload, myUid)
                                }
                                result.onSuccess { url ->
                                    profileViewModel.addPlaceToCountry(
                                        countryId = countryId,
                                        namePlace = newPlaceName,
                                        commentPlace = newPlaceComment,
                                        url1 = url,
                                        url2 = "",
                                        idPlace = UUID.randomUUID().toString()
                                    )
                                    profileViewModel.updateUserDataLocatesUser {
                                        profileViewModel.udateSearchKeys()
                                        isLoadingCreatedNewCountry = false
                                    }
                                }.onFailure {
                                    isLoadingCreatedNewCountry = false
                                }
                            } else {
                                // Без фото — сохраняем с заглушкой
                                profileViewModel.addPlaceToCountry(
                                    countryId = countryId,
                                    namePlace = newPlaceName,
                                    commentPlace = newPlaceComment,
                                    url1 = "",
                                    url2 = "",
                                    idPlace = UUID.randomUUID().toString()
                                )
                                profileViewModel.updateUserDataLocatesUser {
                                    profileViewModel.udateSearchKeys()
                                    isLoadingCreatedNewCountry = false
                                }
                            }
                        }
                    }
                },
                onCancel = { showCustomAlert = false }
            )
        }

        // ─── ДИАЛОГ: Редактировать/удалить место (iOS: showAlertReadactTownPlace) ──
        if (showAlertReadactTownPlace) {
            EditPlaceDialog(
                appColors = appColors,
                existingBitmap = loadedImages[editPlaceId],
                newPhotoBitmap = editNewPhotoBitmap,
                placeName = editPlaceName,
                onPlaceNameChange = { editPlaceName = it },
                placeComment = editPlaceComment,
                onPlaceCommentChange = { editPlaceComment = it },
                onPhotoClick = { editPhotoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onDeleteClick = { tapDeletePlace = true },
                onSave = {
                    isLoadingCreatedNewCountry = true
                    showAlertReadactTownPlace = false

                    scope.launch {
                        val imageToUpload = editNewPhotoBitmap
                        if (imageToUpload != null) {
                            val result = withContext(Dispatchers.IO) {
                                ObjectStorageService.uploadImage(imageToUpload, myUid)
                            }
                            result.onSuccess { url ->
                                profileViewModel.updatePlaceInCountry(
                                    editCountryIndex, editPlaceIndex,
                                    editPlaceName, editPlaceComment, url
                                )
                            }.onFailure {
                                // Сохраняем без изменения фото
                                profileViewModel.updatePlaceInCountry(
                                    editCountryIndex, editPlaceIndex,
                                    editPlaceName, editPlaceComment, null
                                )
                            }
                        } else {
                            profileViewModel.updatePlaceInCountry(
                                editCountryIndex, editPlaceIndex,
                                editPlaceName, editPlaceComment, null
                            )
                        }
                        profileViewModel.updateUserDataLocatesUser {
                            profileViewModel.udateSearchKeys()
                            isLoadingCreatedNewCountry = false
                        }
                    }
                },
                onCancel = { showAlertReadactTownPlace = false }
            )
        }

        // ─── ДИАЛОГ: Подтверждение удаления (iOS: tapDeletePlace) ──
        if (tapDeletePlace) {
            AlertDialog(
                onDismissRequest = { tapDeletePlace = false },
                title = {
                    Text(
                        "Удалить место \"$editPlaceName\" в стране \"$countryName\"?",
                        fontWeight = FontWeight.Bold
                    )
                },
                text = { Text("Это действие нельзя отменить") },
                confirmButton = {
                    Button(
                        onClick = {
                            profileViewModel.removePlaceFromCountry(editCountryIndex, editPlaceIndex)
                            profileViewModel.updateUserDataLocatesUser {
                                profileViewModel.udateSearchKeys()
                                tapDeletePlace = false
                                showAlertReadactTownPlace = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                    ) {
                        Text("Удалить навсегда", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { tapDeletePlace = false }) {
                        Text("Отмена")
                    }
                }
            )
        }

        // ─── ПОЛНОЭКРАННОЕ ФОТО (iOS: FullscreenImageView) ──────
        showFullscreenImage?.let { bitmap ->
            FullscreenImageDialog(
                imageBitmap = bitmap,
                onDismiss = { showFullscreenImage = null }
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════
// КОМПОНЕНТЫ
// ═══════════════════════════════════════════════════════════════════════

/**
 * Карточка места — полный iOS-порт.
 */
@Composable
private fun PlaceCard(
    place: Place,
    appColors: AppColorScheme,
    index: Int,
    totalCount: Int,
    isOwner: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onImageClick: (Bitmap?) -> Unit,
    onImageLoad: (String, String) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    // Анимация появления (iOS: implicit animations)
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index * 80L) // Каскадное появление
        visible = true
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { it / 2 }
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(4.dp, RoundedCornerShape(20.dp))
                .background(Color.White.copy(alpha = 0.7f)),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = Color.Black.copy(alpha = 0.3f),
                        shape = RoundedCornerShape(20.dp)
                    )
                    .padding(vertical = 8.dp)
            ) {
                // Название и комментарий (iOS: VStack с Text)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp)
                ) {
                    Text(
                        text = place.place,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        color = appColors.textBlackForeAll
                    )
                    if (place.comment2.isNotEmpty()) {
                        Text(
                            text = place.comment2,
                            fontWeight = FontWeight.Normal,
                            fontSize = 18.sp,
                            color = appColors.textBlackForeAll
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Фото места (iOS: ZStack с картинкой)
                Box(modifier = Modifier.padding(horizontal = 10.dp)) {
                    // Загружаем фото через ObjectStorage (iOS: storage.downloadImage)
                    LaunchedEffect(place.idPlace) {
                        if (place.url1.isNotEmpty()) {
                            onImageLoad(place.idPlace, place.url1)
                        }
                    }

                    val loadedBitmap = remember(place.idPlace) {
                        mutableStateOf<Bitmap?>(null)
                    }

                    // Получаем Bitmap из ViewModel loadedImages или загружаем сами
                    var displayBitmap by remember { mutableStateOf<Bitmap?>(null) }

                    // Загружаем фото через ObjectStorageService (SigV4)
                    LaunchedEffect(place.url1) {
                        if (place.url1.isNotEmpty()) {
                            val photoUuid = place.url1.substringAfterLast("/").removeSuffix(".jpg")
                            // Извлекаем userId из URL: users/{userId}/{photoUuid}.jpg
                            val parts = place.url1.split("/")
                            val userId = if (parts.size >= 2) {
                                parts[parts.size - 2] // userId перед photoUuid
                            } else ""
                            Log.d("PlaceCard", "📥 Загрузка фото: userId=$userId, photoUuid=$photoUuid")
                            val result = withContext(Dispatchers.IO) {
                                ObjectStorageService.downloadImage(photoUuid, userId)
                            }
                            result.onSuccess { bitmap ->
                                displayBitmap = bitmap
                                Log.d("PlaceCard", "✅ Фото загружено: ${bitmap.width}x${bitmap.height}")
                            }.onFailure { e ->
                                Log.e("PlaceCard", "❌ Ошибка загрузки фото: ${e.message}")
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(20.dp))
                    ) {
                        if (displayBitmap != null) {
                            Image(
                                bitmap = displayBitmap!!.asImageBitmap(),
                                contentDescription = "Фото места",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable { onImageClick(displayBitmap) },
                                contentScale = ContentScale.Crop
                            )
                        } else if (place.url1.isNotEmpty()) {
                            // Placeholder загрузки
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(appColors.textFieldBackG),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(32.dp),
                                    color = appColors.btnBigBackG
                                )
                            }
                        } else {
                            // Нет фото — светло-серый фон
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Gray.copy(alpha = 0.1f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Photo,
                                    contentDescription = "Нет фото",
                                    modifier = Modifier.size(48.dp),
                                    tint = Color.Gray.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }

                // ─── Нижняя панель: кнопки управления (только для владельца) ──
                if (isOwner) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Drag & drop кнопки (iOS: перестановка)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = onMoveUp,
                                enabled = index > 0,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.KeyboardArrowUp,
                                    contentDescription = "Вверх",
                                    tint = if (index > 0) appColors.btnBigBackG else Color.Gray
                                )
                            }
                            IconButton(
                                onClick = onMoveDown,
                                enabled = index < totalCount - 1,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Вниз",
                                    tint = if (index < totalCount - 1) appColors.btnBigBackG else Color.Gray
                                )
                            }
                        }

                        // Кнопка редактирования (iOS: gearshape.fill)
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = "Редактировать",
                                tint = appColors.bigCardJobScope,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Диалог добавления нового места — порт iOS showCustomAlert.
 */
@Composable
private fun AddPlaceDialog(
    appColors: AppColorScheme,
    placeName: String,
    onPlaceNameChange: (String) -> Unit,
    placeComment: String,
    onPlaceCommentChange: (String) -> Unit,
    photoBitmap: Bitmap?,
    onPhotoClick: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Фон с blur-эффектом (iOS: Rectangle с blur)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.13f))
                    .clickable { onCancel() }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(200.dp))

                Card(
                    modifier = Modifier
                        .width(340.dp)
                        .shadow(10.dp, RoundedCornerShape(15.dp)),
                    shape = RoundedCornerShape(15.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.9f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            "Добавить новое место",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = appColors.textBlackForeAll
                        )

                        // Название места
                        Column {
                            Text(
                                "Место / город",
                                fontSize = 12.sp,
                                color = Color.Black
                            )
                            OutlinedTextField(
                                value = placeName,
                                onValueChange = onPlaceNameChange,
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color.Black.copy(alpha = 0.5f),
                                    unfocusedBorderColor = Color.Black.copy(alpha = 0.5f)
                                )
                            )
                        }

                        // Комментарий
                        Column {
                            Text(
                                "Комментарий к месту",
                                fontSize = 12.sp,
                                color = Color.Black
                            )
                            OutlinedTextField(
                                value = placeComment,
                                onValueChange = onPlaceCommentChange,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 60.dp, max = 150.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color.Black.copy(alpha = 0.5f),
                                    unfocusedBorderColor = Color.Black.copy(alpha = 0.5f)
                                )
                            )
                        }

                        // Фото
                        Text(
                            "Фотография места",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = appColors.textBlackForeAll
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color.Gray.copy(alpha = 0.1f))
                                .clickable { onPhotoClick() },
                            contentAlignment = Alignment.Center
                        ) {
                            if (photoBitmap != null) {
                                Image(
                                    bitmap = photoBitmap.asImageBitmap(),
                                    contentDescription = "Выбранное фото",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(
                                    Icons.Default.Photo,
                                    contentDescription = "Добавить фото",
                                    modifier = Modifier.size(60.dp),
                                    tint = Color.Gray.copy(alpha = 0.5f)
                                )
                            }
                        }

                        // Кнопки
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            OutlinedButton(
                                onClick = onCancel,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Отмена", color = appColors.alertForeDelete)
                            }

                            Button(
                                onClick = onSave,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                            ) {
                                Text("Сохранить", color = Color.White)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(200.dp))
            }
        }
    }
}

/**
 * Диалог редактирования места — полный порт iOS showAlertReadactTownPlace.
 */
@Composable
private fun EditPlaceDialog(
    appColors: AppColorScheme,
    existingBitmap: Bitmap?,
    newPhotoBitmap: Bitmap?,
    placeName: String,
    onPlaceNameChange: (String) -> Unit,
    placeComment: String,
    onPlaceCommentChange: (String) -> Unit,
    onPhotoClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(20.dp, RoundedCornerShape(35.dp)),
                shape = RoundedCornerShape(35.dp),
                colors = CardDefaults.cardColors(containerColor = appColors.alertBackG)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 700.dp)
                        .padding(16.dp)
                ) {
                    // Заголовок с кнопкой удаления
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Редактировать место: $placeName",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = appColors.textBlackForeAll,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onDeleteClick,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Удалить",
                                tint = Color.Red,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Контент с вертикальным скроллом
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 500.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Фото
                        Column {
                            Text(
                                "Фотография места",
                                fontSize = 14.sp,
                                color = Color.Black.copy(alpha = 0.7f)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(200.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color.Gray.copy(alpha = 0.1f))
                                    .clickable { onPhotoClick() },
                                contentAlignment = Alignment.Center
                            ) {
                                val displayBitmap = newPhotoBitmap ?: existingBitmap
                                if (displayBitmap != null) {
                                    Image(
                                        bitmap = displayBitmap.asImageBitmap(),
                                        contentDescription = "Фото места",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            Icons.Default.Photo,
                                            contentDescription = "Нет фото",
                                            modifier = Modifier.size(48.dp),
                                            tint = Color.Gray.copy(alpha = 0.5f)
                                        )
                                        Text("Нажмите чтобы добавить фото", fontSize = 12.sp, color = Color.Gray)
                                    }
                                }

                                // Кнопка камеры (iOS: camera.circle.fill)
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(8.dp)
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.6f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.CameraAlt,
                                        contentDescription = "Изменить фото",
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }

                        // Название
                        Column {
                            Text(
                                "Название места",
                                fontSize = 14.sp,
                                color = Color.Black.copy(alpha = 0.7f)
                            )
                            OutlinedTextField(
                                value = placeName,
                                onValueChange = onPlaceNameChange,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 40.dp, max = 80.dp),
                                textStyle = LocalTextStyle.current.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = appColors.textFieldForeBorder,
                                    unfocusedBorderColor = Color.Gray.copy(alpha = 0.3f)
                                )
                            )
                        }

                        // Описание
                        Column {
                            Text(
                                "Комментарий к месту",
                                fontSize = 14.sp,
                                color = Color.Black.copy(alpha = 0.7f)
                            )
                            OutlinedTextField(
                                value = placeComment,
                                onValueChange = onPlaceCommentChange,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 60.dp, max = 120.dp),
                                textStyle = LocalTextStyle.current.copy(fontSize = 16.sp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = appColors.textFieldForeBorder,
                                    unfocusedBorderColor = Color.Gray.copy(alpha = 0.3f)
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    // Кнопки внизу
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, appColors.alertForeDelete)
                        ) {
                            Text("Отмена", color = appColors.alertForeDelete)
                        }

                        Button(
                            onClick = onSave,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = appColors.alertBtnBackG)
                        ) {
                            Text("Сохранить", color = appColors.alertBtnForeG)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Полноэкранный просмотр фото (iOS: FullscreenImageView).
 * С поддержкой zoom/pinch/double-tap.
 */
@Composable
private fun FullscreenImageDialog(
    imageBitmap: Bitmap,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTransformGestures { _: Offset, pan: Offset, zoom: Float, _: Float ->
                        scale = (scale * zoom).coerceIn(0.5f, 5f)
                        offset = Offset(
                            (offset.x + pan.x).coerceIn(-500f, 500f),
                            (offset.y + pan.y).coerceIn(-500f, 500f)
                        )
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            scale = if (scale > 1f) 1f else 2.5f
                            offset = Offset.Zero
                        },
                        onTap = { onDismiss() }
                    )
                }
        ) {
            Image(
                bitmap = imageBitmap.asImageBitmap(),
                contentDescription = "Полноэкранное фото",
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    ),
                contentScale = ContentScale.Fit
            )

            // Кнопка закрытия (X) в правом верхнем углу
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .size(40.dp)
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape)
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Закрыть",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

/**
 * Нижняя панель (iOS: TabBar из PlasesUserView.swift).
 * Для владельца — полный бар с кнопкой +, для чужого профиля — только навигация (без +).
 */
@Composable
private fun BottomActionBar(
    appColors: AppColorScheme,
    isOwner: Boolean = true,
    onAddClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onChatsClick: () -> Unit = {},
    onSearchClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {}
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp, top = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .height(56.dp)
                .shadow(6.dp, RoundedCornerShape(28.dp))
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.3f),
                            Color.Gray
                        )
                    ),
                    shape = RoundedCornerShape(28.dp)
                )
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.3f),
                    shape = RoundedCornerShape(28.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Кнопка "я" (iOS: person.fill)
                IconButton(onClick = onProfileClick) {
                    Icon(Icons.Default.Person, contentDescription = "Профиль",
                        tint = appColors.barIconForeG, modifier = Modifier.size(22.dp))
                }

                // Кнопка "чаты" (iOS: list.bullet.rectangle.fill)
                IconButton(onClick = onChatsClick) {
                    Icon(Icons.Default.Chat, contentDescription = "Чаты",
                        tint = appColors.barIconForeG, modifier = Modifier.size(22.dp))
                }

                // Центральная кнопка + (только для владельца)
                if (isOwner) {
                    FloatingActionButton(
                        onClick = onAddClick,
                        modifier = Modifier.size(52.dp).offset(y = (-8).dp),
                        containerColor = appColors.barSelectBackG,
                        shape = CircleShape
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "Добавить",
                            tint = appColors.barIconForeG,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                } else {
                    // Пустой spacer для симметрии (iOS: балансировка)
                    Spacer(modifier = Modifier.size(52.dp).offset(y = (-8).dp))
                }

                // Кнопка "поиск" (iOS: magnifyingglass)
                IconButton(onClick = onSearchClick) {
                    Icon(Icons.Default.Search, contentDescription = "Поиск",
                        tint = appColors.barIconForeG, modifier = Modifier.size(22.dp))
                }

                // Кнопка "Настройки" (iOS: gearshape.fill)
                IconButton(onClick = onSettingsClick) {
                    Icon(Icons.Default.Settings, contentDescription = "Настройки",
                        tint = appColors.barIconForeG, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

/**
 * Loading overlay (iOS: LoadingOverlay2).
 */
@Composable
private fun LoadingOverlay2() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.52f))
            .padding(top = 80.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(64.dp),
            color = Color.White,
            strokeWidth = 4.dp
        )
    }
}

/**
 * Загружает Bitmap из Uri (iOS: loadImage from PhotosPickerItem).
 */
private suspend fun loadBitmapFromUri(
    context: android.content.Context,
    uri: Uri
): Bitmap? = withContext(Dispatchers.IO) {
    try {
        val inputStream: InputStream? = context.contentResolver.openInputStream(uri)
        val bitmap = BitmapFactory.decodeStream(inputStream)
        inputStream?.close()
        bitmap
    } catch (e: Exception) {
        null
    }
}
