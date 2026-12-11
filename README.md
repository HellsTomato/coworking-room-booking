# Coworking Room Booking System

Система бронирования переговорных комнат коворкинга. Сотрудники ищут доступные
комнаты и создают заявки; администратор управляет комнатами и подтверждает либо
отклоняет брони.

Проект состоит из двух частей:

| Часть | Технологии | Каталог |
|---|---|---|
| Backend REST API | Java 21, Spring Boot 3.4.2, Spring Security, Spring Data JPA, H2/PostgreSQL, Maven | `backend/` |
| Frontend SPA | JavaScript, React 18, React Router, Axios, Vite | `frontend/` |

## Предварительные требования

- Docker Desktop 4+ с запущенным Docker Engine;
- Node.js 22+ и npm 10+ — только для локального запуска frontend без Docker.

## Быстрый старт

```bash
docker compose up --build
```

Одна команда поднимает backend и frontend:

| Сервис | Адрес | Проверка |
|---|---|---|
| Frontend | <http://localhost:5173> | открывается каталог комнат |
| Backend health | <http://localhost:8080/actuator/health> | `{"status":"UP"}` |

Frontend открывается на <http://localhost:5173>, backend health доступен на
<http://localhost:8080/actuator/health>. Сборка Maven и тесты backend
выполняются внутри Docker-образа; локальные Java и Maven не нужны. Данные H2
сохраняются в Docker volume `backend-h2-data`.

### Демонстрационный режим

Backend реализует регистрацию и вход с JWT (`POST /api/v1/auth/*`), каталог комнат
(`GET /api/v1/rooms`), создание брони (`POST /api/v1/bookings`), её отмену
(`PATCH /api/v1/bookings/{id}/cancel`) и список своих броней (`GET /api/v1/bookings/me`).
Управление комнатами администратором и отзывы пока не реализованы на сервере.

По умолчанию интерфейс работает с настоящим backend. Демонстрационный mock API
включается переменной `VITE_MOCK_API=true` и нужен, чтобы проверить экраны
администратора и отзывов. Он повторяет контракт
[interface-contract.md](docs/interface-contract.md), включая `409`.

Тестовые учётные записи backend создаёт вместе с демонстрационными данными:

| Роль | Email | Пароль |
|---|---|---|
| Сотрудник | `employee@example.com` | `Secret123!` |
| Администратор | `admin@example.com` | `Secret123!` |

Как увидеть ошибку 409:

1. Войти как `employee@example.com`.
2. В каталоге открыть комнату «Альфа» → «Забронировать».
3. Выбрать завтрашнюю дату, интервал `11:00`–`13:00` (интервал `10:00`–`12:00`
   уже занят подтверждённой бронью из демонстрационного набора).
4. Нажать «Создать бронь» — появится блок «Выбранное время уже занято», форма
   сохранит данные, новая бронь не создастся.

Чтобы включить демонстрационный mock API, задайте переменную. PowerShell:

```powershell
$env:VITE_MOCK_API = "true"
docker compose up --build
```

bash:

```bash
VITE_MOCK_API=true docker compose up --build
```

## Запуск backend

```bash
docker compose up --build app
```

### Проверка работоспособности

1. Запустить backend командой выше.
2. Открыть <http://localhost:8080/actuator/health>.
3. Ожидаемый ответ: `{"status":"UP"}`.

## Запуск frontend

Рекомендуемый способ — Docker (локальный Node.js не требуется):

```bash
docker compose up --build web
```

Vite поднимается внутри контейнера, исходники копируются в образ. После
изменений в коде пересоберите контейнер командой `docker compose up --build web`.
Остановка — `docker compose down`.

Локальный запуск без Docker:

```bash
cd frontend
npm ci
npm run dev
```

Vite проксирует запросы `/api` на `VITE_PROXY_TARGET` (по умолчанию
`http://localhost:8080`). В Docker Compose переменная указывает на
`http://app:8080`, поэтому браузер обращается к API same-origin и CORS не
требуется.

