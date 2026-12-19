# Slot. — Appointment Booking

**English** · [Қазақша](README.kk.md) · [Русский](README.ru.md)

A full-stack appointment booking app for a beauty salon, built with **Java 21, Spring Boot 3, PostgreSQL and JWT**, with its own burgundy-and-gold web interface in plain HTML, CSS and JavaScript. One application serves both the REST API and the website.

The heart of the project is **correct booking logic**: every master has a personal schedule with breaks and days off, overlapping time ranges are rejected, and two clients can never book the same time — even when they click at the same millisecond. That last guarantee is enforced both by a transactional lock and by a PostgreSQL constraint, and it is covered by a concurrency test.

<p align="center">
  <img src="docs/screenshots/home.jpg" alt="Home page" width="49%">
  <img src="docs/screenshots/booking.jpg" alt="Booking flow" width="49%">
</p>
<p align="center">
  <img src="docs/screenshots/intro-bow.jpg" alt="Opening animation: a ribbon ties into a bow" width="49%">
  <img src="docs/screenshots/sign-in.jpg" alt="Sign-in page" width="49%">
</p>

---

## Contents
1. [Features](#features)
2. [Tech stack](#tech-stack)
3. [Architecture](#architecture)
4. [Project structure](#project-structure)
5. [Database](#database)
6. [How double booking is prevented](#how-double-booking-is-prevented)
7. [Getting started](#getting-started)
8. [Environment variables](#environment-variables)
9. [API](#api)
10. [Swagger UI](#swagger-ui)
11. [Tests](#tests)
12. [Design decisions](#design-decisions)

---

## Features

**Clients**
- Sign up and sign in with JWT; passwords are stored only as BCrypt hashes.
- Book in five steps: master → service → date (calendar that marks days off and fully booked days) → time (free and busy slots on a day timeline) → confirmation with a unique booking code such as `SL-7F3K9Q`.
- Personal account: upcoming appointments, visit history, cancelled appointments, profile and password change.
- Reschedule to another free slot, cancel, and see the full change history of each appointment.

**Administrators** (`/admin.html`, ADMIN role only)
- Dashboard: users, bookings, upcoming and cancelled appointments, completed visits, popular services, master workload for the next 7 days, latest bookings.
- Manage bookings, masters, weekly schedules (hours, break, days off), services and users (role, block/unblock).
- Server-side search, filters, column sorting and pagination.

**Interface**
- Elegant burgundy-and-gold design with calligraphic headings and an opening animation where a ribbon ties into a bow.
- Responsive layout with a mobile menu, skeleton loading, toast notifications, empty states, confirmation of destructive actions, form validation, and protection against double-clicking the booking button.

## Tech stack

| Layer | Technologies |
|---|---|
| Language / build | Java 21, Maven (Maven Wrapper included) |
| Backend | Spring Boot 3.5, Spring Web, Spring Data JPA (Hibernate 6), Spring Security, Bean Validation |
| Authentication | JWT (jjwt 0.12), BCrypt |
| Database | PostgreSQL 13+, Flyway migrations, `btree_gist` extension |
| API docs | springdoc-openapi (Swagger UI) |
| Frontend | HTML5, CSS3, JavaScript (ES modules); Cormorant Garamond, Pinyon Script and Inter fonts |
| Tests | JUnit 5, Mockito, AssertJ, Spring Boot Test, MockMvc |

## Architecture

A classic three-layer monolith:

```
Browser (static pages + JS)  ── HTTP + JSON + JWT ──►  Controller   validates input (@Valid), calls a service
                                                          │
                                                          ▼
                                                       Service      business rules, @Transactional, access checks
                                                          │
                                                          ▼
                                                       Repository   Spring Data JPA → SQL
                                                          │
                                                          ▼
                                                      PostgreSQL    Flyway schema, EXCLUDE constraint
```

Cross-cutting parts:
- **security** — `JwtAuthenticationFilter` validates the token before any controller runs and puts the user into the `SecurityContext`.
- **dto** — what the API accepts and returns. Entities never leave the service layer, so a password hash can never leak into a response.
- **exception** — `GlobalExceptionHandler` turns exceptions into one JSON error format (400/401/403/404/409/500).
- **config** — security, Swagger, a `Clock` in the salon's time zone, creation of the first administrator.

## Project structure

```
src/main/java/com/appointment/booking/
├── config/       SecurityConfig, OpenApiConfig, TimeConfig, AdminInitializer, *Properties
├── controller/   Auth, User, Service, Master, Appointment, Admin, Public controllers
├── service/      AppointmentService (core logic), AvailabilityService, ScheduleCalculator,
│                 MasterService, ServiceItemService, UserService, AuthService, StatsService
├── repository/   Spring Data JPA repositories
├── entity/       User, Master, MasterSchedule, ServiceItem, Appointment, AppointmentHistory + enums
├── dto/          request / response records
├── security/     JwtService, JwtAuthenticationFilter, AppUserDetails(Service)
└── exception/    ApiException hierarchy, GlobalExceptionHandler

src/main/resources/
├── application.properties
├── db/migration/ V1__init_schema.sql, V2__initial_catalog.sql, V3__english_catalog.sql
└── static/       index, booking, login, account, admin pages + css/ + js/

src/test/java/com/appointment/booking/
├── service/      ScheduleCalculatorTest, AppointmentServiceTest, AuthServiceTest   (unit, Mockito)
└── integration/  AppointmentFlowIT                                                 (PostgreSQL + MockMvc)
```

## Database

The schema is created by **Flyway** from versioned SQL files. Hibernate runs with `ddl-auto=validate`: it only checks that entities match the tables and never changes the database, so no data is lost. Any schema change is a new `V4__...sql` file.

```mermaid
erDiagram
    USERS ||--o{ APPOINTMENTS : books
    MASTERS ||--o{ APPOINTMENTS : serves
    SERVICES ||--o{ APPOINTMENTS : "booked for"
    MASTERS ||--o{ MASTER_SCHEDULES : "works by"
    MASTERS }o--o{ SERVICES : "master_services"
    APPOINTMENTS ||--o{ APPOINTMENT_HISTORY : "changes"
    USERS ||--o{ APPOINTMENT_HISTORY : "changed by"

    USERS {
        bigint id PK
        varchar username UK
        varchar email UK
        varchar password "BCrypt hash"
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
        boolean active "soft delete"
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
        numeric price "price at booking time"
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

There is no separate "days off" table: **if a weekday has no row in `master_schedules`, the master is off that day.**

## How double booking is prevented

Two time ranges `[s1, e1)` and `[s2, e2)` overlap when

```
s1 < e2  AND  e1 > s2
```

If 10:00–11:00 is booked, a request for 10:30–11:30 overlaps and is rejected with 409, while 11:00–12:00 only touches it and is accepted.

Checking in Java alone is not enough: two requests arriving at the same moment would both see "free" and both insert a row (a race condition). Protection therefore has three layers, all in `AppointmentService`:

| Layer | What it does | Why |
|---|---|---|
| 1. Service check | `existsOverlapping(...)` | A clear 409 message for the client |
| 2. Pessimistic lock | `SELECT ... FOR UPDATE` on the master's row inside `@Transactional` | Bookings for the same master run strictly one after another; the second waits for the first to commit and then sees its row |
| 3. PostgreSQL constraint | `EXCLUDE USING gist (master_id WITH =, tsrange(start_time, end_time, '[)') WITH &&) WHERE (status = 'CONFIRMED')` | The last line of defence: overlapping confirmed bookings cannot exist even if a row is inserted bypassing the service |

Cancelled appointments are not covered by the constraint, so cancelling frees the time again. The integration test `concurrentBookingOfTheSameSlot` fires 8 bookings for the same slot in parallel and checks that exactly one succeeds.

## Getting started

### Requirements
- **JDK 21**
- **PostgreSQL 13+**
- Maven is **not** required: the project includes the Maven Wrapper (`mvnw` / `mvnw.cmd`).

### 1. Create the databases
```sql
CREATE DATABASE appointment_db;
CREATE DATABASE appointment_db_test;   -- for integration tests
```
Migration V1 creates the `btree_gist` extension. It ships with PostgreSQL and is a trusted extension, so the database owner can create it.

### 2. Run

Windows (cmd):
```cmd
set "DB_PASSWORD=your_postgres_password"
set "ADMIN_PASSWORD=choose_an_admin_password"
mvnw.cmd spring-boot:run
```

macOS / Linux:
```bash
export DB_PASSWORD=your_postgres_password ADMIN_PASSWORD=choose_an_admin_password
./mvnw spring-boot:run
```

Then open:
- website — http://localhost:8080
- Swagger UI — http://localhost:8080/swagger-ui.html
- admin panel — http://localhost:8080/admin.html (user `admin`, password from `ADMIN_PASSWORD`)

If `ADMIN_PASSWORD` is not set, the administrator is created on the **first** start with a random password that is printed once in the log.

Migrations V2–V3 add a starter catalog of 7 services and 4 masters with different schedules. They are ordinary rows that can be edited in the admin panel. Salon contacts in the footer are set in `static/js/core.js` (the `SITE` object).

## Environment variables

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/appointment_db` | Database URL |
| `DB_USERNAME` / `DB_PASSWORD` | `postgres` / `postgres` | Database credentials |
| `JWT_SECRET` | development value | JWT signing secret (≥ 32 characters). **Always change it outside your own machine** |
| `JWT_EXPIRATION_MINUTES` | `1440` | Token lifetime |
| `ADMIN_USERNAME` / `ADMIN_EMAIL` / `ADMIN_PASSWORD` | `admin` / `admin@slot.local` / random | First administrator |
| `APP_TIMEZONE` | `Asia/Tashkent` | Salon time zone: "now", "past" and working hours are calculated in it |
| `PORT` | `8080` | Server port |
| `TEST_DB_URL` / `TEST_DB_USERNAME` / `TEST_DB_PASSWORD` | `.../appointment_db_test` | Database for integration tests |

## API

| Method | URL | Access | Description |
|---|---|---|---|
| POST | `/api/auth/register` | public | Register (USER role), returns a JWT |
| POST | `/api/auth/login` | public | Sign in with username or email |
| GET / PUT | `/api/users/me` | USER | Profile / update personal details |
| PUT | `/api/users/me/password` | USER | Change password |
| GET | `/api/services`, `/api/services/{id}`, `/api/services/categories` | public | Service catalog |
| POST / PUT / DELETE | `/api/services`, `/api/services/{id}` | ADMIN | Create / update / soft-delete |
| GET | `/api/masters?serviceId=` | public | Active masters |
| GET | `/api/masters/{id}/calendar?serviceId=&from=&days=` | public | Availability per day |
| GET | `/api/appointments/available?masterId=&serviceId=&date=` | public | Day slots (free and busy) |
| POST | `/api/appointments` | USER | Create a booking |
| GET | `/api/appointments/my?scope=all\|upcoming\|history\|cancelled` | USER | My appointments |
| GET | `/api/appointments/{id}`, `/{id}/history` | owner / ADMIN | Appointment and its history |
| PATCH | `/api/appointments/{id}/reschedule` | owner | Reschedule |
| PATCH | `/api/appointments/{id}/cancel` | owner | Cancel |
| GET | `/api/public/stats` | public | Figures for the home page |
| GET | `/api/admin/dashboard` | ADMIN | Summary |
| GET / PATCH | `/api/admin/users`, `/{id}/role`, `/{id}/enabled` | ADMIN | Users |
| GET / POST / PUT / PATCH | `/api/admin/masters`, `/{id}`, `/{id}/active` | ADMIN | Masters |
| PUT | `/api/admin/masters/{id}/schedule` | ADMIN | Weekly schedule |
| GET / PATCH | `/api/admin/appointments`, `/{id}/cancel` | ADMIN | All bookings, cancel |

Admin lists accept `q` (search), filters, `sort`, `dir` (`asc`/`desc`), `page` and `size`.

**Status codes:** `200` OK · `201` created · `204` no content · `400` rule or validation error · `401` missing/invalid token · `403` not allowed / someone else's booking · `404` not found · `409` time taken / already cancelled / email in use · `500` unexpected error.

Error format:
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

Example requests:
```bash
# register
curl -X POST localhost:8080/api/auth/register -H "Content-Type: application/json" \
  -d '{"username":"aigerim","email":"aigerim@mail.kz","password":"secret123"}'

# free slots
curl "localhost:8080/api/appointments/available?masterId=1&serviceId=1&date=2030-01-08"

# book (TOKEN comes from register/login)
curl -X POST localhost:8080/api/appointments -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"masterId":1,"serviceId":1,"date":"2030-01-08","startTime":"10:00"}'
```

## Swagger UI

Open http://localhost:8080/swagger-ui.html. Endpoints are grouped into **Authentication, Users, Masters, Services, Appointments, Administration, Public**.

To call protected endpoints:
1. Run `POST /api/auth/login` and copy the `token` from the response.
2. Click **Authorize**, paste the token (without the word `Bearer`) and confirm.
3. Swagger now sends `Authorization: Bearer <token>` with every request.

## Tests

```bash
./mvnw test      # unit tests (Mockito), no database needed
./mvnw verify    # + integration tests on PostgreSQL (needs appointment_db_test)
```

**43 tests, all passing.**

| Test | What it covers |
|---|---|
| `ScheduleCalculatorTest` | slots from a schedule, breaks, touching vs. overlapping ranges, past slots, shifts ending near midnight |
| `AppointmentServiceTest` | booking; rejection for taken time, the past, outside working hours, during a break, on a day off; cancelling own / someone else's / twice; rescheduling own / someone else's / to a taken time; database error → 409 |
| `AuthServiceTest` | registration (BCrypt, USER role), duplicates → 409, sign-in, tampered token |
| `AppointmentFlowIT` | full HTTP flow; 401/403 access rules; 8 parallel bookings → exactly 1 succeeds; EXCLUDE constraint bypassing the service; calendar |

"Now" is fixed in tests with `Clock.fixed(...)` (Monday 2030-01-07 08:00), so results never depend on the real date. Integration tests recreate the test database schema with Flyway before running.

## Design decisions

- **`ServiceItem`, not `Service`** — the class name would clash with Spring's `@Service` annotation. The table is still called `services`.
- **`BigDecimal` for money** — `double` produces rounding errors. The price is copied into each booking, so later price changes do not alter past bookings.
- **Soft delete** for services and masters (`active = false`) — old bookings and history still reference them.
- **Flyway + `ddl-auto=validate`** — the schema is versioned in Git and the database never changes "magically".
- **Salon time** — times are stored as `timestamp` without a zone, and "now" comes from a `Clock` bean in `APP_TIMEZONE`, so the server can run in UTC without shifting schedules. Tests replace the clock.
- **Minutes since midnight** in `ScheduleCalculator` instead of `LocalTime.plusMinutes()` — `23:30 + 60 min` would wrap to `00:30` and silently break the "ends before the shift ends" check.
- **Stateless JWT** — the server keeps no sessions. The user is reloaded from the database on every request, so blocking an account takes effect immediately, even with an old token.
- **Registration always creates a USER** — nobody can sign themselves up as ADMIN. The first administrator is created at startup from environment variables, not by a SQL migration, so no password ends up in the repository.
- **Whitelisted sort fields** — an unknown sort field never causes a 500 error.
- **No Lombok or MapStruct** — all code is explicit and easy to read.
