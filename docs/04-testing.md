# Протоколы проверки

Документ фиксирует проверяемые свойства версии проекта: что именно проверяли,
какой командой, что ожидали и что увидели. Записи привязаны к коммитам, чтобы
результат можно было воспроизвести.

## 1. ЛР №5: проверка свойства версии до и после CR-1

### 1.1. Проверяемое свойство

| Поле | Значение |
|---|---|
| Требование | FR-1 (признак выполнения) |
| Сценарий | US-1 «Регистрация и вход в систему» |
| Контракт | [interface-contract.md](interface-contract.md), раздел «Аутентификация» |
| Ветка | `lab-5` |
| Команда | `mvn -f backend/pom.xml test` |

Свойство: **защищённый эндпоинт без действующего JWT отклоняется, а с токеном
сотрудника — выполняется.** Фрагмент кода, который обеспечивает свойство:
`backend/src/main/java/ru/coworking/booking/config/SecurityConfig.java` (правила
доступа) и `backend/src/main/java/ru/coworking/booking/security/JwtAuthenticationFilter.java`
(проверка подписи и срока).

### 1.2. Исходное состояние (до CR-1)

На коммите `3ca735c` (ветка `lab-4`) эндпоинтов `POST /api/v1/auth/register` и
`POST /api/v1/auth/login` нет: `AuthController` в составе исходников отсутствует,
поэтому токен получить невозможно.

| Шаг | Действие | Ожидание | Наблюдение | Вывод |
|---|---|---|---|---|
| 1 | Проверка состава исходников коммита `3ca735c` | `AuthController` и `JwtService` существуют | Файлов нет | Сценарий US-1 прерывается: JWT получить негде |
| 2 | `POST /api/v1/bookings` без заголовка `Authorization` | `401` и код `UNAUTHORIZED` | `403`, тело ответа пустое | Код ошибки не соответствует контракту, формат `ApiError` не возвращается |
| 3 | `mvn -f backend/pom.xml test` | Все тесты проходят | `Tests run: 3, Failures: 1`: `Status expected:<200> but was:<201>` в `createsPendingBookingAndPersistsIt` | Сборка красная: тест ожидал `200`, а контроллер по контракту отдаёт `201` |

### 1.3. Состояние после CR-1

Ветка `lab-5`, коммит `c530470` («feat(auth): add JWT registration and login for FR-1 (CR-1)»).

| Шаг | Действие | Ожидание | Наблюдение | Вывод |
|---|---|---|---|---|
| 1 | `AuthControllerIntegrationTests.registerReturnsTokenAndStoresOnlyBcryptHash` | `201`, токен, хэш `$2…` | пройден | Регистрация работает, пароль хранится как bcrypt |
| 2 | `AuthControllerIntegrationTests.loginReturnsTokenForValidCredentials` | `200` и токен | пройден | Вход выдаёт JWT |
| 3 | `AuthControllerIntegrationTests.loginRejectsWrongPassword` | `401 UNAUTHORIZED` | пройден | Неверный пароль отклоняется |
| 4 | `BookingControllerIntegrationTests.rejectsRequestWithoutToken` | `401`, бронь не создана | пройден | Запрос без токена отклонён, данных нет |
| 5 | `BookingControllerIntegrationTests.rejectsTamperedToken` | `401` | пройден | Изменённая подпись не принимается |
| 6 | `AuthControllerIntegrationTests.adminTokenIsRejectedOnEmployeeOperation` | `403 FORBIDDEN` | пройден | Роль `ADMIN` не создаёт бронь |

Итог прогона: **11 тестов, 0 ошибок, 0 пропущенных** (`Tests run: 11, Failures: 0, Errors: 0`).

### 1.4. Проверка через HTTP на запущенном приложении

Приложение собрано и запущено из jar на локальном порту 8099 с базой в памяти:

```text
java -jar target/room-booking-api-0.1.0-SNAPSHOT.jar --server.port=8099 \
  "--spring.datasource.url=jdbc:h2:mem:demo;MODE=PostgreSQL;DB_CLOSE_DELAY=-1" \
  --spring.jpa.hibernate.ddl-auto=create-drop
```

| Запрос | Ответ |
|---|---|
| `POST /api/v1/auth/register` с `{"email":"anna@example.com","password":"Secret123!","fullName":"Anna Smirnova"}` | `201`, в теле `token` длиной 207 символов и `user.role = EMPLOYEE` |
| `POST /api/v1/auth/login` с верным паролем | `200`, новый `token` |
| `POST /api/v1/auth/login` с неверным паролем | `401`, `{"code":"UNAUTHORIZED","message":"Invalid email or password"}` |
| `POST /api/v1/bookings` без заголовка | `401`, `{"code":"UNAUTHORIZED","message":"JWT is missing or invalid"}` |
| `POST /api/v1/bookings` с токеном сотрудника | `400`, `{"code":"VALIDATION_ERROR","message":"Room does not exist"}` |
| `POST /api/v1/auth/login` с пустыми полями | `400`, код `VALIDATION_ERROR` |

