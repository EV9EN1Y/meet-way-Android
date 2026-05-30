package com.evgeniy.meetway.ui.screens.feed

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.evgeniy.meetway.data.model.PostAchievement
import com.evgeniy.meetway.ui.theme.LocalAppColors
import com.evgeniy.meetway.viewmodel.FeedViewModel
import kotlinx.coroutines.launch
import java.util.UUID

// ════════════════════════════════════════════════════════════════════════
// ║ LENTA MAIN VIEW — Лента целей/достижений и событий/помощи          ║
// ║ iOS: LentaMainView.swift + PostsStructsUI.swift                     ║
// ════════════════════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LentaMainViewScreen(
    navController: NavController,
    feedViewModel: FeedViewModel = viewModel()
) {
    val appColors = LocalAppColors.current
    val goalPosts by feedViewModel.goalPosts.collectAsState()
    val actionPosts by feedViewModel.actionPosts.collectAsState()
    val isLoading by feedViewModel.isLoading.collectAsState()
    val isLoadingMore by feedViewModel.isLoadingMore.collectAsState()
    val loadedImages by feedViewModel.loadedImages.collectAsState()
    val loadedAvatars by feedViewModel.loadedAvatars.collectAsState()

    // ─── State: переключение ленты / поиск / модалки ──────────────────
    var pypePage by remember { mutableStateOf(false) }
    var textTitle by remember { mutableStateOf("Лента целей и достижений") }
    var searchText by remember { mutableStateOf("") }
    var showTopSearchBar by remember { mutableStateOf(false) }

    // Модальные окна
    var showCardGoalVSachivements by remember { mutableStateOf(false) }
    var showCardAction by remember { mutableStateOf(false) }
    var sendShowComplaint by remember { mutableStateOf(false) }
    var showAlertPhoto by remember { mutableStateOf(false) }

    // Редактирование поста
    var redactCardGoalVSachivements by remember { mutableStateOf(false) }
    var redactCardAction by remember { mutableStateOf(false) }
    var idSelectedPost by remember { mutableStateOf("") }
    var indexSelectedPost by remember { mutableIntStateOf(0) }

    // Удаление поста
    var alertDeleteGoalVSachivements by remember { mutableStateOf(false) }
    var alertDeleteAction by remember { mutableStateOf(false) }

    // Fullscreen image
    var fullscreenImageId by remember { mutableStateOf<String?>(null) }
    var fullscreenImageBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Жалоба
    var complaintText by remember { mutableStateOf("") }
    var postTextMess by remember { mutableStateOf("") }
    var idUserBADviolator by remember { mutableStateOf("") }
    var userGOOGpersonSender by remember { mutableStateOf("") }
    var idDocument by remember { mutableStateOf("") }
    var typeDocument by remember { mutableStateOf("") }
    var collection by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }

    // Фото picker
    var postPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var selectedPhotoUri by remember { mutableStateOf<Uri?>(null) }

    // Создание поста
    var textPlaceCardAction by remember { mutableStateOf("") }
    var textTitleCardAction by remember { mutableStateOf("") }
    var textDiscriptionCardAction by remember { mutableStateOf("") }

    // Для своих постов
    var tapShowAllMyPostsAction by remember { mutableStateOf(false) }
    var tapShowAllMyPostsGoalsAndAchivements by remember { mutableStateOf(false) }

    // Онбординг
    var isVisible_4 by remember { mutableStateOf(true) }

    // ─── Launchers ─────────────────────────────────────────────────────
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        selectedPhotoUri = uri
    }

    val photoPickerCard = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        postPhotoUri = uri
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    // ─── First load ────────────────────────────────────────────────────
    LaunchedEffect(Unit) {
        feedViewModel.loadGoalPosts()
        feedViewModel.loadActionPosts()
    }

    // ─── Pagination detect ────────────────────────────────────────────
    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisibleItem = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val totalItems = listState.layoutInfo.totalItemsCount
            lastVisibleItem >= totalItems - 3 && totalItems > 0
        }
    }

    // ─── Pagination: iOS checkForLoadMore + loadMorePostsIfNeeded ───
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && !isLoadingMore) {
            feedViewModel.loadMore(if (!pypePage) "goal" else "action")
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // MAIN LAYOUT
    // ═══════════════════════════════════════════════════════════════════
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = textTitle + if (tapShowAllMyPostsAction || tapShowAllMyPostsGoalsAndAchivements) "\nМои посты" else "",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        // iOS: complex back logic — reload all posts if showing "my posts"
                        if (tapShowAllMyPostsAction) {
                            feedViewModel.loadActionPosts()
                            tapShowAllMyPostsAction = false
                        } else if (tapShowAllMyPostsGoalsAndAchivements) {
                            feedViewModel.loadGoalPosts()
                            tapShowAllMyPostsGoalsAndAchivements = false
                        } else {
                            navController.popBackStack()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад",
                            tint = appColors.btnTopBackScreen)
                    }
                },
                actions = {
                    // Кнопка показать мои посты (iOS: person.fill)
                    // iOS: YandexDBManager.shared.findPostsByAuthor(idUser:, typeDocument:)
                    IconButton(onClick = {
                        if (pypePage) {
                            tapShowAllMyPostsAction = true
                            feedViewModel.loadMyPosts("action")
                        } else {
                            tapShowAllMyPostsGoalsAndAchivements = true
                            feedViewModel.loadMyPosts("goal")
                        }
                    }) {
                        Icon(Icons.Default.Person, contentDescription = "Мои посты",
                            tint = appColors.btnTopBackScreen)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
            )
        },
        bottomBar = {
            // ══════════════════════════════════════════════════════════
            // BOTTOM TAB BAR — iOS: segments "Лента" / + / "события"
            // ══════════════════════════════════════════════════════════
            BottomTabBarComponent(
                pypePage = pypePage,
                appColors = appColors,
                onCreateGoal = { showCardGoalVSachivements = true },
                onCreateAction = { showCardAction = true },
                onSwitchFeed = { pypePage = false; textTitle = "Лента целей и достижений"; showTopSearchBar = false },
                onSwitchEvents = { pypePage = true; textTitle = "События / помощь в городе:"; showTopSearchBar = true }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding).background(Color.White)) {
            Column(modifier = Modifier.fillMaxSize()) {
                // ─── Search bar (iOS: показывает только для событий) ───
                if (showTopSearchBar) {
                    TopSearchBar(
                        searchText = searchText,
                        onSearchChange = { searchText = it },
                        onSearch = {
                            feedViewModel.searchByCity(searchText)
                        }
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // ─── Feed content ─────────────────────────────────────
                if (!pypePage) {
                    GoalAchievementFeed(
                        posts = goalPosts,
                        appColors = appColors,
                        loadedImages = loadedImages,
                        loadedAvatars = loadedAvatars,
                        feedViewModel = feedViewModel,
                        navController = navController,
                        isLoadingMore = isLoadingMore,
                        listState = listState,
                        // Edit state
                        redactCardGoalVSachivements = redactCardGoalVSachivements,
                        onRedactToggle = { redactCardGoalVSachivements = it },
                        idSelectedPost = idSelectedPost,
                        onSelectPost = { idSelectedPost = it },
                        indexSelectedPost = indexSelectedPost,
                        onIndexSelect = { indexSelectedPost = it },
                        // Delete
                        onDeleteRequest = { idSelectedPost = it; alertDeleteGoalVSachivements = true },
                        // Complaint
                        onComplaint = { post ->
                            postTextMess = post.titlePost
                            idUserBADviolator = post.idAutor
                            userGOOGpersonSender = "current_user"
                            idDocument = post.idPost
                            typeDocument = "Лента целей и достижений"
                            collection = "postAchivementsData"
                            text = post.descriptionPost
                            sendShowComplaint = true
                        },
                        // Fullscreen
                        onFullscreenImage = { id, bitmap ->
                            fullscreenImageId = id
                            fullscreenImageBitmap = bitmap
                        },
                        // Photo picker
                        onPhotoPicker = { photoPicker.launch("image/*") }
                    )
                } else {
                    ActionPostFeed(
                        posts = actionPosts,
                        appColors = appColors,
                        loadedImages = loadedImages,
                        loadedAvatars = loadedAvatars,
                        feedViewModel = feedViewModel,
                        navController = navController,
                        isLoadingMore = isLoadingMore,
                        listState = listState,
                        // Edit
                        redactCardAction = redactCardAction,
                        onRedactToggle = { redactCardAction = it },
                        idSelectedPost = idSelectedPost,
                        indexSelectedPost = indexSelectedPost,
                        onSelectPost = { idSelectedPost = it },
                        onIndexSelect = { indexSelectedPost = it },
                        // Delete
                        onDeleteRequest = { idSelectedPost = it; alertDeleteAction = true },
                        // Complaint
                        onComplaint = { post ->
                            postTextMess = post.titlePost
                            idUserBADviolator = post.idAutor
                            userGOOGpersonSender = "current_user"
                            idDocument = post.idPost
                            typeDocument = "ЛЕНТА событий в городе"
                            collection = "postActionsData"
                            text = post.descriptionPost
                            sendShowComplaint = true
                        },
                        // Fullscreen
                        onFullscreenImage = { id, bitmap ->
                            fullscreenImageId = id
                            fullscreenImageBitmap = bitmap
                        },
                        // Photo picker
                        onPhotoPicker = { photoPicker.launch("image/*") }
                    )
                }
            }

            // ─── Loading overlay ─────────────────────────────────────
            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = appColors.btnBigBackG)
                }
            }

            // ─── Onboarding alert (iOS: CustomAlertViewOnboard) ──────
            if (isVisible_4) {
                OnboardingAlert(
                    text = "\nЛента целей - поделись целями\nи найди единомышленников!\n\nСобытия - находи и создавай\nмероприятия в нужном городе!\n\n",
                    onDismiss = { isVisible_4 = false }
                )
            }
        }
    }

    // ═════════════════════════════════════════════════════════════════
    // MODALS / DIALOGS
    // ═════════════════════════════════════════════════════════════════

    // ─── CREATE POST: Событие (iOS: showCardAction) ────────────────
    if (showCardAction) {
        CreateActionPostDialog(
            textPlace = textPlaceCardAction,
            onPlaceChange = { textPlaceCardAction = it },
            textTitle = textTitleCardAction,
            onTitleChange = { textTitleCardAction = it },
            textDescription = textDiscriptionCardAction,
            onDescriptionChange = { textDiscriptionCardAction = it },
            postPhotoUri = postPhotoUri,
            onPhotoPick = { photoPickerCard.launch("image/*") },
            appColors = appColors,
            feedViewModel = feedViewModel,
            onDismiss = { showCardAction = false },
            onPublish = {
                val newId = UUID.randomUUID().toString()
                val dateString = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
                    .format(java.util.Date())
                val newPost = PostAchievement(
                    nameAutor = "Я",
                    idAutor = "current_user",
                    urlImageAutor = "",
                    professionAutor = "Профессия",
                    townAutor = "",
                    counrtyAutor = "Россия",
                    ratingAutor = "0",
                    typePost = textPlaceCardAction.ifEmpty { "Событие" },
                    titlePost = textTitleCardAction,
                    descriptionPost = textDiscriptionCardAction,
                    urlImagePost = postPhotoUri?.toString() ?: "",
                    isPhoto = if (postPhotoUri != null) "true" else "false",
                    reactionsInfo = emptyMap(),
                    countReactions = "0",
                    idPost = newId,
                    dataCreated = dateString
                )
                feedViewModel.addPost(newPost)
                showCardAction = false
                textPlaceCardAction = ""
                textTitleCardAction = ""
                textDiscriptionCardAction = ""
                postPhotoUri = null
            }
        )
    }

    // ─── CREATE POST: Цель/Достижение (iOS: showCardGoalVSachivements) ─
    if (showCardGoalVSachivements) {
        CreateGoalAchievementPostDialog(
            typePost = textPlaceCardAction.ifEmpty { "Цель" },
            onTypeToggle = {
                textPlaceCardAction = if (textPlaceCardAction == "Цель") "Достижение" else "Цель"
            },
            textTitle = textTitleCardAction,
            onTitleChange = { textTitleCardAction = it },
            textDescription = textDiscriptionCardAction,
            onDescriptionChange = { textDiscriptionCardAction = it },
            postPhotoUri = postPhotoUri,
            onPhotoPick = { photoPickerCard.launch("image/*") },
            appColors = appColors,
            feedViewModel = feedViewModel,
            onDismiss = { showCardGoalVSachivements = false },
            onPublish = {
                val newId = UUID.randomUUID().toString()
                val dateString = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
                    .format(java.util.Date())
                val newPost = PostAchievement(
                    nameAutor = "Я",
                    idAutor = "current_user",
                    urlImageAutor = "",
                    professionAutor = "Профессия",
                    townAutor = "",
                    counrtyAutor = "Россия",
                    ratingAutor = "0",
                    typePost = textPlaceCardAction.ifEmpty { "Цель" },
                    titlePost = textTitleCardAction,
                    descriptionPost = textDiscriptionCardAction,
                    urlImagePost = postPhotoUri?.toString() ?: "",
                    isPhoto = if (postPhotoUri != null) "true" else "false",
                    reactionsInfo = emptyMap(),
                    countReactions = "0",
                    idPost = newId,
                    dataCreated = dateString
                )
                feedViewModel.addPost(newPost)
                showCardGoalVSachivements = false
                textPlaceCardAction = ""
                textTitleCardAction = ""
                textDiscriptionCardAction = ""
                postPhotoUri = null
            }
        )
    }

    // ─── COMPLAINT DIALOG (iOS: sendShowComplaint) ─────────────────
    if (sendShowComplaint) {
        ComplaintDialog(
            complaintText = complaintText,
            onTextChange = { complaintText = it },
            appColors = appColors,
            onDismiss = { sendShowComplaint = false; complaintText = "" },
            onSubmit = {
                feedViewModel.sendComplaint(idDocument, complaintText)
                sendShowComplaint = false
                complaintText = ""
            }
        )
    }

    // ─── DELETE CONFIRMATION (Goal/achievement) ────────────────────
    if (alertDeleteGoalVSachivements) {
        AlertDialog(
            onDismissRequest = { alertDeleteGoalVSachivements = false },
            title = { Text("Подтверждение удаления") },
            text = { Text("Вы уверены, что хотите удалить пост?") },
            confirmButton = {
                Button(colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935)),
                    onClick = {
                        feedViewModel.deletePost(idSelectedPost, "postAchivementsData")
                        alertDeleteGoalVSachivements = false
                    }) { Text("Удалить пост") }
            },
            dismissButton = {
                TextButton(onClick = { alertDeleteGoalVSachivements = false }) { Text("Отмена") }
            }
        )
    }

    // ─── DELETE CONFIRMATION (Action) ──────────────────────────────
    if (alertDeleteAction) {
        AlertDialog(
            onDismissRequest = { alertDeleteAction = false },
            title = { Text("Подтверждение удаления") },
            text = { Text("Вы уверены, что хотите удалить пост?") },
            confirmButton = {
                Button(colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935)),
                    onClick = {
                        feedViewModel.deletePost(idSelectedPost, "postActionsData")
                        alertDeleteAction = false
                    }) { Text("Удалить пост") }
            },
            dismissButton = {
                TextButton(onClick = { alertDeleteAction = false }) { Text("Отмена") }
            }
        )
    }

    // ─── FULLSCREEN IMAGE VIEW (iOS: FullscreenImageView) ─────────
    fullscreenImageId?.let { id ->
        fullscreenImageBitmap?.let { bitmap ->
            FullscreenImageView(
                imageBitmap = bitmap,
                onDismiss = { fullscreenImageId = null; fullscreenImageBitmap = null }
            )
        }
    }

    // ─── PHOTO PERMISSION ALERT (iOS: showAlertPhoto) ──────────────
    if (showAlertPhoto) {
        AlertDialog(
            onDismissRequest = { showAlertPhoto = false },
            title = { Text("Нет доступа к галерее") },
            text = { Text("Разрешите доступ к фото в настройках телефона") },
            confirmButton = {
                Button(onClick = {
                    val intent = android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS.let {
                        android.content.Intent(it, Uri.fromParts("package", context.packageName, null))
                    }
                    context.startActivity(intent)
                    showAlertPhoto = false
                }) { Text("Настройки") }
            },
            dismissButton = {
                TextButton(onClick = { showAlertPhoto = false }) { Text("Отмена") }
            }
        )
    }
}

