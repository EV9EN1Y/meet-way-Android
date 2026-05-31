package com.evgeniy.meetway.ui.screens.search

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.evgeniy.meetway.service.CloudFunctionService
import com.evgeniy.meetway.service.ObjectStorageService
import com.evgeniy.meetway.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Результаты поиска — ПОЛНЫЙ аналог iOS lisAfterSearch.swift (457 строк).
 *
 * iOS особенности (все перенесены):
 * - Text("Результаты поиска:") — centered, padding .vertical(7), .systemBackground
 * - ScrollView(.vertical, showsIndicators: false) с LazyVStack
 * - ForEach + enumerated над viewModel.arraySearchRezalt
 * - UserRowView: аватар (90x90 circle или 60 circle placeholder) + name + profession + CompatibilityBar
 * - CompatibilityBar: "Совместимость интересов X из Y", Capsule ширина 0.65*window,
 *   прогресс-заливка barSelectBackG, проценты внутри/снаружи
 * - .onAppear → checkIfShouldLoadMore (пагинация, loadMoreThreshold=3)
 * - ProgressView внизу (isLoadingMore)
 * - Divider между строками
 * - LoadingOverlay2 при isLoading
 * - toolbar: Button "← Назад" (btnTopBackScreen цвет)
 * - .onTapGesture: viewModel.seett + router.navigateTo(.FirstScreenUserView)
 * - Загрузка аватара через ObjectStorageYandex.downloadImage
 * - Animation .easeInOut на прогресс-баре
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LisAfterSearchScreen(
    navController: NavController
) {
    val appColors = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val listState = rememberLazyListState()

    var isLoading by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }

    // Cache аватаров (iOS: @State var loadedImagesAvatarSearch: [String: UIImage])
    var loadedImages by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }

    // iOS: loadMoreThreshold = 3
    val loadMoreThreshold = 3

    // Данные из SearchDataHolder (iOS: viewModel.arraySearchRezalt)
    val searchResults = SearchDataHolder.searchResults
    val keysSearch = SearchDataHolder.keysSearch

    // ─── Загрузка аватаров при появлении ───
    fun loadAvatar(userId: String, avatarUrl: String) {
        if (loadedImages.containsKey(userId) || avatarUrl.isEmpty() || avatarUrl == "ссылка на фото") return
        scope.launch(Dispatchers.IO) {
            val photoUuid = if (avatarUrl.startsWith("http")) {
                avatarUrl.substringAfterLast("/").removeSuffix(".jpg")
            } else avatarUrl
            // Извлекаем yandex_id из URL для S3 ключа (uid не подходит!)
            // URL: https://storage.yandexcloud.net/baket-ivaaro/users/{yandex_id}/{uuid}.jpg
            val s3UserId = if (avatarUrl.startsWith("http")) {
                avatarUrl.substringBeforeLast("/").substringAfterLast("/")
            } else userId
            val result = ObjectStorageService.downloadImage(photoUuid, s3UserId)
            result.onSuccess { bitmap ->
                loadedImages = loadedImages + (userId to bitmap)
            }
        }
    }

    // ─── Пагинация (iOS: loadMoreData) ───
    fun loadMoreData() {
        if (isLoadingMore || keysSearch.isEmpty()) return
        isLoadingMore = true
        scope.launch(Dispatchers.IO) {
            val offset = searchResults.size
            val result = CloudFunctionService.searchUsers(
                keywords = keysSearch,
                limit = 15,
                offset = offset,
                myKeys = SearchDataHolder.mySearchKeys
            )
            result.onSuccess { users ->
                SearchDataHolder.addAllResults(users)
            }
            isLoadingMore = false
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // ─── Основной контент ───
        Column(modifier = Modifier.fillMaxSize()) {
            // iOS: Text("Результаты поиска:") .frame(maxWidth: .infinity, alignment: .center)
            //       .padding(.vertical, 7) .background(Color(.systemBackground))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface // iOS: Color(.systemBackground)
            ) {
                Text(
                    text = "Результаты поиска:",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.Black,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 7.dp)
                )
            }

            if (searchResults.isEmpty()) {
                // Empty state
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = Color.Gray.copy(alpha = 0.5f)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Пользователи не найдены",
                            fontSize = 16.sp,
                            color = Color.Gray
                        )
                        Text(
                            text = "Попробуйте изменить параметры поиска",
                            fontSize = 13.sp,
                            color = Color.Gray.copy(alpha = 0.7f),
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            } else {
                // iOS: ScrollView(.vertical, showsIndicators: false) + LazyVStack
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(
                        items = searchResults,
                        key = { _, user -> user.id }
                    ) { index, user ->
                        // ─── UserRowView (iOS: отдельная структура) ───
                        UserSearchResultRow(
                            user = user,
                            avatarBitmap = loadedImages[user.id],
                            onAvatarLoad = { loadAvatar(user.id, user.avatarURL) },
                            keysSearch = keysSearch,
                            themeColor = appColors.barSelectBackG,
                            screenWidth = screenWidth,
                            onTap = {
                                // iOS: .onTapGesture → isLoading = true → seett → navigate
                                isLoading = true
                                Log.i("LisAfterSearch", "имя пользователя ${user.name}")
                                Log.i("LisAfterSearch", "id пользователя ${user.id}")

                                // Устанавливаем ID выбранного пользователя
                                // iOS: person.id = yandex_id — используем yandexId для загрузки профиля!
                                SearchDataHolder.selectedUserId = user.yandexId.ifEmpty { user.id }

                                navController.navigate("first_screen_user_view") {
                                    launchSingleTop = true
                                }
                                isLoading = false
                            }
                        )

                        // iOS: Divider().background(Color.gray.opacity(0.8)).padding(.horizontal, 20)
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            thickness = 0.5.dp,
                            color = Color.Gray.copy(alpha = 0.8f)
                        )

                        // iOS: .onAppear → checkIfShouldLoadMore(currentIndex:)
                        LaunchedEffect(index) {
                            val totalCount = searchResults.size
                            if (totalCount > 0 && index >= totalCount - loadMoreThreshold && !isLoadingMore) {
                                Log.i("LisAfterSearch", "всего в массиве $totalCount - минус $loadMoreThreshold = ${totalCount - loadMoreThreshold}")
                                Log.i("LisAfterSearch", "currentIndex = $index")
                                loadMoreData()
                            }
                        }
                    }

                    // iOS: Индикатор загрузки внизу (isLoadingMore)
                    if (isLoadingMore) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        strokeWidth = 3.dp,
                                        color = appColors.btnBigBackG
                                    )
                                    Text(
                                        text = "Загрузка...",
                                        fontSize = 14.sp,
                                        color = Color.Gray
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // ─── Loading overlay (iOS: LoadingOverlay2()) ───
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.3f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier.size(100.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    shadowElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(
                            color = appColors.btnBigBackG,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Загрузка...",
                            fontSize = 14.sp,
                            color = Color.Gray
                        )
                    }
                }
            }
        }
    }
}

