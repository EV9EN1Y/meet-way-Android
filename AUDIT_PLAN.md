# AUDIT PLAN — Android MeetWay (~4 часа)

## Цель
Привести сетевые функции Android приложения к полному соответствию iOS эталону (YandexDBManager.swift + Model.swift).

## Решённые проблемы (уже починил)
- [x] CloudFunctionService.parseUserProfile(): неверные имена полей (profile → userData/profile_info)
- [x] CloudFunctionService: добавлен HttpLoggingInterceptor
- [x] ProfileViewModel.saveToServer(): переключен с ApiService (Retrofit) на CloudFunctionService (OkHttp)
- [x] ProfileViewModel.loadAlienUserData(): переключен на CloudFunctionService + восстановлена функция
- [x] Gson/keySet() ошибки компиляции

## Оставшиеся функции для аудита (порядок важен)

### 1. Регистрация / Вход (AuthViewModel / CloudFunctionService)
- [ ] loginWithYandex — сверить параметры запроса
- [ ] registerWithYandex — сверить параметры запроса
- [ ] exchangeYandexToken — проверить action / ответ сервера
- [ ] checkNickname — проверить URL и параметры

### 2. Посты / Лента (FeedViewModel + CloudFunctionService)
- [ ] searchPostsByType — проверить action, параметры пагинации
- [ ] loadMorePosts — offset/limit как в iOS
- [ ] addPost — проверить все поля (особенно reactionsInfo JSON)
- [ ] setReaction / handleUserReaction
- [ ] deletePost / updatePost

### 3. Чаты (ChatViewModel + CloudFunctionService)
- [ ] loadChats — пагинация
- [ ] loadMessages — пагинация
- [ ] sendMessage — шифрование
- [ ] markMessagesAsRead

### 4. Поиск
- [ ] searchUsers
- [ ] getSearchKeys

### 5. Жалобы
- [ ] complaintUser
- [ ] getComplaints
- [ ] updateComplaintStatus

### 6. Уведомления
- [ ] registerPushToken

### 7. Object Storage
- [ ] uploadImage — сигнатуры запросов
- [ ] downloadImage
- [ ] deleteImage
- [ ] uploadAudio / downloadAudio / deleteAudio

## Методология для каждой функции
1. Прочитать реализацию в iOS YandexDBManager.swift (найти exact action/параметры)
2. Прочитать реализацию в iOS Model.swift (поля модели)
3. Найти соответствующую функцию в Android CloudFunctionService.kt
4. Проверить:
   - action (должен совпадать)
   - имена полей (yandexId vs uid)
   - формат updateData (JSON string vs object)
   - тип возвращаемого значения
   - обработку ошибок
5. Исправить если нужно
6. Проверить что другие функции не сломались
7. Записать в progress.json
