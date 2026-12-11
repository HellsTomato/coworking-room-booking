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

### 1.4. Вывод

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

Таблица по всем обязательным требованиям FR-1---FR-4 заполняется в ЛР №6
после реализации FR-2 и FR-4 и повторного прогона на итоговом коммите.