// ════════════════════════════════════════════════════════════════════════
// ║ BOTTOM TAB BAR — iOS: сегментированная нижняя панель                ║
// ════════════════════════════════════════════════════════════════════════
@Composable
private fun BottomTabBarComponent(
    pypePage: Boolean,
    appColors: com.evgeniy.meetway.ui.theme.AppColorScheme,
    onCreateGoal: () -> Unit,
    onCreateAction: () -> Unit,
    onSwitchFeed: () -> Unit,
    onSwitchEvents: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 20.dp, vertical = 0.dp),
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Левая кнопка — Лента (iOS: text "Лента")
            Button(
                onClick = onSwitchFeed,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (!pypePage) appColors.btnBigBackG else appColors.btnBigBackG.copy(alpha = 0.2f),
                    contentColor = appColors.btnBigForeG
                ),
                shape = RoundedCornerShape(15.dp),
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
            ) {
                Text("Лента", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }

            // Центральная кнопка — Плюс (iOS: plus.circle)
            IconButton(
                onClick = { if (pypePage) onCreateAction() else onCreateGoal() },
                modifier = Modifier.size(44.dp).background(appColors.btnBigBackG, CircleShape)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Добавить",
                    tint = appColors.btnBigForeG, modifier = Modifier.size(28.dp))
            }

            // Правая кнопка — События (iOS: text "события")
            Button(
                onClick = onSwitchEvents,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (pypePage) appColors.btnBigBackG else appColors.btnBigBackG.copy(alpha = 0.2f),
                    contentColor = appColors.btnBigForeG
                ),
                shape = RoundedCornerShape(15.dp),
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
            ) {
                Text("события", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

// ════════════════════════════════════════════════════════════════════════
// ║ TOP SEARCH BAR — iOS: поиск по городам для событий                  ║
// ════════════════════════════════════════════════════════════════════════
@Composable
private fun TopSearchBar(
    searchText: String,
    onSearchChange: (String) -> Unit,
    onSearch: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = searchText,
            onValueChange = onSearchChange,
            placeholder = { Text("Москва", textAlign = TextAlign.Center) },
            singleLine = true,
            modifier = Modifier.weight(1f).height(44.dp),
            shape = RoundedCornerShape(10.dp),
            textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Center),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color.Gray,
                unfocusedBorderColor = Color.Gray.copy(alpha = 0.5f)
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onSearch() })
        )
        Spacer(modifier = Modifier.width(8.dp))
        Button(
            onClick = onSearch,
            colors = ButtonDefaults.buttonColors(containerColor = Color.Gray.copy(alpha = 0.2f)),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Искать", fontSize = 14.sp)
        }
    }
}

