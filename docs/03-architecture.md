# Архитектура приложения

Документ фиксирует компоненты приложения, их связи и реальные файлы кода.
Схема используется в разборе [CR-1](02-validation.md) и обновляется, если
изменение затрагивает новые компоненты.

## 1. Слои и компоненты

| Слой | Компонент | Файл | Назначение |
|---|---|---|---|
| Клиент | React SPA | `frontend/src/App.jsx`, `frontend/src/pages/` | Экраны каталога, брони, «Мои брони», администрирования и входа |
| Клиент | Axios-клиент | `frontend/src/api/http.js` | Базовый URL `/api/v1`, заголовок `Authorization: Bearer` |
| Вход | JWT-фильтр | `backend/.../security/JwtAuthenticationFilter.java` | Читает токен, ставит аутентификацию в контекст |
| Вход | Правила доступа | `backend/.../config/SecurityConfig.java` | Что открыто, что требует роли `EMPLOYEE` |
| Вход | Точки отказа | `backend/.../security/RestAuthenticationEntryPoint.java`, `RestAccessDeniedHandler.java` | `401` и `403` в формате `ApiError` |
| Web | Контроллеры | `backend/.../web/AuthController.java`, `BookingController.java` | HTTP-эндпоинты, валидация запросов |
| Бизнес-логика | Сервисы | `backend/.../service/AuthService.java`, `BookingService.java` | Правила: уникальный email, проверка слота, bcrypt |
| Хранение | Репозитории | `backend/.../repository/*Repository.java` | Spring Data JPA |
| Хранение | Сущности | `backend/.../domain/` | `User`, `Room`, `Booking`, `Review` |
| Хранение | БД | H2 (локально и тесты), PostgreSQL | Таблицы `users`, `rooms`, `bookings`, `reviews` |

## 2. Схема компонентов

```mermaid
flowchart LR
    subgraph Browser["Браузер"]
        UI["React SPA<br/>frontend/src"]
        HTTP["axios<br/>Authorization: Bearer"]
    end

    subgraph Backend["Spring Boot"]
        SEC["SecurityConfig<br/>JwtAuthenticationFilter"]
        WEB["AuthController<br/>BookingController"]
        SRV["AuthService<br/>BookingService"]
        REPO["UserRepository<br/>RoomRepository<br/>BookingRepository"]
    end

    DB[("H2 / PostgreSQL")]

    UI --> HTTP
    HTTP -->|"POST /api/v1/auth/*<br/>POST /api/v1/bookings"| SEC
    SEC --> WEB
    WEB --> SRV
    SRV --> REPO
    REPO --> DB
```

## 3. CR-1: задействованные компоненты

Изменение «Регистрация и вход с JWT» проходит по цепочке:

```text
LoginPage / RegisterPage
  -> api/auth.js
  -> api/http.js (Bearer)
  -> JwtAuthenticationFilter (для защищённых запросов)
  -> AuthController
  -> AuthService
  -> UserRepository -> БД users
  -> JwtService (выпуск токена)
```

| Компонент | Состояние | Изменение по CR-1 |
|---|---|---|
| `frontend/src/auth/AuthProvider.jsx` | существует | без изменений: уже принимает `token` и `user` |
| `frontend/src/api/auth.js` | существует | без изменений: `POST /auth/login`, `POST /auth/register` |
| `backend/.../security/JwtService.java` | **новый** | выпуск и проверка HS256 |
| `backend/.../security/JwtAuthenticationFilter.java` | **новый** | разбор заголовка, роли |
| `backend/.../security/RestAuthenticationEntryPoint.java` | **новый** | ответ `401` |
| `backend/.../security/RestAccessDeniedHandler.java` | **новый** | ответ `403` |
| `backend/.../web/AuthController.java` | **новый** | `POST /api/v1/auth/register`, `/login` |
| `backend/.../service/AuthService.java` | **новый** | проверка уникальности, bcrypt, вход |
| `backend/.../config/SecurityConfig.java` | изменён | `/api/v1/auth/**` открыт, stateless-режим |
| `backend/.../service/BookingService.java` | без изменений | создание брони уже проверяло слот |
| `backend/.../repository/UserRepository.java` | без изменений | `findByEmail` уже был |

## 4. Поток одного защищённого запроса

1. Пользователь отправляет форму входа, `api/auth.js` вызывает `POST /api/v1/auth/login`.
2. `AuthController` передаёт данные в `AuthService`, тот находит пользователя и сверяет bcrypt-хэш.
3. `JwtService` выпускает токен: `sub` = email, `userId`, `role`, `exp`.
4. Frontend сохраняет токен и добавляет `Authorization: Bearer` к каждому запросу.
5. `JwtAuthenticationFilter` проверяет подпись и срок, ставит `ROLE_EMPLOYEE` в контекст.
6. `SecurityConfig` пропускает запрос к `BookingController`, `BookingService` создаёт бронь.

## 5. Компоненты, добавленные в ЛР №6

| Компонент | Назначение | Требование |
|---|---|---|
| `web/RoomController.java` | `GET /api/v1/rooms` с фильтрами и доступностью, `GET /api/v1/rooms/{id}` | FR-2 |
| `service/RoomService.java` | Отбор комнат по вместимости, оборудованию и занятости интервала | FR-2 |
| `web/BookingController#cancel` | `PATCH /api/v1/bookings/{id}/cancel` | FR-4 |
| `web/BookingController#myBookings` | `GET /api/v1/bookings/me` с параметром `scope` (`active` или `history`) | FR-6 |
| `service/BookingService#cancel` | Проверка владельца, статуса и времени начала | FR-4 |
| `repository/BookingRepository` | Выборка пересекающихся броней и броней пользователя | FR-2, FR-4, FR-6 |
| `config/DemoDataInitializer.java` | Демонстрационные комнаты, пользователи и брони | FR-1---FR-4 (демо) |
| `docker-compose.yaml` | Сервисы `app`, `web`, `tests` | NFR-5 |

Схема выше не меняется: новые эндпоинты используют те же слои
`web → service → repository`. Сервис `tests` собирается из стадии `package`
в `backend/Dockerfile`: к моменту запуска все зависимости уже скачаны при сборке
образа, поэтому повторный прогон не требует сети и идёт той же командой Maven,
что и на хосте.
