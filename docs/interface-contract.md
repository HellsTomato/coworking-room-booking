# Серверный контракт интерфейса

## Аутентификация: регистрация и вход

Раздел добавлен в ЛР №5 по запросу CR-1 и реализует **FR-1** и **US-1** из
[01-requirements.md](01-requirements.md). Разбор изменения — в
[02-validation.md](02-validation.md).

### Назначение и связи

Операции выдают JWT, который затем передаётся в заголовке
`Authorization: Bearer <JWT>` при вызове защищённых эндпоинтов. Реализация backend:
`AuthController#register` / `AuthController#login` вызывают `AuthService`, токен
выпускает `JwtService`.

### Регистрация

```http
POST /api/v1/auth/register HTTP/1.1
Content-Type: application/json

{"email":"anna@example.com","password":"Secret123!","fullName":"Анна Смирнова"}
```

| Поле | Тип | Обязательность и условия |
|---|---|---|
| `email` | string | Обязательно; корректный адрес; не должен быть занят; не длиннее 254 символов |
| `password` | string | Обязательно; от 8 до 100 символов; хранится только как bcrypt-хэш |
| `fullName` | string | Обязательно; отображаемое имя, не длиннее 100 символов |

Роль всегда `EMPLOYEE`: администратора создаёт владелец системы, а не публичная форма.

Успешный ответ `201 Created`:

```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJhbm5hQGV4YW1wbGUuY29tIn0.signature",
  "user": {
    "userId": 7,
    "email": "anna@example.com",
    "fullName": "Анна Смирнова",
    "role": "EMPLOYEE"
  }
}
```

### Вход

```http
POST /api/v1/auth/login HTTP/1.1
Content-Type: application/json

{"email":"anna@example.com","password":"Secret123!"}
```

Успешный ответ `200 OK` — та же структура, что у регистрации: `token` и `user`.

### Токен

JWT подписан алгоритмом `HS256`. Полезная нагрузка: `sub` (email), `userId`, `role`,
`iat`, `exp`. Срок действия — 3600 секунд. Секрет подписи задаётся переменной
окружения `JWT_SECRET`, а значение по умолчанию предназначено только для локального
запуска. В рабочем окружении секрет в репозиторий не попадает.

### Ошибки

| HTTP | Причина | Ожидаемое содержимое |
|---:|---|---|
| `400` | Пустые или неверные поля, пароль короче 8 символов, занятый email | Код `VALIDATION_ERROR` |
| `401` | Неверная пара email и пароль; токен отсутствует, повреждён или просрочен | Код `UNAUTHORIZED` |
| `403` | Токен действителен, но роли не хватает для операции | Код `FORBIDDEN` |

## Создание бронирования

### Назначение и связи

Операция создаёт заявку сотрудника на свободный временной слот переговорной
комнаты. Она реализует **FR-3** и **US-3** из [01-requirements.md](01-requirements.md).
Реализация backend: `BookingController#create` вызывает
`BookingService#create`.

### Вызов

Операцию вызывает React-форма создания брони через Axios-модуль
`frontend/src/api/`. Клиент отправляет:

```http
POST /api/v1/bookings HTTP/1.1
Host: localhost:8080
Content-Type: application/json
Authorization: Bearer <JWT>
```

`userId` не передаётся клиентом: сервер извлекает пользователя из JWT.

### Входные данные

```json
{
  "roomId": 12,
  "date": "2026-12-10",
  "timeFrom": "10:00:00+03:00",
  "timeTo": "12:00:00+03:00"
}
```

| Поле | Тип | Обязательность и условия |
|---|---|---|
| `roomId` | `long` | Обязательно; комната должна существовать и не быть архивной. |
| `date` | ISO-8601 date | Обязательно; дата не может быть в прошлом. |
| `timeFrom` | ISO-8601 time with offset | Обязательно; начало слота. |
| `timeTo` | ISO-8601 time with offset | Обязательно; должно быть позже `timeFrom`. |

Сервер объединяет `date` и время в `OffsetDateTime`. Новая бронь не создаётся,
если слот пересекается с `PENDING` или `CONFIRMED` бронью той же комнаты.

### Успешный ответ

HTTP `201 Created`:

```json
{
  "bookingId": 42,
  "roomId": 12,
  "userId": 7,
  "date": "2026-12-10",
  "timeFrom": "10:00:00+03:00",
  "timeTo": "12:00:00+03:00",
  "status": "PENDING"
}
```

### Ошибки

| HTTP | Причина | Ожидаемое содержимое |
|---:|---|---|
| `400` | Отсутствует или неверно задано поле; `date` в прошлом; `timeFrom >= timeTo` | Код `VALIDATION_ERROR` и список ошибочных полей |
| `401` | JWT отсутствует, некорректен или просрочен | Код `UNAUTHORIZED` |
| `403` | Пользователь не имеет роли `EMPLOYEE` | Код `FORBIDDEN` |
| `409` | Слот пересекается с активной бронью | Код `BOOKING_TIME_CONFLICT` и сообщение о занятом интервале |

## Пример успешного вызова

Запрос:

```http
POST http://localhost:8080/api/v1/bookings
Content-Type: application/json
Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.example

{"roomId":12,"date":"2026-12-10","timeFrom":"10:00:00+03:00","timeTo":"12:00:00+03:00"}
```

Ответ:

```http
HTTP/1.1 201 Created
Content-Type: application/json
```

```json
{
  "bookingId": 42,
  "roomId": 12,
  "userId": 7,
  "date": "2026-12-10",
  "timeFrom": "10:00:00+03:00",
  "timeTo": "12:00:00+03:00",
  "status": "PENDING"
}
```

## Пример пересечения

Предположим, комната `12` уже занята подтверждённой бронью с
`10:00:00+03:00` до `12:00:00+03:00`. Запрос на интервал
`11:00:00+03:00`--`13:00:00+03:00`:

```http
POST http://localhost:8080/api/v1/bookings
Content-Type: application/json
Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.example

{"roomId":12,"date":"2026-12-10","timeFrom":"11:00:00+03:00","timeTo":"13:00:00+03:00"}
```

Ответ:

```http
HTTP/1.1 409 Conflict
Content-Type: application/json
```

```json
{
  "code": "BOOKING_TIME_CONFLICT",
  "message": "Room 12 is already booked for the requested time slot"
}
```