// ════════════════════════════════════════════════════════════════════════
// ║ GOAL/ACHIEVEMENT FEED — iOS: LazyVStack с GoalAchievementPostView  ║
// ════════════════════════════════════════════════════════════════════════
@Composable
private fun GoalAchievementFeed(
    posts: List<PostAchievement>,
    appColors: com.evgeniy.meetway.ui.theme.AppColorScheme,
    loadedImages: Map<String, Bitmap>,
    loadedAvatars: Map<String, Bitmap>,
    feedViewModel: FeedViewModel,
    navController: NavController,
    isLoadingMore: Boolean,
    listState: androidx.compose.foundation.lazy.LazyListState,
    redactCardGoalVSachivements: Boolean,
    onRedactToggle: (Boolean) -> Unit,
    idSelectedPost: String,
    onSelectPost: (String) -> Unit,
    indexSelectedPost: Int,
    onIndexSelect: (Int) -> Unit,
    onDeleteRequest: (String) -> Unit,
    onComplaint: (PostAchievement) -> Unit,
    onFullscreenImage: (String, Bitmap?) -> Unit,
    onPhotoPicker: () -> Unit
) {
    if (posts.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Нет постов", color = Color.Gray, fontSize = 16.sp)
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items(posts, key = { it.idPost }) { post ->
            GoalAchievementPostCard(
                post = post,
                index = posts.indexOf(post),
                appColors = appColors,
                loadedImages = loadedImages,
                loadedAvatars = loadedAvatars,
                feedViewModel = feedViewModel,
                navController = navController,
                isEditing = redactCardGoalVSachivements && idSelectedPost == post.idPost,
                onEditToggle = onRedactToggle,
                idSelectedPost = idSelectedPost,
                onSelectPost = onSelectPost,
                indexSelectedPost = indexSelectedPost,
                onIndexSelect = onIndexSelect,
                onDelete = onDeleteRequest,
                onComplaint = onComplaint,
                onFullscreenImage = onFullscreenImage,
                onPhotoPicker = onPhotoPicker
            )
        }

        if (isLoadingMore) {
            item {
                Box(modifier = Modifier.fillMaxWidth().height(50.dp),
                    contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

// ════════════════════════════════════════════════════════════════════════
// ║ ACTION POST FEED — iOS: LazyVStack с ActionPostView                 ║
// ════════════════════════════════════════════════════════════════════════
@Composable
private fun ActionPostFeed(
    posts: List<PostAchievement>,
    appColors: com.evgeniy.meetway.ui.theme.AppColorScheme,
    loadedImages: Map<String, Bitmap>,
    loadedAvatars: Map<String, Bitmap>,
    feedViewModel: FeedViewModel,
    navController: NavController,
    isLoadingMore: Boolean,
    listState: androidx.compose.foundation.lazy.LazyListState,
    redactCardAction: Boolean,
    onRedactToggle: (Boolean) -> Unit,
    idSelectedPost: String,
    indexSelectedPost: Int,
    onSelectPost: (String) -> Unit,
    onIndexSelect: (Int) -> Unit,
    onDeleteRequest: (String) -> Unit,
    onComplaint: (PostAchievement) -> Unit,
    onFullscreenImage: (String, Bitmap?) -> Unit,
    onPhotoPicker: () -> Unit
) {
    if (posts.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Нет постов", color = Color.Gray, fontSize = 16.sp)
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items(posts, key = { it.idPost }) { post ->
            ActionPostCard(
                post = post,
                index = posts.indexOf(post),
                appColors = appColors,
                loadedImages = loadedImages,
                loadedAvatars = loadedAvatars,
                feedViewModel = feedViewModel,
                navController = navController,
                isEditing = redactCardAction && idSelectedPost == post.idPost,
                onEditToggle = onRedactToggle,
                idSelectedPost = idSelectedPost,
                onSelectPost = onSelectPost,
                indexSelectedPost = indexSelectedPost,
                onIndexSelect = onIndexSelect,
                onDelete = onDeleteRequest,
                onComplaint = onComplaint,
                onFullscreenImage = onFullscreenImage,
                onPhotoPicker = onPhotoPicker
            )
        }

        if (isLoadingMore) {
            item {
                Box(modifier = Modifier.fillMaxWidth().height(50.dp),
                    contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

// ════════════════════════════════════════════════════════════════════════
// ║ GOAL/ACHIEVEMENT POST CARD — iOS: GoalAchievementPostView           ║
// ║ Полный пост: аватарка, имя, фото, текст, реакции, меню              ║
// ════════════════════════════════════════════════════════════════════════
@Composable
private fun GoalAchievementPostCard(
    post: PostAchievement,
    index: Int,
    appColors: com.evgeniy.meetway.ui.theme.AppColorScheme,
    loadedImages: Map<String, Bitmap>,
    loadedAvatars: Map<String, Bitmap>,
    feedViewModel: FeedViewModel,
    navController: NavController,
    isEditing: Boolean,
    onEditToggle: (Boolean) -> Unit,
    idSelectedPost: String,
    onSelectPost: (String) -> Unit,
    indexSelectedPost: Int,
    onIndexSelect: (Int) -> Unit,
    onDelete: (String) -> Unit,
    onComplaint: (PostAchievement) -> Unit,
    onFullscreenImage: (String, Bitmap?) -> Unit,
    onPhotoPicker: () -> Unit
) {
    val context = LocalContext.current
    var showMenu by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf(post.nameAutor) }
    var description by remember { mutableStateOf(post.descriptionPost) }
    var titleText by remember { mutableStateOf(post.titlePost) }
    var currentType by remember { mutableStateOf(post.typePost) }
    var currentPhotoUri by remember { mutableStateOf(post.urlImagePost) }

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        shape = RoundedCornerShape(8.dp),
        elevation = CardDefaults.cardElevation(1.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color.Gray.copy(alpha = 0.3f))
    ) {
        Column {
            // ─── HEADER: Аватар + Имя + Меню ───────────────────────
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Аватарка
                val avatarBitmap = loadedAvatars[post.idAutor]
                if (avatarBitmap != null) {
                    Image(
                        bitmap = avatarBitmap.asImageBitmap(),
                        contentDescription = "Аватар",
                        modifier = Modifier.size(40.dp).clip(CircleShape)
                            .clickable {
                                // iOS: navigate to user profile
                                if (post.nameAutor.isNotEmpty() && post.professionAutor != "Профессия" && post.counrtyAutor != "Страна проживания") {
                                    navController.navigate("userProfile/${post.idAutor}")
                                }
                            },
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Surface(modifier = Modifier.size(40.dp), shape = CircleShape,
                        color = appColors.textFieldBackG) {
                        Icon(Icons.Default.Person, contentDescription = null,
                            modifier = Modifier.padding(8.dp), tint = appColors.btnBigBackG)
                    }
                    LaunchedEffect(post.idAutor) {
                        feedViewModel.loadAvatar(post.idAutor, post.urlImageAutor)
                    }
                }

                Spacer(Modifier.width(12.dp))

                // Имя + город
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(post.nameAutor, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        if (post.nameAutor.isEmpty() && post.professionAutor == "Профессия" && post.counrtyAutor == "Страна проживания") {
                            Text(" • Аккаунт удален", fontSize = 11.sp, color = Color.Gray)
                        } else {
                            Text(" • ${post.townAutor}", fontSize = 11.sp, color = Color.Gray)
                        }
                    }
                    if (post.nameAutor.isNotEmpty() && post.professionAutor != "Профессия") {
                        Text(post.professionAutor, fontSize = 11.sp, color = Color.Gray,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                // Кнопка меню (три точки) — только для своего поста
                if (post.idAutor == "current_user") {
                    Box {
                        IconButton(onClick = { showMenu = true }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Меню",
                                modifier = Modifier.size(20.dp), tint = Color.Gray)
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            if (!isEditing) {
                                DropdownMenuItem(
                                    text = { Text("Редактировать") },
                                    onClick = {
                                        showMenu = false
                                        onEditToggle(true)
                                        onSelectPost(post.idPost)
                                        onIndexSelect(index)
                                    },
                                    leadingIcon = { Icon(Icons.Default.Edit, null) }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Удалить пост", color = Color.Red) },
                                onClick = {
                                    showMenu = false
                                    onDelete(post.idPost)
                                },
                                leadingIcon = { Icon(Icons.Default.Delete, null, tint = Color.Red) }
                            )
                        }
                    }
                }
            }

            // ─── TYPE (Цель/Достижение) ─────────────────────────────
            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Task, contentDescription = null,
                    modifier = Modifier.size(16.dp), tint = appColors.btnBigBackG)
                Spacer(Modifier.width(6.dp))

                if (isEditing) {
                    // Режим редактирования — переключатель
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable {
                            currentType = if (currentType == "Цель") "Достижение" else "Цель"
                        },
                        color = Color.Gray.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            currentType,
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Text(post.typePost, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
            }

            // ─── TITLE ──────────────────────────────────────────────
            if (isEditing) {
                OutlinedTextField(
                    value = titleText,
                    onValueChange = { titleText = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    textStyle = LocalTextStyle.current.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
                    colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.Gray.copy(alpha = 0.1f)),
                    shape = RoundedCornerShape(8.dp)
                )
            } else {
                Text(post.titlePost, fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
            }

            // ─── DESCRIPTION ────────────────────────────────────────
            if (isEditing) {
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp, max = 120.dp)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    textStyle = LocalTextStyle.current.copy(fontSize = 14.sp),
                    colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.Gray.copy(alpha = 0.1f)),
                    shape = RoundedCornerShape(8.dp),
                    placeholder = { Text("Расскажите подробнее...") }
                )
            } else if (post.descriptionPost.isNotEmpty()) {
                Text(post.descriptionPost, fontSize = 14.sp, color = Color.DarkGray,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
            }

            // ─── SAVE/CANCEL (редактирование) ──────────────────────
            if (isEditing) {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    TextButton(onClick = { onEditToggle(false) }) {
                        Text("Отменить", color = Color.Gray)
                    }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = {
                        feedViewModel.updatePost(post.idPost, "postAchivementsData", titleText, description, currentType)
                        onEditToggle(false)
                    }) {
                        Text("Сохранить")
                    }
                }
            }

            // ─── PHOTO ──────────────────────────────────────────────
            if (post.isPhoto == "true" && post.urlImagePost.isNotEmpty()) {
                val postBitmap = loadedImages[post.idPost]
                if (postBitmap != null) {
                    val imageRatio = postBitmap.height.toFloat() / postBitmap.width.toFloat()
                    val maxHeightDp = with(LocalDensity.current) {
                        android.util.TypedValue.applyDimension(
                            android.util.TypedValue.COMPLEX_UNIT_DIP,
                            400f, context.resources.displayMetrics
                        )
                    }
                    val calculatedHeightDp = with(LocalDensity.current) {
                        val screenWidthPx = context.resources.displayMetrics.widthPixels - 34.dp.toPx()
                        minOf(screenWidthPx * imageRatio, maxHeightDp)
                    }

                    Image(
                        bitmap = postBitmap.asImageBitmap(),
                        contentDescription = "Фото поста",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .height(with(LocalDensity.current) { calculatedHeightDp.toDp() })
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onFullscreenImage(post.idPost, postBitmap) },
                        contentScale = ContentScale.Crop
                    )

                    // Кнопка смены фото (для своего поста в редактировании)
                    if (isEditing) {
                        Box(modifier = Modifier.fillMaxWidth().padding(end = 20.dp)) {
                            FloatingActionButton(
                                onClick = onPhotoPicker,
                                modifier = Modifier.align(Alignment.BottomEnd).size(36.dp),
                                containerColor = Color.Black.copy(alpha = 0.6f),
                                contentColor = Color.White
                            ) {
                                Icon(Icons.Default.CameraAlt, null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxWidth().height(200.dp)
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Gray.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                    LaunchedEffect(post.idPost) {
                        feedViewModel.loadPostImage(post.urlImagePost, post.idPost)
                    }
                }
            }

            // ─── REACTIONS + COMPLAINT ─────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Реакция (лайк) — используем реальный yandex_id вместо "current_user"
                val currentUserId = feedViewModel.myId
                var isReacted by remember(post.reactionsInfo, currentUserId) {
                    mutableStateOf(currentUserId.isNotEmpty() && post.reactionsInfo.containsKey(currentUserId))
                }
                var reactionType by remember(post.reactionsInfo, currentUserId) {
                    mutableStateOf(
                        if (currentUserId.isNotEmpty() && post.reactionsInfo.containsKey(currentUserId))
                            post.reactionsInfo[currentUserId] else null
                    )
                }

                val reactionIcon = if (isReacted && reactionType == "true") Icons.Default.Favorite
                    else Icons.Default.FavoriteBorder
                val reactionColor = if (isReacted) Color(0xFFE53935) else Color.Gray

                IconButton(onClick = {
                    feedViewModel.toggleReaction(post.idPost, "heart")
                    isReacted = !isReacted
                }, modifier = Modifier.size(32.dp)) {
                    Icon(reactionIcon, contentDescription = "Лайк",
                        tint = reactionColor, modifier = Modifier.size(20.dp))
                }
                if (post.countReactions != "0") {
                    Text(post.countReactions, fontSize = 12.sp, color = Color.Gray)
                }

                Spacer(Modifier.width(16.dp))

                // Жалоба
                IconButton(onClick = { onComplaint(post) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Flag, contentDescription = "Жалоба",
                        tint = Color.Gray, modifier = Modifier.size(18.dp))
                }
                Text("Пожаловаться", fontSize = 11.sp, color = Color.Gray)

                Spacer(Modifier.weight(1f))

                // Дата создания
                if (post.dataCreated.isNotEmpty()) {
                    Text(post.dataCreated.take(10), fontSize = 10.sp,
                        color = Color.Gray.copy(alpha = 0.6f))
                }
            }

            // Разделитель
            Divider(modifier = Modifier.padding(horizontal = 12.dp),
                color = Color.Gray.copy(alpha = 0.1f))
        }
    }
}

// ════════════════════════════════════════════════════════════════════════
// ║ ACTION POST CARD — iOS: ActionPostView                              ║
// ║ События: город, заголовок, описание, фото, аватарка, лайк, жалоба   ║
// ════════════════════════════════════════════════════════════════════════
@Composable
private fun ActionPostCard(
    post: PostAchievement,
    index: Int,
    appColors: com.evgeniy.meetway.ui.theme.AppColorScheme,
    loadedImages: Map<String, Bitmap>,
    loadedAvatars: Map<String, Bitmap>,
    feedViewModel: FeedViewModel,
    navController: NavController,
    isEditing: Boolean,
    onEditToggle: (Boolean) -> Unit,
    idSelectedPost: String,
    onSelectPost: (String) -> Unit,
    indexSelectedPost: Int,
    onIndexSelect: (Int) -> Unit,
    onDelete: (String) -> Unit,
    onComplaint: (PostAchievement) -> Unit,
    onFullscreenImage: (String, Bitmap?) -> Unit,
    onPhotoPicker: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    var description by remember { mutableStateOf(post.descriptionPost) }
    var titleText by remember { mutableStateOf(post.titlePost) }
    var cityText by remember { mutableStateOf(post.typePost) }

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        shape = RoundedCornerShape(8.dp),
        elevation = CardDefaults.cardElevation(1.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color.Gray.copy(alpha = 0.3f))
    ) {
        Column {
            // ─── CITY / TYPE (iOS: typePost — город) ───────────────
            if (isEditing) {
                OutlinedTextField(
                    value = cityText,
                    onValueChange = { cityText = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    textStyle = LocalTextStyle.current.copy(fontWeight = FontWeight.Bold, fontSize = 20.sp, textAlign = TextAlign.Center),
                    colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.Gray.copy(alpha = 0.1f)),
                    shape = RoundedCornerShape(8.dp)
                )
            } else {
                Text(post.typePost, fontWeight = FontWeight.Bold, fontSize = 20.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp))
            }

            // ─── TITLE ──────────────────────────────────────────────
            if (isEditing) {
                OutlinedTextField(
                    value = titleText,
                    onValueChange = { titleText = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    textStyle = LocalTextStyle.current.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
                    colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.Gray.copy(alpha = 0.1f)),
                    shape = RoundedCornerShape(8.dp)
                )
            } else {
                Text(post.titlePost, fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
            }

            // ─── DESCRIPTION ────────────────────────────────────────
            if (isEditing) {
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp, max = 120.dp)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    textStyle = LocalTextStyle.current.copy(fontSize = 14.sp),
                    colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.Gray.copy(alpha = 0.1f)),
                    shape = RoundedCornerShape(8.dp),
                    placeholder = { Text("Расскажите подробнее...") }
                )
            } else if (post.descriptionPost.isNotEmpty()) {
                Text(post.descriptionPost, fontSize = 14.sp, color = Color.DarkGray,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
            }

            // ─── SAVE/CANCEL ────────────────────────────────────────
            if (isEditing) {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    TextButton(onClick = { onEditToggle(false) }) {
                        Text("Отменить", color = Color.Gray)
                    }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = {
                        feedViewModel.updatePost(post.idPost, "postActionsData", titleText, description, cityText)
                        onEditToggle(false)
                    }) {
                        Text("Сохранить")
                    }
                }
            }

            // ─── PHOTO ──────────────────────────────────────────────
            if (post.isPhoto == "true" && post.urlImagePost.isNotEmpty()) {
                val postBitmap = loadedImages[post.idPost]
                if (postBitmap != null) {
                    val imageRatio = postBitmap.height.toFloat() / postBitmap.width.toFloat()
                    val context = LocalContext.current
                    val maxHeightDp = with(LocalDensity.current) {
                        android.util.TypedValue.applyDimension(
                            android.util.TypedValue.COMPLEX_UNIT_DIP,
                            350f, context.resources.displayMetrics
                        )
                    }
                    val calculatedHeightDp = with(LocalDensity.current) {
                        val screenWidthPx = context.resources.displayMetrics.widthPixels - 34.dp.toPx()
                        minOf(screenWidthPx * imageRatio, maxHeightDp)
                    }

                    Image(
                        bitmap = postBitmap.asImageBitmap(),
                        contentDescription = "Фото поста",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .height(with(LocalDensity.current) { calculatedHeightDp.toDp() })
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onFullscreenImage(post.idPost, postBitmap) },
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(modifier = Modifier.fillMaxWidth().height(180.dp)
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Gray.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                    LaunchedEffect(post.idPost) {
                        feedViewModel.loadPostImage(post.urlImagePost, post.idPost)
                    }
                }
            }

            // ─── FOOTER: Аватар + имя автора + меню + дата ────────
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Аватар
                val avatarBitmap = loadedAvatars[post.idAutor]
                if (avatarBitmap != null) {
                    Image(
                        bitmap = avatarBitmap.asImageBitmap(),
                        contentDescription = "Аватар",
                        modifier = Modifier.size(36.dp).clip(CircleShape)
                            .clickable {
                                if (post.nameAutor.isNotEmpty()) {
                                    navController.navigate("userProfile/${post.idAutor}")
                                }
                            },
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Surface(modifier = Modifier.size(36.dp), shape = CircleShape,
                        color = appColors.textFieldBackG) {
                        Icon(Icons.Default.Person, contentDescription = null,
                            modifier = Modifier.padding(6.dp), tint = appColors.btnBigBackG)
                    }
                    LaunchedEffect(post.idAutor) {
                        feedViewModel.loadAvatar(post.idAutor, post.urlImageAutor)
                    }
                }

                Spacer(Modifier.width(10.dp))

                // Имя + профессия + дата
                Column(modifier = Modifier.weight(1f)) {
                    if (post.nameAutor.isEmpty() && post.professionAutor == "Профессия" && post.counrtyAutor == "Страна проживания") {
                        Text("Аккаунт удален", fontSize = 11.sp, color = Color.Gray)
                    } else {
                        Text(post.nameAutor, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        if (post.professionAutor != "Профессия" && post.professionAutor.isNotEmpty()) {
                            Text(post.professionAutor, fontSize = 11.sp, color = Color.Gray,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (post.dataCreated.isNotEmpty()) {
                        Text(post.dataCreated.take(10), fontSize = 10.sp,
                            color = Color.Gray.copy(alpha = 0.6f))
                    }
                }

                // Меню
                if (post.idAutor == "current_user") {
                    Box {
                        IconButton(onClick = { showMenu = true }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.MoreVert, null,
                                modifier = Modifier.size(20.dp), tint = Color.Gray)
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            if (!isEditing) {
                                DropdownMenuItem(
                                    text = { Text("Редактировать") },
                                    onClick = {
                                        showMenu = false
                                        onEditToggle(true)
                                        onSelectPost(post.idPost)
                                        onIndexSelect(index)
                                    },
                                    leadingIcon = { Icon(Icons.Default.Edit, null) }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Удалить пост", color = Color.Red) },
                                onClick = { showMenu = false; onDelete(post.idPost) },
                                leadingIcon = { Icon(Icons.Default.Delete, null, tint = Color.Red) }
                            )
                        }
                    }
                }
            }

            // ─── REACTIONS + COMPLAINT ─────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                var isReacted by remember(post.reactionsInfo, feedViewModel.myId) {
                    mutableStateOf(feedViewModel.myId.isNotEmpty() && post.reactionsInfo.containsKey(feedViewModel.myId))
                }

                IconButton(onClick = {
                    feedViewModel.toggleReaction(post.idPost, "heart")
                    isReacted = !isReacted
                }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        if (isReacted) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        "Лайк",
                        tint = if (isReacted) Color(0xFFE53935) else Color.Gray,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (post.countReactions != "0") {
                    Text(post.countReactions, fontSize = 12.sp, color = Color.Gray)
                }

                Spacer(Modifier.width(16.dp))

                IconButton(onClick = { onComplaint(post) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Flag, "Жалоба", tint = Color.Gray, modifier = Modifier.size(18.dp))
                }
                Text("Пожаловаться", fontSize = 11.sp, color = Color.Gray)

                Spacer(Modifier.weight(1f))
            }

            Divider(modifier = Modifier.padding(horizontal = 12.dp),
                color = Color.Gray.copy(alpha = 0.1f))
        }
    }
}

// ════════════════════════════════════════════════════════════════════════
// ║ FULLSCREEN IMAGE VIEW — iOS: FullscreenImageView (zoom/pinch/drag)  ║
// ════════════════════════════════════════════════════════════════════════
@Composable
private fun FullscreenImageView(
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
                    detectTransformGestures { _, pan, zoom, _ ->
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

            // Кнопка закрытия (X) в правом верхнем углу, как в iOS
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    .size(40.dp)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Закрыть",
                    tint = Color.White)
            }
        }
    }
}

// ════════════════════════════════════════════════════════════════════════
// ║ CREATE ACTION POST DIALOG — iOS: showCardAction                     ║
// ║ Форма создания события: город, заголовок, описание, фото             ║
// ════════════════════════════════════════════════════════════════════════
@Composable
private fun CreateActionPostDialog(
    textPlace: String,
    onPlaceChange: (String) -> Unit,
    textTitle: String,
    onTitleChange: (String) -> Unit,
    textDescription: String,
    onDescriptionChange: (String) -> Unit,
    postPhotoUri: Uri?,
    onPhotoPick: () -> Unit,
    appColors: com.evgeniy.meetway.ui.theme.AppColorScheme,
    feedViewModel: FeedViewModel,
    onDismiss: () -> Unit,
    onPublish: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = true)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.95f),
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            border = BorderStroke(1.dp, Color.Black.copy(alpha = 0.3f))
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Создать событие", fontWeight = FontWeight.Bold, fontSize = 20.sp)

                // Город
                Text("Место проведения (город)", fontSize = 12.sp, color = Color.Gray)
                OutlinedTextField(
                    value = textPlace,
                    onValueChange = onPlaceChange,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Center),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true
                )

                // Заголовок
                Text("Заголовок", fontSize = 12.sp, color = Color.Gray)
                OutlinedTextField(
                    value = textTitle,
                    onValueChange = onTitleChange,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Center),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true
                )

                // Описание
                Text("Расскажите подробнее", fontSize = 12.sp, color = Color.Gray)
                OutlinedTextField(
                    value = textDescription,
                    onValueChange = onDescriptionChange,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 300.dp),
                    shape = RoundedCornerShape(10.dp)
                )

                Divider()

                // Фото
                Box(
                    modifier = Modifier.fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Gray.copy(alpha = 0.1f))
                        .clickable { onPhotoPick() },
                    contentAlignment = Alignment.Center
                ) {
                    if (postPhotoUri != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(postPhotoUri).crossfade(true).build(),
                            contentDescription = "Фото",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Image, null, modifier = Modifier.size(40.dp),
                                tint = Color.Gray)
                            Spacer(Modifier.height(8.dp))
                            Text("Нажмите, чтобы добавить фото", fontSize = 12.sp, color = Color.Gray)
                        }
                    }
                }

                // Кнопки
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("Отмена")
                    }
                    Button(
                        onClick = onPublish,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = appColors.btnBigBackG)
                    ) {
                        Text("Опубликовать")
                    }
                }
            }
        }
    }
}