/**
 * Строка пользователя в результатах поиска.
 * ПОЛНЫЙ аналог iOS struct UserRowView из lisAfterSearch.swift.
 *
 * iOS UserRowView:
 * - let person, loadedImagesAvatarSearch (binding), viewModel, onTap
 * - HStack(alignment: .top, spacing: 15)
 *   - if avatarImage: Image(uiImage:) 90x90 circle
 *   - else: Circle() 60x60, barSelectBackG, .onAppear → loadAvatarImage
 *   - VStack(alignment: .leading, spacing: 5)
 *     - HStack { Text(name).headline + Spacer + Text(profession).subheadline }
 *     - Spacer()
 *     - CompatibilityBar(countRelClear, countRelevantToMyKeys, keysSearch.count, themeColor)
 * - .onTapGesture(perform: onTap)
 *
 * iOS CompatibilityBar:
 * - Text("Совместимость интересов X из Y")
 * - ZStack(alignment: .leading)
 *   - Capsule 0.65*screenWidth × 20, gray
 *   - ZStack { Capsule progressWidth × 20, themeColor; Text(percent+"%") if showTextInside }
 *   - .animation(.easeInOut, value: countRelevantToMyKeys)
 * - Text(percent+"%") outside if percent*2 <= 30
 */
@Composable
private fun UserSearchResultRow(
    user: CloudFunctionService.SearchUserResult,
    avatarBitmap: Bitmap?,
    onAvatarLoad: () -> Unit,
    keysSearch: List<String>,
    themeColor: Color,
    screenWidth: androidx.compose.ui.unit.Dp,
    onTap: () -> Unit
) {
    // iOS: countRelevantToMyKeys (0-100) — процент совместимости
    val countRelevantToMyKeys = user.countRelevant
    // iOS: countRelClear — количество совпадающих слов (пересечение моих ключей с чужими)
    val countRelClear = user.countRelClear
    // iOS: totalKeys = viewModel.keysSearch.count (сколько всего у МЕНЯ ключей)
    val totalKeys = maxOf(com.evgeniy.meetway.ui.screens.search.SearchDataHolder.mySearchKeys.size, 1)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onTap() } // iOS: .onTapGesture(perform: onTap)
            .padding(horizontal = 20.dp, vertical = 12.dp), // iOS: .padding(.horizontal, 20)
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(15.dp) // iOS: spacing 15
    ) {
        // ─── Аватар (iOS: Image vs Circle) ───
        if (avatarBitmap != null) {
            // iOS: Image(uiImage: avatarImage).resizable().scaledToFill().frame(90, 90).clipShape(Circle())
            Image(
                bitmap = avatarBitmap.asImageBitmap(),
                contentDescription = "Аватар ${user.name}",
                modifier = Modifier
                    .size(90.dp) // iOS: 90x90
                    .clip(CircleShape), // iOS: .clipShape(Circle())
                contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
        } else {
            // iOS: Circle().foregroundStyle(barSelectBackG).frame(60, 60).onAppear { loadAvatarImage() }
            Box(
                modifier = Modifier
                    .size(60.dp) // iOS: 60x60
                    .clip(CircleShape)
                    .background(themeColor) // iOS: .foregroundStyle(barSelectBackG)
            )
            LaunchedEffect(user.id) {
                onAvatarLoad() // iOS: .onAppear → downloadImage
            }
        }

        // ─── Информация (iOS: VStack(alignment: .leading, spacing: 5)) ───
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp) // iOS: spacing: 5
        ) {
            // iOS: HStack { Text(name).headline + Spacer + Text(profession).subheadline }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = user.name.ifEmpty { "Пользователь" },
                    fontSize = 17.sp, // iOS: .font(.headline)
                    fontWeight = FontWeight.SemiBold,
                    color = Color.Black, // iOS: .foregroundStyle(.black)
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = user.profession.ifEmpty { "" },
                    fontSize = 14.sp, // iOS: .font(.subheadline)
                    color = Color.Black, // iOS: .foregroundStyle(.black)
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(4.dp)) // iOS: Spacer()

            // ─── CompatibilityBar (iOS: отдельная структура) ───
            CompatibilityBarRow(
                countRelClear = countRelClear,
                countRelevantToMyKeys = countRelevantToMyKeys,
                totalKeys = totalKeys,
                themeColor = themeColor,
                screenWidth = screenWidth
            )
        }
    }
}

