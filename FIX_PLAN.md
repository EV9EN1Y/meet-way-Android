# План исправления багов в Android MeetWay

## 1. Фото не загружаются в чате (бесконечная загрузка)

### Анализ iOS:
- `loadPhoto()` → `ObjectStorageYandex.downloadImage(photoUUID:, userId:)`
- PhotoURL формат: `https://storage.yandexcloud.net/baket-ivaaro/users/{userId}/{uuid}.jpg`
- `extractPhotoUUID()` — берёт lastPathComponent, убирает `.jpg`
- `extractUserId()` — ищет `users/` в URL и берёт следующий компонент

### Проверить в Android:
1. `ChatsScreen.kt` — `loadPhoto()` метод
2. `ObjectStorageService.kt` — `downloadImage()` метод
3. Как передаётся photoURL из CloudFunctionService → parseMessagesResponse
4. MediaCache — как кэшируются/загружаются фото

### Возможные причины:
- URL картинок приходит в snake_case (photo_url) vs camelCase (photoUrl)
- ObjectStorage сервис неправильно собирает S3 key
- Ошибка в экстракции userId/uuid из URL
- Неверный регион/credentials в S3

## 2. Видео не загружается (бесконечная загрузка)

### Анализ iOS:
- `loadVideo()` → `ObjectStorageYandex.downloadVideo(videoUUID:, userId:)`
- VideoURL формат: `https://storage.yandexcloud.net/baket-ivaaro/users/{userId}/{uuid}.mp4`
- Та же логика экстракции userId/uuid как у фото

### Проверить в Android:
1. `ChatsScreen.kt` — `loadVideo()` аналог (если есть)
2. `ObjectStorageService.kt` — `downloadVideo()` аналог
3. VideoCircleView — как рендерится
4. Как определяется что сообщение содержит videoURL

## 3. Реакции отправляются как отдельные сообщения

### Анализ iOS:
- `reactions: [String: String]?` — хранится в самом сообщении
- `addReaction(to:)` → `YandexDBManager.shared.addReactionToEncryptedMessage(chatId:, messageId:, reaction:)`
- Реакция НЕ НОВОЕ СООБЩЕНИЕ, а апдейт существующего
- `reactionsOverlayView()` — отображает реакции поверх сообщения

### Проверить в Android:
1. `CloudFunctionService.kt` — метод `addReaction` (action на сервере)
2. `ChatViewModel.kt` — метод `addReaction()`
3. Как отправляется реакция на сервер
4. Как сервер обрабатывает (может сервер создаёт отдельное сообщение вместо апдейта)

## Последовательность исправления:
1. Сначала фото (анализ и фикс)
2. Потом видео (анализ и фикс)  
3. Потом реакции (полная имплементация)
