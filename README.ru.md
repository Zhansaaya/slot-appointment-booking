# СЛОТ. — Appointment Booking (русская версия)

[English](README.md) · [Қазақша](README.kk.md) · **Русский**

> Сайт теперь полностью на английском, а бренд пишется как *Slot.*. Этот файл — подробные учебные заметки по проекту и вопросы для собеседования.

Full-stack приложение онлайн-записи к мастерам салона: **Java 21 + Spring Boot 3 + PostgreSQL + JWT** и собственный красно-белый интерфейс на HTML/CSS/JavaScript. Запускается одним приложением: Spring Boot отдаёт и REST API, и страницы сайта.

Главная задача проекта — **правильная бизнес-логика бронирования**: личное расписание каждого мастера, перерывы и выходные, проверка пересечения интервалов и защита от одновременного бронирования одного времени двумя клиентами (на уровне транзакционной блокировки **и** ограничения PostgreSQL).

---

## Содержание
1. [Возможности](#возможности)
2. [Технологии](#технологии)
3. [Архитектура](#архитектура)
4. [Структура папок](#структура-папок)
5. [База данных и ER-диаграмма](#база-данных)
6. [Защита от двойного бронирования](#защита-от-двойного-бронирования)
7. [Установка и запуск](#установка-и-запуск)
8. [Переменные окружения](#переменные-окружения)
9. [API endpoints](#api-endpoints)
10. [Swagger UI](#swagger-ui)
11. [Примеры запросов](#примеры-запросов)
12. [Тесты](#тесты)
13. [Важные решения](#важные-решения)
14. [Вопросы на собеседовании](#вопросы-на-собеседовании)

---

## Возможности

**Клиент**
- Регистрация и вход (JWT), пароль хранится только как BCrypt-хеш.
- Запись в 5 шагов: мастер → услуга → дата (календарь с выходными и занятыми днями) → время (свободные и занятые слоты, шкала рабочего дня) → подтверждение с уникальным номером брони `SL-XXXXXX`.
- Личный кабинет: предстоящие записи, история посещений, отменённые, профиль, смена пароля.
- Перенос записи на другое свободное время, отмена, история изменений каждой записи.

**Администратор** (`/admin.html`, только роль ADMIN)
- Dashboard: пользователи, записи, активные/отменённые, состоявшиеся визиты, популярные услуги, загруженность мастеров на 7 дней, последние бронирования.
- Управление записями, мастерами, недельным расписанием (часы, перерыв, выходные), услугами и пользователями (роль, блокировка).
- Поиск, фильтры, сортировка по колонкам и пагинация — на стороне сервера.

**Интерфейс**: адаптивная вёрстка и мобильное меню, skeleton-загрузка, toast-уведомления, empty states, подтверждение опасных действий, валидация форм, защита кнопки записи от повторного нажатия, плавные переходы между страницами.

## Технологии

| Слой | Технологии |
|---|---|
| Язык / сборка | Java 21, Maven |
| Backend | Spring Boot 3.5, Spring Web, Spring Data JPA (Hibernate 6), Spring Security, Bean Validation |
| Аутентификация | JWT (библиотека jjwt 0.12), BCrypt |
| База данных | PostgreSQL 13+, Flyway (миграции), расширение `btree_gist` |
| Документация API | springdoc-openapi (Swagger UI) |
| Frontend | HTML5, CSS3, JavaScript (ES-модули), шрифты Unbounded + Inter |
| Тесты | JUnit 5, Mockito, AssertJ, Spring Boot Test, MockMvc |

## Архитектура

Классическая трёхслойная архитектура монолита:

```
Браузер (static/*.html + js)  ──HTTP + JSON + JWT──►  Controller   (принимает запрос, @Valid, вызывает сервис)
                                                         │
                                                         ▼
                                                      Service      (бизнес-логика, @Transactional, права доступа)
                                                         │
                                                         ▼
                                                      Repository   (Spring Data JPA → SQL)
                                                         │
                                                         ▼
                                                     PostgreSQL    (Flyway-схема, EXCLUDE-ограничение)
```

Поперёк слоёв:
- **security** — `JwtAuthenticationFilter` проверяет токен до контроллера и кладёт пользователя в `SecurityContext`.
- **dto** — то, что принимает и отдаёт API. Entity наружу не уходят (иначе утёк бы хеш пароля).
- **exception** — `GlobalExceptionHandler` превращает исключения в единый JSON (`400/401/403/404/409/500`).
- **config** — Security, Swagger, часы (`Clock`) в часовом поясе салона, создание первого администратора.

## Структура папок

```
src/main/java/com/appointment/booking/
├── AppointmentBookingApplication.java
├── config/       SecurityConfig, OpenApiConfig, TimeConfig, AdminInitializer, *Properties
├── controller/   AuthController, UserController, ServiceController, MasterController,
│                 AppointmentController, AdminController, PublicController
├── service/      AppointmentService (главная логика), AvailabilityService, ScheduleCalculator,
│                 MasterService, ServiceItemService, UserService, AuthService, StatsService,
│                 BookingCodeGenerator, DtoMapper, PageRequests
├── repository/   UserRepository, MasterRepository, ServiceItemRepository,
│                 AppointmentRepository, AppointmentHistoryRepository
├── entity/       User, Master, MasterSchedule, ServiceItem, Appointment, AppointmentHistory,
│                 Role, AppointmentStatus, HistoryAction
├── dto/          *Request / *Response (Java records)
├── security/     JwtService, JwtAuthenticationFilter, AppUserDetails(Service), JsonSecurityHandlers
└── exception/    ApiException + NotFound/BadRequest/Forbidden/Conflict, GlobalExceptionHandler

src/main/resources/
├── application.properties
├── db/migration/ V1__init_schema.sql, V2__initial_catalog.sql
└── static/       index.html, booking.html, login.html, account.html, admin.html,
                  css/app.css, js/{core,picker,home,booking,account,admin,login}.js

src/test/java/com/appointment/booking/
├── service/      ScheduleCalculatorTest, AppointmentServiceTest, AuthServiceTest   (unit, Mockito)
└── integration/  AppointmentFlowIT                                                 (PostgreSQL + MockMvc)
```

## База данных

Схема создаётся **Flyway** из SQL-файлов `db/migration`. Hibernate работает в режиме `ddl-auto=validate`: он только сверяет классы с таблицами и ничего не меняет, поэтому данные не теряются. Любое изменение схемы — новый файл `V3__...sql`.

```mermaid
erDiagram
    USERS ||--o{ APPOINTMENTS : "делает"
    MASTERS ||--o{ APPOINTMENTS : "принимает"
    SERVICES ||--o{ APPOINTMENTS : "по услуге"
    MASTERS ||--o{ MASTER_SCHEDULES : "работает по"
    MASTERS }o--o{ SERVICES : "master_services"
    APPOINTMENTS ||--o{ APPOINTMENT_HISTORY : "история"
    USERS ||--o{ APPOINTMENT_HISTORY : "изменил"

    USERS {
        bigint id PK
        varchar username UK
        varchar email UK
        varchar password "BCrypt-хеш"
        varchar full_name
        varchar phone
        varchar role "USER | ADMIN"
        boolean enabled
        timestamp created_at
    }
    MASTERS {
        bigint id PK
        varchar name
        varchar photo_url
        varchar specialization
        varchar description
        numeric rating "0.0-5.0"
        boolean active
    }
    SERVICES {
        bigint id PK
        varchar name
        varchar category
        int duration_minutes
        numeric price "BigDecimal"
        boolean active "мягкое удаление"
    }
    MASTER_SCHEDULES {
        bigint id PK
        bigint master_id FK
        varchar day_of_week "UNIQUE с master_id"
        time work_start
        time work_end
        time break_start
        time break_end
    }
    APPOINTMENTS {
        bigint id PK
        varchar booking_code UK
        bigint user_id FK
        bigint master_id FK
        bigint service_id FK
        timestamp start_time
        timestamp end_time
        numeric price "цена на момент записи"
        varchar status "CONFIRMED | CANCELLED"
    }
    APPOINTMENT_HISTORY {
        bigint id PK
        bigint appointment_id FK
        varchar action "CREATED | RESCHEDULED | CANCELLED"
        timestamp old_start
        timestamp new_start
        bigint changed_by FK
        timestamp changed_at
    }
```

Отдельной таблицы выходных нет: **если для дня недели нет строки в `master_schedules` — у мастера выходной.**

## Защита от двойного бронирования

Пересечение двух интервалов `[s1, e1)` и `[s2, e2)`:

```
s1 < e2  И  e1 > s2
```

Пример из ТЗ: запись 10:00–11:00 уже есть, новая 10:30–11:30 → `10:30 < 11:00` и `11:30 > 10:00` → пересечение, 409. Запись 11:00–12:00 проходит: интервалы только касаются.

Проверки «в Java» недостаточно: два запроса в одну миллисекунду оба увидят «свободно» и оба сохранят запись (**race condition**). Поэтому защита трёхуровневая (`AppointmentService`):

| Уровень | Что делает | Зачем |
|---|---|---|
| 1. Проверка в сервисе | `existsOverlapping(...)` | Понятная ошибка 409 для клиента |
| 2. Пессимистическая блокировка | `SELECT ... FOR UPDATE` строки мастера (`@Lock(PESSIMISTIC_WRITE)`) внутри `@Transactional` | Бронирования к одному мастеру идут строго по очереди: второй запрос ждёт COMMIT первого и уже видит его запись |
| 3. Ограничение PostgreSQL | `EXCLUDE USING gist (master_id WITH =, tsrange(start_time, end_time, '[)') WITH &&) WHERE (status = 'CONFIRMED')` | Последний рубеж: пересекающихся подтверждённых записей не будет, даже если вставить их в обход сервиса |

Отменённые записи (`CANCELLED`) под ограничение не попадают, поэтому после отмены время снова свободно. Интеграционный тест `concurrentBookingOfTheSameSlot` запускает 8 потоков на одно время и проверяет, что успешна ровно одна запись.

## Установка и запуск

### 1. Требования
- **JDK 21** (`java -version`)
- **Maven 3.9+** (или встроенный Maven в IntelliJ IDEA)
- **PostgreSQL 13+**

### 2. База данных
```sql
CREATE DATABASE appointment_db;
-- для интеграционных тестов (mvn verify):
CREATE DATABASE appointment_db_test;
```
Расширение `btree_gist` создаст миграция V1 (`CREATE EXTENSION IF NOT EXISTS btree_gist`). Оно входит в стандартную поставку PostgreSQL и является «доверенным», поэтому владелец базы может его создать.

> Если раньше база запускалась с `ddl-auto=update` (Этап 1) и в ней уже есть таблицы, удалите и создайте `appointment_db` заново: теперь схемой управляет Flyway.

### 3. Запуск
```bash
# Linux / macOS
export DB_PASSWORD=ваш_пароль ADMIN_PASSWORD=придумайте_пароль JWT_SECRET=длинная-случайная-строка-не-короче-32-символов
mvn spring-boot:run
```
```powershell
# Windows PowerShell
$env:DB_PASSWORD="ваш_пароль"; $env:ADMIN_PASSWORD="придумайте_пароль"; $env:JWT_SECRET="длинная-случайная-строка-не-короче-32-символов"
mvn spring-boot:run
```
В IntelliJ IDEA: откройте `pom.xml` как проект, задайте переменные в *Run → Edit Configurations → Environment variables* и запустите `AppointmentBookingApplication`.

После запуска:
- сайт — http://localhost:8080
- Swagger UI — http://localhost:8080/swagger-ui.html
- админ-панель — http://localhost:8080/admin.html (логин `admin`, пароль из `ADMIN_PASSWORD`)

Если `ADMIN_PASSWORD` не задан, при **первом** запуске администратор создаётся со случайным паролем. Он выводится в лог одной строкой `Создан администратор 'admin' со случайным паролем: ...`.

Миграция V2 заполняет стартовый каталог: 7 услуг и 4 мастера с разными расписаниями. Это обычные записи в базе, их можно менять в админ-панели. Контакты в подвале сайта задаются в `static/js/core.js` (объект `SITE`).

## Переменные окружения

| Переменная | По умолчанию | Назначение |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/appointment_db` | Адрес базы |
| `DB_USERNAME` / `DB_PASSWORD` | `postgres` / `postgres` | Доступ к базе |
| `JWT_SECRET` | dev-значение | Секрет подписи JWT (≥ 32 символа). **Обязательно поменять вне локальной машины** |
| `JWT_EXPIRATION_MINUTES` | `1440` | Время жизни токена |
| `ADMIN_USERNAME` / `ADMIN_EMAIL` / `ADMIN_PASSWORD` | `admin` / `admin@slot.local` / случайный | Первый администратор |
| `APP_TIMEZONE` | `Asia/Tashkent` | Часовой пояс салона: «сейчас», «прошлое» и рабочие часы считаются в нём |
| `PORT` | `8080` | Порт сервера |
| `TEST_DB_URL` / `TEST_DB_USERNAME` / `TEST_DB_PASSWORD` | `.../appointment_db_test` | База для интеграционных тестов |

## API endpoints

| Метод | URL | Доступ | Описание |
|---|---|---|---|
| POST | `/api/auth/register` | все | Регистрация (роль USER), возвращает JWT |
| POST | `/api/auth/login` | все | Вход по логину или email |
| GET / PUT | `/api/users/me` | USER | Профиль / изменить личные данные |
| PUT | `/api/users/me/password` | USER | Сменить пароль |
| GET | `/api/services`, `/api/services/{id}`, `/api/services/categories` | все | Каталог услуг |
| POST / PUT / DELETE | `/api/services`, `/api/services/{id}` | ADMIN | Создать / изменить / мягко удалить |
| PATCH | `/api/services/{id}/active` | ADMIN | Включить / выключить |
| GET | `/api/masters?serviceId=` | все | Активные мастера |
| GET | `/api/masters/{id}` | все | Мастер с услугами и расписанием |
| GET | `/api/masters/{id}/calendar?serviceId=&from=&days=` | все | Доступность по дням |
| GET | `/api/appointments/available?masterId=&serviceId=&date=` | все | Слоты дня (свободные и занятые) |
| POST | `/api/appointments` | USER | Создать запись |
| GET | `/api/appointments/my?scope=all\|upcoming\|history\|cancelled` | USER | Мои записи |
| GET | `/api/appointments/{id}` | владелец / ADMIN | Запись |
| GET | `/api/appointments/{id}/history` | владелец / ADMIN | История изменений |
| PATCH | `/api/appointments/{id}/reschedule` | владелец | Перенос |
| PATCH | `/api/appointments/{id}/cancel` | владелец | Отмена |
| GET | `/api/public/stats` | все | Цифры для главной страницы |
| GET | `/api/admin/dashboard` | ADMIN | Сводка |
| GET / PATCH | `/api/admin/users`, `/{id}/role`, `/{id}/enabled` | ADMIN | Пользователи |
| GET / POST / PUT / PATCH | `/api/admin/masters`, `/{id}`, `/{id}/active` | ADMIN | Мастера |
| PUT | `/api/admin/masters/{id}/schedule` | ADMIN | Недельное расписание |
| GET | `/api/admin/services` | ADMIN | Все услуги с фильтрами |
| GET / PATCH | `/api/admin/appointments`, `/{id}/cancel` | ADMIN | Все записи, отмена |

Списки админки принимают `q` (поиск), фильтры, `sort`, `dir` (`asc`/`desc`), `page`, `size`.

**Коды ответов:** `200` OK · `201` создано · `204` без тела · `400` нарушено правило или валидация · `401` нет или неверный токен · `403` нет прав / чужая запись · `404` не найдено · `409` время занято / уже отменено / email занят · `500` непредвиденная ошибка.

Формат ошибки:
```json
{
  "timestamp": "2030-01-07T03:00:00Z",
  "status": 409,
  "error": "Conflict",
  "message": "Это время уже занято. Выберите другой слот.",
  "path": "/api/appointments",
  "fieldErrors": null
}
```

## Swagger UI

Откройте http://localhost:8080/swagger-ui.html. Endpoints сгруппированы: **Authentication, Users, Masters, Services, Appointments, Administration, Public**.

Как тестировать защищённые методы:
1. Выполните `POST /api/auth/login`, скопируйте `token` из ответа.
2. Нажмите **Authorize** вверху, вставьте токен (без слова `Bearer`) и нажмите *Authorize*.
3. Теперь Swagger добавляет `Authorization: Bearer <token>` к каждому запросу.

## Примеры запросов

```bash
# регистрация
curl -X POST localhost:8080/api/auth/register -H "Content-Type: application/json" \
  -d '{"username":"aigerim","email":"aigerim@mail.kz","password":"secret123"}'

# свободные слоты
curl "localhost:8080/api/appointments/available?masterId=1&serviceId=1&date=2030-01-08"

# запись (TOKEN — из ответа регистрации/входа)
curl -X POST localhost:8080/api/appointments -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"masterId":1,"serviceId":1,"date":"2030-01-08","startTime":"10:00"}'

# перенос
curl -X PATCH localhost:8080/api/appointments/1/reschedule -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" -d '{"date":"2030-01-09","startTime":"15:00"}'

# отмена
curl -X PATCH localhost:8080/api/appointments/1/cancel -H "Authorization: Bearer $TOKEN"
```

## Тесты

```bash
mvn test     # unit-тесты (Mockito), база не нужна
mvn verify   # + интеграционные тесты на PostgreSQL (нужна база appointment_db_test)
```

| Тест | Что проверяет |
|---|---|
| `ScheduleCalculatorTest` | слоты по расписанию, перерыв, касание и пересечение интервалов, прошлое, смена до полуночи |
| `AppointmentServiceTest` | создание; отказ при занятом времени, прошлом, вне смены, в перерыв, в выходной; отмена своей/чужой/повторная; перенос своего/чужого/на занятое время; ошибка базы → 409 |
| `AuthServiceTest` | регистрация (BCrypt, роль USER), дубликаты → 409, вход, подделанный токен |
| `AppointmentFlowIT` | полный сценарий через HTTP; права 401/403; 8 одновременных бронирований → ровно 1 успешное; EXCLUDE-ограничение в обход сервиса; календарь |

В тестах «сейчас» зафиксировано через `Clock.fixed(...)` (понедельник 2030-01-07 08:00), поэтому результат не зависит от реальной даты. Интеграционные тесты перед запуском пересоздают схему тестовой базы миграциями Flyway.

## Важные решения

- **`ServiceItem`, а не `Service`**: иначе класс конфликтовал бы с аннотацией Spring `@Service`. Таблица всё равно называется `services`.
- **`BigDecimal` для денег**: `double` даёт ошибки округления. Цена копируется в запись, поэтому изменение прайса не меняет старые записи.
- **Мягкое удаление** услуг и мастеров (`active = false`): на них ссылаются старые записи и история.
- **Flyway + `ddl-auto=validate`**: схема версионируется в Git, база не меняется «магически».
- **Время салона** хранится как `timestamp` без пояса, а «сейчас» берётся из бина `Clock` в поясе `APP_TIMEZONE`. Сервер может работать в UTC, а расписание не сдвинется. В тестах часы подменяются.
- **Минуты от полуночи** в `ScheduleCalculator` вместо `LocalTime.plusMinutes()`: `23:30 + 60 мин` дало бы `00:30`, и проверка «не позже конца смены» молча сломалась бы.
- **JWT stateless**: сервер не хранит сессии. При каждом запросе пользователь заново читается из базы, поэтому блокировка срабатывает сразу, даже со старым токеном.
- **Роль при регистрации всегда USER**: выбрать ADMIN нельзя. Первый администратор создаётся при старте из переменных окружения, а не SQL-миграцией (иначе пароль оказался бы в репозитории).
- **Сортировка из белого списка** (`PageRequests`): неизвестное поле не приводит к 500.
- **Без Lombok и MapStruct**: весь код виден явно, его проще объяснить.

## Вопросы на собеседовании

**Почему проверки в Java недостаточно для защиты от двойного бронирования?**
Между SELECT («свободно?») и INSERT другая транзакция может вставить свою запись. Нужна сериализация (`SELECT ... FOR UPDATE`) и/или ограничение в базе (EXCLUDE). Альтернативы: уровень изоляции `SERIALIZABLE` с повтором транзакции, advisory locks, уникальный индекс по `(master_id, start_time)` (защищает только от одинакового начала, а не от пересечения).

**Что делает `@Transactional`?**
Открывает транзакцию перед методом и делает COMMIT после него. При RuntimeException выполняется ROLLBACK. Работает через прокси, поэтому вызов `@Transactional`-метода из того же класса транзакцию не открывает.

**LAZY или EAGER?**
`@ManyToOne` по умолчанию EAGER, здесь явно задан LAZY. Связи загружаются по требованию, а в списках — через `@EntityGraph` или `default_batch_fetch_size`, чтобы не было проблемы N+1.

**Почему `open-in-view=false`?**
Чтобы соединение с базой не держалось весь HTTP-запрос, а все ленивые загрузки происходили в сервисе внутри транзакции.

**Как работает JWT?**
`header.payload.signature`. Подпись HMAC-SHA256 секретом сервера. Payload не зашифрован, поэтому в нём нет секретов. Сервер проверяет подпись и срок `exp`.

**Разница 401 и 403?**
401 — неизвестно, кто вы (нет или неверный токен). 403 — известно, кто вы, но прав не хватает.

**Практические задания для самостоятельной работы**
1. Добавьте поле `comment` в запись (миграция `V3`, Entity, DTO, форма в `booking.html`).
2. Запретите отмену позже чем за 2 часа до начала (правило в `AppointmentService.doCancel` + unit-тест).
3. Добавьте таблицу разовых выходных мастера (`master_days_off`) и учтите её в `AvailabilityService.scheduleFor`.
4. Добавьте endpoint `GET /api/admin/masters/{id}/appointments?date=` — записи мастера на день.
