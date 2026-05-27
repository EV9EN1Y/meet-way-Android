# CHAT FIX PLAN — Аудит iOS vs Android + пошаговый ремонт

## Найденные проблемы

### 1. Поля ответа сервера — iOS ожидает:
| Поле сервера | iOS | Android (было) | Статус |
|---|---|---|---|
| `id` | ✅ `data["id"]` | ❌ искал `chatId` | ✅ Исправлено |
| `participants` | ✅ `data["participants"]` | ✅ | ✅ |
| `lastMessage` | ✅ `data["lastMessage"]` | ✅ | ✅ |
| `timestamp` (ISO8601) | ✅ `data["timestamp"]` as? String | ❌ искал `lastMessageTime` as Number | ✅ Исправлено |
| `lastMessageSender` | ❌ нет такого поля | ❌ искал | ✅ Убрано |
| `unreadCount` | ❌ нет такого поля | ❌ искал | ✅ Убрано |

### 2. SecureStorage.getValue("yandexId") — неверный ключ
- Хранится как `"myID"`, а читается как `"yandexId"` — возвращает null
- Влияет на вычисление `otherUserId`

### 3. loadChats() — не вызывается или не видно в логах
- UI вызывает `chatViewModel.loadChats()` в LaunchedEffect
- Но в логах нет никакого вывода ChatViewModel — возможно не доходит до таба

### 4. iOS шифрует сообщения (MessageCryptoManager), Android — нет
- Перед отправкой iOS: `MessageCryptoManager.encryptMessage(text)` 
- В запросе iOS: `text` = encrypted, `pushText` = original, `isEncrypted: true`
- Android: отправляет plain text

### 5. iOS дешифрует сообщения при получении
- `MessageCryptoManager.decryptMessage(text, user1, user2)`
- Android: никакого дешифрования

### 6. iOS sendMessage НЕ требует chatId
- Параметры: `receiverId`, `text`(encrypted), `pushText`, `isEncrypted`, медиа
- Сервер сам определяет chatId
- Android sendMessage требует chatId — нужно проверить

## План ремонта

### Шаг 1: Fix SecureStorage key
- `loadChats()`: `SecureStorage.getValue("yandexId")` → `SecureStorage.getMyId()`
- Или добавить в SecureStorage метод `getMyId()`

### Шаг 2: Fix chats loading + add logging
- Проверить что getUserChats/WithPreview вызывается
- Добавить подробное логирование каждого шага

### Шаг 3: Message encryption/decryption
- Перед отправкой: шифровать через EncryptionUtil
- После получения: дешифровать сообщения
- Поля `isEncrypted`, `pushText`

### Шаг 4: SendMessage — align with iOS
- Убрать chatId из обязательных, только receiverId
- Добавить isEncrypted, pushText
- Медиа поля

### Шаг 5: parseMessagesResponse — fix fields
- id, senderId, text, timestamp (ISO8601), isEncrypted
- reactions[userId: reaction]
- media fields