// ════════════════════════════════════════════════════════════════════════
// ║ CREATE GOAL/ACHIEVEMENT POST DIALOG — iOS: showCardGoalVSachivements ║
// ║ Форма: тип (Цель/Достижение), заголовок, описание, фото              ║
// ════════════════════════════════════════════════════════════════════════
@Composable
private fun CreateGoalAchievementPostDialog(
    typePost: String,
    onTypeToggle: () -> Unit,
    textTitle: String,
    onTitleChange: (String) -> Unit,
    textDescription: String,
    onDescriptionChange: (String) -> Unit,
    postPhotoUri: Uri?,
    onPhotoPick: () -> Unit,
    appColors: com.evgeniy.meetway.ui.theme.AppColorScheme,
    feedViewModel: FeedViewModel,
    onDismiss: () -> Unit,
    onPublish: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = true)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.95f),
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            border = BorderStroke(1.dp, Color.Black.copy(alpha = 0.3f))
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Добавить цель или достижение", fontWeight = FontWeight.Bold, fontSize = 20.sp)

                // Тип
                Text("Укажите, это достижение или цель?", fontSize = 12.sp, color = Color.Gray)
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onTypeToggle),
                    color = Color.Gray.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        typePost,
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center
                    )
                }

                // Заголовок
                Text("Заголовок", fontSize = 12.sp, color = Color.Gray)
                OutlinedTextField(
                    value = textTitle,
                    onValueChange = onTitleChange,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Center),
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true
                )

                // Описание
                Text("Расскажите подробнее", fontSize = 12.sp, color = Color.Gray)
                OutlinedTextField(
                    value = textDescription,
                    onValueChange = onDescriptionChange,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 300.dp),
                    shape = RoundedCornerShape(10.dp)
                )

                Divider()

                // Фото
                Box(
                    modifier = Modifier.fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Gray.copy(alpha = 0.1f))
                        .clickable { onPhotoPick() },
                    contentAlignment = Alignment.Center
                ) {
                    if (postPhotoUri != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(postPhotoUri).crossfade(true).build(),
                            contentDescription = "Фото",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Image, null, modifier = Modifier.size(40.dp),
                                tint = Color.Gray)
                            Spacer(Modifier.height(8.dp))
                            Text("Нажмите, чтобы добавить фото", fontSize = 12.sp, color = Color.Gray)
                        }
                    }
                }

                // Кнопки
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("Отмена")
                    }
                    Button(
                        onClick = onPublish,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = appColors.btnBigBackG)
                    ) {
                        Text("Опубликовать")
                    }
                }
            }
        }
    }
}