Заголовок выпущенного токена: `{"alg":"HS256","typ":"JWT"}`. Запрос с токеном дошёл до
`BookingService`, то есть аутентификация сработала; `400` объясняется тем, что в пустой
базе ещё нет комнат — демонстрационные данные добавляются в ЛР №6.

### 1.5. Вывод

Свойство выполняется: запрос без токена отклоняется с `401` в формате `ApiError`,
а запрос с токеном `EMPLOYEE` проходит. Сценарий US-1 проходит через обычные
эндпоинты, а не только на mock API.

## 2. Связанные проверки

| Проверка | Команда | Результат |
|---|---|---|
| Backend-тесты | `mvn -f backend/pom.xml test` | 11 из 11 |
| Frontend-тесты | `npm run test:run` в каталоге `frontend` | 7 из 7 |
| Линтер frontend | `npm run lint` | 0 ошибок |
| Сборка frontend | `npm run build` | успешно |

## 3. ЛР №6: таблица проверки обязательных требований

Проверки выполнены на ветке `lab-6`. Команды:

```bash
mvn -f backend/pom.xml test                        # локально: 27 тестов
docker compose run --build --rm -T tests           # в контейнере: те же тесты
```

| Требование и сценарий | Исходные данные и действие | Ожидаемый результат | Фактический результат |
|---|---|---|---|
| FR-1 / US-1 | `POST /api/v1/auth/register` с `anna@example.com` / `Secret123!` / «Анна Смирнова» | `201`, JWT, роль `EMPLOYEE`, в БД bcrypt-хэш | `201`, токен 207 символов, роль `EMPLOYEE`, хэш начинается с `$2` |
| FR-1 / US-1 | `POST /api/v1/auth/login` с верным паролем | `200` и JWT | `200`, токен получен |
| FR-1 / US-1 | `POST /api/v1/auth/login` с неверным паролем | `401 UNAUTHORIZED` | `401`, код `UNAUTHORIZED` |
| FR-1 / US-1 | `POST /api/v1/bookings` без заголовка `Authorization` | `401 UNAUTHORIZED`, бронь не создана | `401`, бронь не создана |
| FR-1 / US-1 | `POST /api/v1/bookings` с токеном роли `ADMIN` | `403 FORBIDDEN` | `403`, код `FORBIDDEN` |
| FR-2 / US-2 | `GET /api/v1/rooms` без фильтров | Только неархивные комнаты | Альфа, Бета, Гамма, Дельта — 4 комнаты, «Архив» отсутствует |
| FR-2 / US-2 | `GET /api/v1/rooms?capacity=6` | Комнаты вместимостью не меньше 6 | Бета (6), Гамма (10) |
| FR-2 / US-2 | `GET /api/v1/rooms?equipment=whiteboard` | Комнаты с нужным оборудованием | Альфа и Гамма |
| FR-2 / US-2 | `from`/`to` пересекают подтверждённую бронь «Альфы» | Занятая комната исключена из выдачи | «Альфа» отсутствует, остальные есть |
| FR-2 / US-2 | `from` позже `to` | `400 VALIDATION_ERROR` | `400`, код `VALIDATION_ERROR` |
| FR-2 / US-2 | `GET /api/v1/rooms?includeArchived=true` с токеном `EMPLOYEE` | `403 FORBIDDEN` | `403`, код `FORBIDDEN` |
| FR-3 / US-3 | `POST /api/v1/bookings` с корректным слотом | `201`, статус `PENDING` | `201`, `PENDING`, бронь в БД |
| FR-3 / US-3 | Повторная заявка на занятый интервал | `409 BOOKING_TIME_CONFLICT`, число броней не растёт | `409`, в БД осталась 1 бронь |
| FR-3 / US-3 | Дата в прошлом | `400 VALIDATION_ERROR` | `400`, бронь не создана |
| FR-4 / US-4 | Отмена собственной брони `PENDING` | `200`, статус `CANCELLED` | `200`, статус `CANCELLED` в БД |
| FR-4 / US-4 | Отмена брони другого пользователя | `403 FORBIDDEN`, статус не меняется | `403`, статус остался `PENDING` |
| FR-4 / US-4 | Отмена начавшейся подтверждённой брони | `409 BOOKING_ALREADY_STARTED` | `409`, код `BOOKING_ALREADY_STARTED` |
| FR-4 / US-4 | Повторная отмена уже отменённой | `409 BOOKING_NOT_CANCELLABLE` | `409`, код `BOOKING_NOT_CANCELLABLE` |
| FR-4 / US-4 | Отмена без токена | `401 UNAUTHORIZED` | `401` |
| FR-6 / US-6 | `GET /api/v1/bookings/me?scope=active` | Только `PENDING` и `CONFIRMED` | 1 запись, статус `PENDING` |
| FR-6 / US-6 | `GET /api/v1/bookings/me?scope=history` | Только завершённые и отменённые | 1 запись, статус `CANCELLED` |
| FR-6 / US-6 | Неизвестное значение `scope` | `400 VALIDATION_ERROR` | `400`, код `VALIDATION_ERROR` |

Итог: `Tests run: 27, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS` и для
локального прогона, и для прогона в контейнере командой
`docker compose run --build --rm -T tests`.