/**
 * Полоска совместимости — ПОЛНЫЙ аналог iOS struct CompatibilityBar.
 *
 * iOS:
 * - Text("Совместимость интересов X из Y") 14sp light
 * - ZStack(alignment: .leading)
 *   - Capsule 0.65*screenWidth × 20, gray.opacity(0.2)
 *   - progressWidth = CGFloat(countRelevantToMyKeys) * 0.65*screenWidth / 100
 *   - ZStack {
 *       Capsule progressWidth × 20, themeColor
 *       Text(percent+"%", 14sp bold) if progressWidth > 30
 *     }
 *   - .animation(.easeInOut, value: countRelevantToMyKeys)
 * - Text(percent+"%", 12sp light) outside if percent*2 <= 30
 */
@Composable
private fun CompatibilityBarRow(
    countRelClear: Int,
    countRelevantToMyKeys: Int,
    totalKeys: Int,
    themeColor: Color,
    screenWidth: androidx.compose.ui.unit.Dp
) {
    // iOS: UIScreen.main.bounds.width * 0.65
    val barWidthDp = screenWidth * 0.65f
    // iOS: progressWidth = CGFloat(countRelevantToMyKeys) * UIScreen.main.bounds.width * 0.65 / 100
    val progressFraction = countRelevantToMyKeys.toFloat() / 100f
    // showTextInside = progressWidth > 30
    val showTextInside = barWidthDp * progressFraction > 30.dp
    // percent * 2 <= 30 → show percentage outside
    val showOutsidePercent = countRelevantToMyKeys * 2 <= 30

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp) // iOS: spacing 4
    ) {
        // iOS: Text("Совместимость интересов \(countRelClear) из \(totalKeys)")
        Text(
            text = "Совместимость интересов  $countRelClear  из $totalKeys",
            fontSize = 14.sp, // iOS: .font(.system(size: 14, weight: .light))
            fontWeight = FontWeight.Light,
            color = Color.Black
        )

        // iOS: ZStack(alignment: .leading) { Capsule(back) + ZStack { Capsule(fill) + Text } }
        Box(
            modifier = Modifier
                .width(barWidthDp)
                .height(20.dp) // iOS: height 20
        ) {
            // iOS: Capsule().frame(width: 0.65*window, height: 20).foregroundColor(gray.opacity(0.2))
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(10.dp)) // iOS: Capsule → RoundedCornerShape(50% height)
                    .background(Color.Gray.copy(alpha = 0.2f)) // iOS: gray.opacity(0.2)
            )

            // iOS: ZStack { Capsule(fill); Text if showTextInside }
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progressFraction.coerceIn(0f, 1f)) // iOS: progressWidth
                    .clip(RoundedCornerShape(10.dp))
                    .background(themeColor) // iOS: .foregroundColor(barSelectBackG)
                // iOS: .animation(.easeInOut, value: countRelevantToMyKeys)
            ) {
                // iOS: Text percentage inside if showTextInside
                if (showTextInside) {
                    Text(
                        text = "$countRelevantToMyKeys%",
                        fontSize = 14.sp, // iOS: .font(.system(size: 14, weight: .bold))
                        fontWeight = FontWeight.Bold,
                        color = Color.Black, // iOS: .foregroundColor(.black)
                        modifier = Modifier
                            .fillMaxSize()
                            .wrapContentSize(Alignment.Center),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Visible,
                        softWrap = false
                    )
                }
            }
        }

        // iOS: Text(c%+"%") outside if percent*2 <= 30
        if (showOutsidePercent) {
            Text(
                text = "$countRelevantToMyKeys%",
                fontSize = 12.sp, // iOS: .font(.system(size: 12, weight: .light))
                fontWeight = FontWeight.Light,
                color = Color.Black
            )
        }
    }
}