// ════════════════════════════════════════════════════════════════════════
// ║ COMPLAINT DIALOG — iOS: sendShowComplaint                            ║
// ════════════════════════════════════════════════════════════════════════
@Composable
private fun ComplaintDialog(
    complaintText: String,
    onTextChange: (String) -> Unit,
    appColors: com.evgeniy.meetway.ui.theme.AppColorScheme,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Опишите проблему") },
        text = {
            Column {
                Text("Пожалуйста, расскажите о проблеме",
                    fontSize = 12.sp, color = Color.Gray)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = complaintText,
                    onValueChange = onTextChange,
                    placeholder = { Text("Текст жалобы...") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 200.dp),
                    shape = RoundedCornerShape(10.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onSubmit,
                colors = ButtonDefaults.buttonColors(containerColor = appColors.btnBigBackG)
            ) {
                Text("Отправить жалобу 🚨")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

// ════════════════════════════════════════════════════════════════════════
// ║ ONBOARDING ALERT — iOS: CustomAlertViewOnboard                       ║
// ════════════════════════════════════════════════════════════════════════
@Composable
private fun OnboardingAlert(
    text: String,
    onDismiss: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Card(
            modifier = Modifier
                .padding(bottom = 80.dp)
                .widthIn(max = 280.dp)
                .clickable(onClick = onDismiss),
            shape = RoundedCornerShape(16.dp),
            elevation = CardDefaults.cardElevation(4.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(16.dp)) {
                Icon(Icons.Default.Info, null, modifier = Modifier.size(32.dp),
                    tint = Color(0xFF2196F3))
                Spacer(Modifier.height(8.dp))
                Text(text, fontSize = 14.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Button(onClick = onDismiss) {
                    Text("Понятно")
                }
            }
        }
    }
}
