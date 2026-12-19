# Slot. — Қабылдауға жазылу жүйесі

[English](README.md) · **Қазақша** · [Русский](README.ru.md)

Сұлулық салонына арналған толыққанды (full-stack) онлайн-жазылу қосымшасы. **Java 21, Spring Boot 3, PostgreSQL және JWT** негізінде жасалған, ал бордо-алтын түстегі веб-интерфейсі таза HTML, CSS және JavaScript-пен жазылған. Бір қосымша REST API-ді де, сайтты да бірге қызмет етеді.

Жобаның өзегі — **жазылудың дұрыс бизнес-логикасы**: әр шебердің өз кестесі, үзілісі мен демалыс күндері бар, бір-бірімен қиылысатын уақыт аралықтары қабылданбайды, ал екі клиент бір уақытты ешқашан қатар брондай алмайды — тіпті бір миллисекундта басса да. Бұл кепілдікті транзакциялық құлыптау да, PostgreSQL шектеуі де қамтамасыз етеді және оны параллельді сұраныстарға арналған тест тексереді.

<p align="center">
  <img src="docs/screenshots/home.jpg" alt="Басты бет" width="49%">
  <img src="docs/screenshots/booking.jpg" alt="Жазылу қадамдары" width="49%">
</p>
<p align="center">
  <img src="docs/screenshots/intro-bow.jpg" alt="Ашылу анимациясы: таспа бантикке байланады" width="49%">
  <img src="docs/screenshots/sign-in.jpg" alt="Кіру беті" width="49%">
</p>

---