## Frontend: команды проверки

Все npm-команды запускаются через Docker из корня проекта:

```bash
docker compose run --rm --no-deps web npm run lint
docker compose run --rm --no-deps web npm run test:run
docker compose run --rm --no-deps web npm run build
```

| Команда | Что проверяет |
|---|---|
| `npm run lint` | ESLint: ошибки и потенциально опасные конструкции в JS/JSX. |
| `npm run test:run` | Vitest + React Testing Library: 3 файла, 7 тестов. |
| `npm run build` | Продакшен-сборка Vite в `frontend/dist`. |

Локальные эквиваленты (из каталога `frontend`):

```bash
npm ci
npm run lint
npm run test:run
npm run build
```

Тесты frontend:

| Файл | Сценарии |
|---|---|
| `frontend/src/components/BookingForm.test.jsx` | Успешное создание брони, ошибка `409`, граничный случай `timeFrom >= timeTo`. |
| `frontend/src/pages/CatalogPage.test.jsx` | Успешная загрузка каталога и отображение ошибки API с повтором. |
| `frontend/src/App.test.jsx` | Защищённые маршруты: редирект на вход и запрет админ-раздела для сотрудника. |

## Backend-тесты

Тесты запускаются той же командой Compose, что и в CI:

```bash
docker compose run --build --rm -T tests
```

Команда собирает образ из `backend/Dockerfile`, прогоняет `mvn verify` и
завершается с кодом Maven: `0` при успехе и ненулевым при падении любого теста.
Набор backend: 27 проверок — регистрация и вход с JWT, отказы `401`/`403`,
создание брони и конфликт `409`, поиск комнат с фильтрами, отмена брони и список
своих броней.

## Контейнерный выпуск

Один файл [docker-compose.yaml](docker-compose.yaml) описывает три сценария:

| Команда | Что запускает |
|---|---|
| `docker compose run --build --rm -T tests` | Однократный прогон автотестов backend |
| `docker compose up --build app` | REST API на <http://localhost:8080> |
| `docker compose up --build` | Полный стек: API и интерфейс на <http://localhost:5173> |

Подробности, демонстрационные данные и остановка сервисов — в
[docs/05-deployment.md](docs/05-deployment.md).

## CI

| Workflow | Файл | Когда запускается | Шаги |
|---|---|---|---|
| Backend CI | `.github/workflows/backend-ci.yml` | Все PR; push в `main` и `lab-*` | `docker compose run --build --rm -T tests`, затем `docker compose build app` |
| Frontend CI | `.github/workflows/frontend-ci.yml` | Все PR; push в `main` и `lab-*` | `npm ci`, `npm run lint`, `npm run test:run`, `npm run build` |

Оба workflow запускаются на `ubuntu-24.04`. Backend использует Docker, frontend — Node.js 22.

## Протокол проверки запуска

| Дата | ОС | Проверял | Окружение | Результат |
|---|---|---|---|---|
| 2026-11-01 | Windows | Backend Developer | Docker 29.9.2 / Compose 5.6.1 | Backend собирается и отвечает на health-check |
| 2026-11-17 | Windows | Frontend Developer | Docker 29.9.2 / Compose 5.6.1, Node.js 22.22.2 | `npm run lint` — 0 ошибок; `npm run test:run` — 7/7 тестов; `npm run build` — успешно; demo-flow 409 проверен в браузере |
| 2026-12-11 | Windows | Инженер-ассистент | Docker 29.9.2 / Compose 5.6.1, Java 21, Node.js 22.22.2 | `docker compose config --quiet` — успешно; `docker compose run --build --rm -T tests` — 27/27 тестов, код завершения 0; `docker compose up --build app` — health `UP`, сценарии US-1---US-4 проверены через API; frontend — 7/7 тестов, lint 0 ошибок, `npm run build` успешно |

## Статус требований

