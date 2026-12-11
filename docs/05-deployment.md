# Развёртывание и демонстрация

Документ описывает контейнерный выпуск ЛР №6: как собрать образы, прогнать
автотесты, запустить приложение, подготовить демонстрационные данные и остановить
сервисы. Все команды выполняются из корня репозитория, где лежит
[docker-compose.yaml](../docker-compose.yaml).

## 1. Требования

- Docker Desktop 4+ с запущенным Docker Engine и плагином Compose.
- Локальные Java, Maven и Node.js не нужны: сборка и тесты идут внутри образов.
- Свободные порты: `8080` для API, `5173` для интерфейса при полном стеке.

## 2. Файлы выпуска

| Файл | Назначение |
|---|---|
| `docker-compose.yaml` | Сервисы `app` (штатный запуск API) и `tests` (однократный прогон тестов) |
| `backend/Dockerfile` | Многостадийная сборка: `build` → `test` → `package` → runtime |
| `compose.yaml` | Полный стек с интерфейсом: `backend` + `frontend` |

Сервис `tests` собирается из стадии `package`, где `mvn verify` уже выполнен при
сборке образа: зависимости и плагины лежат в образе, поэтому повторный прогон
работает без обращения к Maven Central. Тесты используют профиль `test` и базу H2 в
памяти — файлы на диске не создаются.

## 3. Проверка файла и автотесты

```bash
docker compose config --quiet
docker compose run --build --rm -T tests
```

Признак успеха: в выводе есть строка `Tests run: 27, Failures: 0, Errors: 0` и
`BUILD SUCCESS`, команда завершается сама с кодом `0`. Если хоть один тест падает,
Maven возвращает ненулевой код, и контейнер завершается ошибкой — так же поступит
шаг GitHub Actions.

## 4. Штатный запуск приложения

```bash
docker compose up --build app
```

Признак успеха:

| Проверка | Адрес | Ожидание |
|---|---|---|
| Health | <http://localhost:8080/actuator/health> | `{"status":"UP"}` |
| Каталог комнат | `GET /api/v1/rooms` с JWT | Список из четырёх демонстрационных комнат |

Полный стек с интерфейсом (для показа сценариев в браузере):

```bash
VITE_MOCK_API=false docker compose up --build
```

Тогда стенд доступен на <http://localhost:5173>, а запросы проксируются в реальный
backend. Значение `VITE_MOCK_API=true` включает демонстрационный mock API и
оставляет на реальном сервере только аутентификацию.

## 5. Демонстрационные данные

Данные создаёт `backend/src/main/java/ru/coworking/booking/config/DemoDataInitializer.java`
при старте, если база пуста. Набор включается переменной `APP_DEMO_DATA_ENABLED`
(в `docker-compose.yaml` для сервиса `app` она равна `true`).

| Объект | Значения |
|---|---|
| Комнаты | «Альфа» (4, projector, whiteboard), «Бета» (6, projector), «Гамма» (10, whiteboard, video), «Дельта» (2, monitor) |
| Сотрудник | `employee@example.com` / `Secret123!` |
| Администратор | `admin@example.com` / `Secret123!` |
| Брони | «Альфа» завтра 10:00–12:00 (`CONFIRMED`), «Бета» завтра 14:00–15:00 (`PENDING`) |

Проверка сценария US-3 и конфликта `409`:

```bash
# вход
curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"employee@example.com","password":"Secret123!"}'

# создание брони на занятый интервал «Альфы» (10:00–12:00 завтра) вернёт 409
curl -s -X POST http://localhost:8080/api/v1/bookings \
  -H "Content-Type: application/json" -H "Authorization: Bearer <JWT>" \
  -d '{"roomId":1,"date":"<завтра>","timeFrom":"11:00:00+03:00","timeTo":"13:00:00+03:00"}'
```

## 6. Остановка и очистка

```bash
docker compose down            # остановить сервисы, данные H2 сохранятся в томе
docker compose down -v         # остановить и удалить том app-data с данными
```

Чтобы получить первоначальный набор демонстрационных данных, удалите том и
запустите приложение заново: инициализатор заполнит базу, только если она пуста.

## 7. Проверка на чистой копии

```bash
git clone https://github.com/HellsTomato/coworking-room-booking.git
cd coworking-room-booking
git switch --detach <SHA итогового коммита>
docker compose run --build --rm -T tests
docker compose up --build app
```

Оба режима проверяются на одном и том же коммите. Если пришлось исправить код или
инструкцию, исправление вносится через pull request, после чего оба запуска
повторяются на новом итоговом коммите.