## Мазмұны
1. [Мүмкіндіктер](#мүмкіндіктер)
2. [Технологиялар](#технологиялар)
3. [Архитектура](#архитектура)
4. [Жоба құрылымы](#жоба-құрылымы)
5. [Дерекқор](#дерекқор)
6. [Қос брондаудан қорғау](#қос-брондаудан-қорғау)
7. [Іске қосу](#іске-қосу)
8. [Орта айнымалылары](#орта-айнымалылары)
9. [API](#api)
10. [Swagger UI](#swagger-ui)
11. [Тесттер](#тесттер)
12. [Маңызды шешімдер](#маңызды-шешімдер)

---

## Мүмкіндіктер

**Клиенттерге**
- JWT арқылы тіркелу және кіру; құпиясөздер тек BCrypt-хеш түрінде сақталады.
- 5 қадаммен жазылу: шебер → қызмет → күн (демалыс және толық бос емес күндерді көрсететін күнтізбе) → уақыт (күн шкаласындағы бос және бос емес слоттар) → `SL-7F3K9Q` сияқты бірегей бронь нөмірімен растау.
- Жеке кабинет: алдағы жазылулар, келу тарихы, бас тартылған жазылулар, профиль және құпиясөзді өзгерту.
- Жазылуды басқа бос уақытқа ауыстыру, бас тарту және әр жазылудың өзгерістер тарихын көру.

**Әкімшілерге** (`/admin.html`, тек ADMIN рөлі)
- Dashboard: пайдаланушылар, жазылулар, алдағы және бас тартылған жазылулар, өткен келулер, танымал қызметтер, шеберлердің алдағы 7 күндегі жүктемесі, соңғы брондар.
- Жазылуларды, шеберлерді, апталық кестені (жұмыс уақыты, үзіліс, демалыс), қызметтерді және пайдаланушыларды (рөл, бұғаттау) басқару.
- Серверлік іздеу, сүзгілер, баған бойынша сұрыптау және беттеу.

**Интерфейс**
- Каллиграфиялық тақырыптары бар бордо-алтын түсті талғампаз дизайн және ашылу анимациясы: таспа бантикке байланады.
- Мобильді мәзірі бар бейімделгіш макет, skeleton-жүктеу, toast-хабарламалар, бос күйлер, қауіпті әрекеттерді растау, формаларды тексеру және жазылу батырмасын қайта басудан қорғау.

## Технологиялар

| Деңгей | Технологиялар |
|---|---|
| Тіл / жинақтау | Java 21, Maven (Maven Wrapper қосылған) |
| Backend | Spring Boot 3.5, Spring Web, Spring Data JPA (Hibernate 6), Spring Security, Bean Validation |
| Аутентификация | JWT (jjwt 0.12), BCrypt |
| Дерекқор | PostgreSQL 13+, Flyway миграциялары, `btree_gist` кеңейтімі |
| API құжаттамасы | springdoc-openapi (Swagger UI) |
| Frontend | HTML5, CSS3, JavaScript (ES-модульдер); Cormorant Garamond, Pinyon Script, Inter қаріптері |
| Тесттер | JUnit 5, Mockito, AssertJ, Spring Boot Test, MockMvc |

## Архитектура

Классикалық үш деңгейлі монолит:

```
Браузер (беттер + JS)  ── HTTP + JSON + JWT ──►  Controller   сұранысты тексереді (@Valid), сервисті шақырады
                                                    │
                                                    ▼
                                                 Service      бизнес-ережелер, @Transactional, қол жеткізу құқығы
                                                    │
                                                    ▼
                                                 Repository   Spring Data JPA → SQL
                                                    │
                                                    ▼
                                                PostgreSQL    Flyway-схема, EXCLUDE шектеуі
```

Барлық деңгейлерге ортақ бөліктер:
- **security** — `JwtAuthenticationFilter` токенді контроллерге дейін тексеріп, пайдаланушыны `SecurityContext`-ке қояды.
- **dto** — API қабылдайтын және қайтаратын деректер. Entity сервистен сыртқа шықпайды, сондықтан құпиясөз хеші жауапқа ешқашан түспейді.
- **exception** — `GlobalExceptionHandler` қателерді бірыңғай JSON форматына айналдырады (400/401/403/404/409/500).
- **config** — қауіпсіздік, Swagger, салонның уақыт белдеуіндегі `Clock`, алғашқы әкімшіні құру.

## Жоба құрылымы

```
src/main/java/com/appointment/booking/
├── config/       SecurityConfig, OpenApiConfig, TimeConfig, AdminInitializer, *Properties
├── controller/   Auth, User, Service, Master, Appointment, Admin, Public контроллерлері
├── service/      AppointmentService (негізгі логика), AvailabilityService, ScheduleCalculator,
│                 MasterService, ServiceItemService, UserService, AuthService, StatsService
├── repository/   Spring Data JPA репозиторийлері
├── entity/       User, Master, MasterSchedule, ServiceItem, Appointment, AppointmentHistory + enum-дар
├── dto/          сұраныс / жауап record-тары
├── security/     JwtService, JwtAuthenticationFilter, AppUserDetails(Service)
└── exception/    ApiException иерархиясы, GlobalExceptionHandler

src/main/resources/
├── application.properties
├── db/migration/ V1__init_schema.sql, V2__initial_catalog.sql, V3__english_catalog.sql
└── static/       index, booking, login, account, admin беттері + css/ + js/

src/test/java/com/appointment/booking/
├── service/      ScheduleCalculatorTest, AppointmentServiceTest, AuthServiceTest   (unit, Mockito)
└── integration/  AppointmentFlowIT                                                 (PostgreSQL + MockMvc)
```

## Дерекқор

Схеманы нұсқаланған SQL-файлдардан **Flyway** жасайды. Hibernate `ddl-auto=validate` режимінде жұмыс істейді: ол тек entity-лердің кестелерге сәйкестігін тексереді және дерекқорды ешқашан өзгертпейді, сондықтан деректер жоғалмайды. Схемадағы кез келген өзгеріс — жаңа `V4__...sql` файлы.

```mermaid
erDiagram
    USERS ||--o{ APPOINTMENTS : "жазылады"
    MASTERS ||--o{ APPOINTMENTS : "қабылдайды"
    SERVICES ||--o{ APPOINTMENTS : "қызмет бойынша"
    MASTERS ||--o{ MASTER_SCHEDULES : "кесте бойынша"
    MASTERS }o--o{ SERVICES : "master_services"
    APPOINTMENTS ||--o{ APPOINTMENT_HISTORY : "тарих"
    USERS ||--o{ APPOINTMENT_HISTORY : "өзгерткен"

    USERS {
        bigint id PK
        varchar username UK
        varchar email UK
        varchar password "BCrypt-хеш"
        varchar role "USER | ADMIN"
        boolean enabled
    }
    MASTERS {
        bigint id PK
        varchar name
        varchar specialization
        numeric rating
        boolean active
    }
    SERVICES {
        bigint id PK
        varchar name
        varchar category
        int duration_minutes
        numeric price "BigDecimal"
        boolean active "жұмсақ өшіру"
    }
    MASTER_SCHEDULES {
        bigint id PK
        bigint master_id FK
        varchar day_of_week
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
        numeric price "жазылу кезіндегі баға"
        varchar status "CONFIRMED | CANCELLED"
    }
    APPOINTMENT_HISTORY {
        bigint id PK
        bigint appointment_id FK
        varchar action "CREATED | RESCHEDULED | CANCELLED"
        timestamp old_start
        timestamp new_start
        bigint changed_by FK
    }
```

Демалыс күндерге бөлек кесте жоқ: **егер апта күні үшін `master_schedules` кестесінде жол болмаса, шебер ол күні демалады.**

## Қос брондаудан қорғау

Екі уақыт аралығы `[s1, e1)` және `[s2, e2)` келесі жағдайда қиылысады:

```
s1 < e2  ЖӘНЕ  e1 > s2
```

Егер 10:00–11:00 брондалған болса, 10:30–11:30 сұранысы қиылысады және 409 қатесімен қабылданбайды, ал 11:00–12:00 тек шекарада түйіседі, сондықтан қабылданады.

Тек Java-дағы тексеріс жеткіліксіз: бір сәтте келген екі сұраныс екеуі де «бос» деп көріп, екеуі де жол қосып жіберуі мүмкін (race condition). Сондықтан қорғаныс үш деңгейлі, бәрі `AppointmentService` ішінде:

| Деңгей | Не істейді | Не үшін |
|---|---|---|
| 1. Сервистегі тексеріс | `existsOverlapping(...)` | Клиентке түсінікті 409 хабарламасы |
| 2. Пессимистік құлыптау | `@Transactional` ішінде шебер жолына `SELECT ... FOR UPDATE` | Бір шеберге жазылулар қатаң кезекпен орындалады: екіншісі біріншісінің COMMIT-ін күтеді және оның жазбасын көреді |
| 3. PostgreSQL шектеуі | `EXCLUDE USING gist (master_id WITH =, tsrange(start_time, end_time, '[)') WITH &&) WHERE (status = 'CONFIRMED')` | Соңғы қорғаныс сызығы: сервисті айналып өтіп жазса да, қиылысатын расталған жазылулар болмайды |

Бас тартылған жазылуларға шектеу қолданылмайды, сондықтан бас тартқаннан кейін уақыт қайта босайды. `concurrentBookingOfTheSameSlot` интеграциялық тесті бір слотқа 8 жазылуды қатар жібереді және тек біреуінің ғана сәтті өтетінін тексереді.

## Іске қосу

### Талаптар
- **JDK 21**
- **PostgreSQL 13+**
- Maven орнатудың **қажеті жоқ**: жобада Maven Wrapper бар (`mvnw` / `mvnw.cmd`).

### 1. Дерекқорларды жасау
```sql
CREATE DATABASE appointment_db;
CREATE DATABASE appointment_db_test;   -- интеграциялық тесттерге
```
`btree_gist` кеңейтімін V1 миграциясы жасайды. Ол PostgreSQL құрамында бар «сенімді» кеңейтім, сондықтан дерекқор иесі оны өзі жасай алады.

### 2. Қосу

Windows (cmd):
```cmd
set "DB_PASSWORD=postgres_құпиясөзіңіз"
set "ADMIN_PASSWORD=әкімші_құпиясөзі"
mvnw.cmd spring-boot:run
```

macOS / Linux:
```bash
export DB_PASSWORD=postgres_құпиясөзіңіз ADMIN_PASSWORD=әкімші_құпиясөзі
./mvnw spring-boot:run
```

Содан кейін ашыңыз:
- сайт — http://localhost:8080
- Swagger UI — http://localhost:8080/swagger-ui.html
- әкімші панелі — http://localhost:8080/admin.html (логин `admin`, құпиясөз `ADMIN_PASSWORD`-тан)

Егер `ADMIN_PASSWORD` берілмесе, әкімші **алғашқы** іске қосуда кездейсоқ құпиясөзбен жасалады, ол логқа бір рет шығады.

V2–V3 миграциялары бастапқы каталогты қосады: 7 қызмет және кестелері әртүрлі 4 шебер. Бұлар әкімші панелінде өзгертуге болатын қарапайым жазбалар. Сайттың төменгі бөлігіндегі салон байланыстары `static/js/core.js` файлында (`SITE` объектісі) көрсетіледі.

## Орта айнымалылары

| Айнымалы | Әдепкі мән | Мақсаты |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/appointment_db` | Дерекқор мекенжайы |
| `DB_USERNAME` / `DB_PASSWORD` | `postgres` / `postgres` | Дерекқорға кіру деректері |
| `JWT_SECRET` | әзірлеуге арналған мән | JWT қолтаңбасының құпиясы (≥ 32 таңба). **Өз компьютеріңізден тыс жерде міндетті түрде өзгертіңіз** |
| `JWT_EXPIRATION_MINUTES` | `1440` | Токеннің жарамдылық мерзімі |
| `ADMIN_USERNAME` / `ADMIN_EMAIL` / `ADMIN_PASSWORD` | `admin` / `admin@slot.local` / кездейсоқ | Алғашқы әкімші |
| `APP_TIMEZONE` | `Asia/Tashkent` | Салонның уақыт белдеуі: «қазір», «өткен уақыт» және жұмыс сағаттары соған қарай есептеледі |
| `PORT` | `8080` | Сервер порты |
| `TEST_DB_URL` / `TEST_DB_USERNAME` / `TEST_DB_PASSWORD` | `.../appointment_db_test` | Интеграциялық тесттерге арналған дерекқор |

## API

| Әдіс | URL | Қол жеткізу | Сипаттама |
|---|---|---|---|
| POST | `/api/auth/register` | барлығы | Тіркелу (USER рөлі), JWT қайтарады |
| POST | `/api/auth/login` | барлығы | Логин немесе email арқылы кіру |
| GET / PUT | `/api/users/me` | USER | Профиль / жеке деректерді өзгерту |
| PUT | `/api/users/me/password` | USER | Құпиясөзді өзгерту |
| GET | `/api/services`, `/api/services/{id}`, `/api/services/categories` | барлығы | Қызметтер каталогы |
| POST / PUT / DELETE | `/api/services`, `/api/services/{id}` | ADMIN | Жасау / өзгерту / жұмсақ өшіру |
| GET | `/api/masters?serviceId=` | барлығы | Белсенді шеберлер |
| GET | `/api/masters/{id}/calendar?serviceId=&from=&days=` | барлығы | Күндер бойынша бос уақыт |
| GET | `/api/appointments/available?masterId=&serviceId=&date=` | барлығы | Күн слоттары (бос және бос емес) |
| POST | `/api/appointments` | USER | Жазылу жасау |
| GET | `/api/appointments/my?scope=all\|upcoming\|history\|cancelled` | USER | Менің жазылуларым |
| GET | `/api/appointments/{id}`, `/{id}/history` | иесі / ADMIN | Жазылу және оның тарихы |
| PATCH | `/api/appointments/{id}/reschedule` | иесі | Ауыстыру |
| PATCH | `/api/appointments/{id}/cancel` | иесі | Бас тарту |
| GET | `/api/public/stats` | барлығы | Басты беттегі көрсеткіштер |
| GET | `/api/admin/dashboard` | ADMIN | Жиынтық |
| GET / PATCH | `/api/admin/users`, `/{id}/role`, `/{id}/enabled` | ADMIN | Пайдаланушылар |
| GET / POST / PUT / PATCH | `/api/admin/masters`, `/{id}`, `/{id}/active` | ADMIN | Шеберлер |
| PUT | `/api/admin/masters/{id}/schedule` | ADMIN | Апталық кесте |
| GET / PATCH | `/api/admin/appointments`, `/{id}/cancel` | ADMIN | Барлық жазылулар, бас тарту |

Әкімші тізімдері `q` (іздеу), сүзгілер, `sort`, `dir` (`asc`/`desc`), `page` және `size` параметрлерін қабылдайды.

**Жауап кодтары:** `200` OK · `201` жасалды · `204` денесіз · `400` ереже немесе тексеріс қатесі · `401` токен жоқ немесе жарамсыз · `403` құқық жоқ / басқа біреудің жазылуы · `404` табылмады · `409` уақыт бос емес / бұрын бас тартылған / email бос емес · `500` күтпеген қате.

Қате форматы:
```json
{
  "timestamp": "2030-01-07T03:00:00Z",
  "status": 409,
  "error": "Conflict",
  "message": "This time is already booked. Please choose another slot.",
  "path": "/api/appointments",
  "fieldErrors": null
}
```

Сұраныс мысалдары:
```bash
# тіркелу
curl -X POST localhost:8080/api/auth/register -H "Content-Type: application/json" \
  -d '{"username":"aigerim","email":"aigerim@mail.kz","password":"secret123"}'

# бос слоттар
curl "localhost:8080/api/appointments/available?masterId=1&serviceId=1&date=2030-01-08"

# жазылу (TOKEN тіркелу/кіру жауабынан алынады)
curl -X POST localhost:8080/api/appointments -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"masterId":1,"serviceId":1,"date":"2030-01-08","startTime":"10:00"}'
```

## Swagger UI

http://localhost:8080/swagger-ui.html ашыңыз. Endpoint-тер топтарға бөлінген: **Authentication, Users, Masters, Services, Appointments, Administration, Public**.

Қорғалған әдістерді шақыру үшін:
1. `POST /api/auth/login` орындап, жауаптағы `token` мәнін көшіріңіз.
2. **Authorize** батырмасын басып, токенді (`Bearer` сөзінсіз) қойып, растаңыз.
3. Енді Swagger әр сұранысқа `Authorization: Bearer <token>` тақырыбын қосады.

## Тесттер

```bash
./mvnw test      # unit-тесттер (Mockito), дерекқор қажет емес
./mvnw verify    # + PostgreSQL-дегі интеграциялық тесттер (appointment_db_test қажет)
```

**43 тест, барлығы сәтті өтеді.**

| Тест | Не тексереді |
|---|---|
| `ScheduleCalculatorTest` | кесте бойынша слоттар, үзіліс, аралықтардың түйісуі мен қиылысуы, өткен слоттар, түн ортасына жақын аяқталатын ауысым |
| `AppointmentServiceTest` | жазылу; бос емес уақытқа, өткен уақытқа, жұмыс уақытынан тыс, үзіліс кезінде, демалыс күні жазылудан бас тарту; өзінің / басқаның жазылуынан бас тарту, қайта бас тарту; өзінің / басқаның жазылуын ауыстыру, бос емес уақытқа ауыстыру; дерекқор қатесі → 409 |
| `AuthServiceTest` | тіркелу (BCrypt, USER рөлі), қайталану → 409, кіру, бұрмаланған токен |
| `AppointmentFlowIT` | HTTP арқылы толық сценарий; 401/403 құқық ережелері; 8 параллель жазылу → тек 1-і сәтті; сервисті айналып өткендегі EXCLUDE шектеуі; күнтізбе |

Тесттерде «қазір» `Clock.fixed(...)` арқылы бекітілген (дүйсенбі 2030-01-07 08:00), сондықтан нәтиже нақты күнге тәуелді емес. Интеграциялық тесттер іске қосылар алдында тест дерекқорының схемасын Flyway арқылы қайта жасайды.

## Маңызды шешімдер

- **`Service` емес, `ServiceItem`** — әйтпесе класс атауы Spring-тің `@Service` аннотациясымен шатасар еді. Кесте бәрібір `services` деп аталады.
- **Ақшаға `BigDecimal`** — `double` дөңгелектеу қателерін береді. Баға әр жазылуға көшіріледі, сондықтан кейін прайс өзгерсе, бұрынғы жазылулар өзгермейді.
- **Жұмсақ өшіру** қызметтер мен шеберлер үшін (`active = false`) — ескі жазылулар мен тарих оларға сілтеме жасайды.
- **Flyway + `ddl-auto=validate`** — схема Git-те нұсқаланады, дерекқор «өздігінен» өзгермейді.
- **Салон уақыты** — уақыт белдеусіз `timestamp` ретінде сақталады, ал «қазір» `APP_TIMEZONE` белдеуіндегі `Clock` бинінен алынады. Сервер UTC-де жұмыс істесе де, кесте жылжымайды. Тесттерде сағат ауыстырылады.
- **Түн ортасынан бастап минуттар** `ScheduleCalculator`-да `LocalTime.plusMinutes()` орнына — `23:30 + 60 мин` `00:30`-ға айналып, «ауысым аяқталғанға дейін бітеді» тексерісін байқатпай бұзар еді.
- **Stateless JWT** — сервер сессия сақтамайды. Пайдаланушы әр сұраныста дерекқордан қайта жүктеледі, сондықтан аккаунтты бұғаттау ескі токенмен де бірден күшіне енеді.
- **Тіркелу әрқашан USER жасайды** — ешкім өзін ADMIN етіп тіркей алмайды. Алғашқы әкімші SQL-миграциямен емес, іске қосу кезінде орта айнымалыларынан жасалады, сондықтан репозиторийде ешқандай құпиясөз жоқ.
- **Сұрыптау өрістерінің ақ тізімі** — белгісіз өріс 500 қатесіне әкелмейді.
- **Lombok пен MapStruct жоқ** — бүкіл код ашық және оқуға оңай.