| ID | Формулировка | Приоритет | Состояние |
|---|---|---|---|
| FR-1 | Регистрация, вход и JWT для ролей `EMPLOYEE` и `ADMIN` | Обязательно | Выполнено (ЛР №5): `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `401` без токена, `403` при нехватке роли |
| FR-2 | Поиск доступных комнат без пересечений | Обязательно | Выполнено (ЛР №6): `GET /api/v1/rooms` с фильтрами `capacity`, `equipment`, `from`, `to`; архивные комнаты скрыты, занятые на интервал — исключены |
| FR-3 | Создание брони на выбранный слот | Обязательно | Выполнено (ЛР №4): `POST /api/v1/bookings`, `201` и `409` |
| FR-4 | Отмена собственной брони | Обязательно | Выполнено (ЛР №6): `PATCH /api/v1/bookings/{id}/cancel`, `403` для чужой брони, `409` для начавшейся |
| FR-5 | Каталог комнат и фильтры по вместимости, оборудованию и доступности | Обязательно | UI реализован (ЛР №3–4), данные из `GET /api/v1/rooms` |
| FR-6 | Мои активные брони и история бронирований | Обязательно | Выполнено (ЛР №6): `GET /api/v1/bookings/me` с параметром `scope=active` или `scope=history` |
| FR-7 | Административное управление комнатами | Обязательно | UI реализован |
| FR-8 | Отзывы после подтверждённой завершённой брони | Обязательно | UI реализован |

Нефункциональные требования NFR-1---NFR-5 зафиксированы в
[docs/01-requirements.md](docs/01-requirements.md).

## Структура проекта

```text
backend/                    Spring Boot REST API и backend-тесты
frontend/                   React SPA
  src/api/                  Axios-экземпляр и модули API
  src/auth/                 контекст входа, JWT и защищённые маршруты
  src/components/           переиспользуемые компоненты и формы
  src/pages/                страницы каталога, броней и администрирования
  src/test/                 настройка Vitest и обёртка для тестов
  mock/                     демонстрационный mock API для Vite
docs/                       требования, контракты, UI-flow и диаграммы
  diagrams/                 Mermaid-исходники и PNG-экспорт
.github/workflows/          backend-ci.yml и frontend-ci.yml
docker-compose.yaml         app, web и tests (контейнерный выпуск ЛР №6)
```

## Документация

- [Паспорт проекта](docs/00-project.md)
- [Требования и пользовательские сценарии](docs/01-requirements.md)
- [Разбор запроса на изменение CR-1](docs/02-validation.md)
- [Архитектура приложения](docs/03-architecture.md)
- [Протоколы проверки](docs/04-testing.md)
- [Развёртывание и демонстрация](docs/05-deployment.md)
- [Карта REST API](docs/api-contract.md)
- [Контракт интерфейса: аутентификация и создание брони](docs/interface-contract.md)
- [UI-flow: экраны, маршруты и состояния](docs/ui-flow.md)
- [Диаграммы](docs/diagrams/)

## Известные ограничения

- Backend реализует обязательные требования FR-1---FR-4 и список своих броней FR-6.
  Создание, редактирование и архивирование комнат администратором (FR-7) и отзывы
  (FR-8) описаны контрактом, но ещё не реализованы на сервере: эти экраны работают
  только с `VITE_MOCK_API=true`.
- Секрет подписи JWT по умолчанию (`local-development-secret-please-change-32`)
  предназначен только для локального запуска; в рабочем окружении его задают
  переменной `JWT_SECRET`.
- JWT хранится в `localStorage`; для production нужен более защищённый способ
  хранения (httpOnly-cookie или refresh-токен).
- Интерфейс запускается dev-сервером Vite; production-сборка (`npm run build`)
  проверяется в CI, но nginx-раздача в этом семестре не настроена.
- Состояние mock API хранится в памяти и сбрасывается при перезапуске контейнера.
- Демонстрационные данные создаются только в пустой базе; чтобы получить их заново,
  удалите том `app-data` командой `docker compose down -v`.

## Лицензия

Проект распространяется по лицензии MIT — см. [LICENSE](LICENSE).
