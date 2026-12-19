-- =====================================================================
-- V1: начальная схема СЛОТ.
-- Flyway выполняет каждый файл ровно один раз и записывает это
-- в таблицу flyway_schema_history. Уже применённые файлы НЕ меняют:
-- любое изменение схемы = новый файл V2__..., V3__...
-- =====================================================================

-- btree_gist нужен для EXCLUDE-ограничения ниже (сравнение master_id через "=" внутри GiST-индекса).
-- Это "доверенное" расширение: владелец базы может создать его без прав суперпользователя (PostgreSQL 13+).
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE users (
    id          BIGSERIAL PRIMARY KEY,
    username    VARCHAR(50)  NOT NULL UNIQUE,
    email       VARCHAR(120) NOT NULL UNIQUE,
    password    VARCHAR(100) NOT NULL,          -- BCrypt-хеш, не сам пароль
    full_name   VARCHAR(120),
    phone       VARCHAR(30),
    role        VARCHAR(20)  NOT NULL CHECK (role IN ('USER', 'ADMIN')),
    enabled     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMP    NOT NULL DEFAULT now()
);

CREATE TABLE services (
    id                BIGSERIAL PRIMARY KEY,
    name              VARCHAR(100)  NOT NULL,
    description       VARCHAR(1000),
    category          VARCHAR(60)   NOT NULL,
    duration_minutes  INTEGER       NOT NULL CHECK (duration_minutes BETWEEN 15 AND 480),
    price             NUMERIC(12, 2) NOT NULL CHECK (price >= 0),   -- BigDecimal в Java
    active            BOOLEAN       NOT NULL DEFAULT TRUE
);

CREATE TABLE masters (
    id              BIGSERIAL PRIMARY KEY,
    name            VARCHAR(100)  NOT NULL,
    photo_url       VARCHAR(500),
    specialization  VARCHAR(120)  NOT NULL,
    description     VARCHAR(1000),
    rating          NUMERIC(2, 1) NOT NULL DEFAULT 5.0 CHECK (rating BETWEEN 0 AND 5),
    active          BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP     NOT NULL DEFAULT now()
);

-- Связь многие-ко-многим: какие услуги выполняет мастер
CREATE TABLE master_services (
    master_id   BIGINT NOT NULL REFERENCES masters (id) ON DELETE CASCADE,
    service_id  BIGINT NOT NULL REFERENCES services (id) ON DELETE CASCADE,
    PRIMARY KEY (master_id, service_id)
);

-- Недельное расписание мастера. Нет строки для дня недели = выходной.
CREATE TABLE master_schedules (
    id           BIGSERIAL PRIMARY KEY,
    master_id    BIGINT      NOT NULL REFERENCES masters (id) ON DELETE CASCADE,
    day_of_week  VARCHAR(10) NOT NULL CHECK (day_of_week IN
                 ('MONDAY','TUESDAY','WEDNESDAY','THURSDAY','FRIDAY','SATURDAY','SUNDAY')),
    work_start   TIME        NOT NULL,
    work_end     TIME        NOT NULL,
    break_start  TIME,
    break_end    TIME,
    CONSTRAINT uq_master_day UNIQUE (master_id, day_of_week),
    CONSTRAINT chk_work_range CHECK (work_start < work_end),
    CONSTRAINT chk_break_range CHECK (
        (break_start IS NULL AND break_end IS NULL) OR
        (break_start IS NOT NULL AND break_end IS NOT NULL
         AND break_start < break_end AND break_start >= work_start AND break_end <= work_end))
);

CREATE TABLE appointments (
    id            BIGSERIAL PRIMARY KEY,
    booking_code  VARCHAR(16) NOT NULL UNIQUE,
    user_id       BIGINT      NOT NULL REFERENCES users (id),
    master_id     BIGINT      NOT NULL REFERENCES masters (id),
    service_id    BIGINT      NOT NULL REFERENCES services (id),
    start_time    TIMESTAMP   NOT NULL,   -- локальное время салона (app.timezone)
    end_time      TIMESTAMP   NOT NULL,
    price         NUMERIC(12, 2) NOT NULL, -- цена фиксируется в момент записи
    status        VARCHAR(20) NOT NULL CHECK (status IN ('CONFIRMED', 'CANCELLED')),
    created_at    TIMESTAMP   NOT NULL DEFAULT now(),
    updated_at    TIMESTAMP   NOT NULL DEFAULT now(),
    CONSTRAINT chk_appointment_range CHECK (start_time < end_time),

    -- ГЛАВНАЯ ЗАЩИТА ОТ ДВОЙНОГО БРОНИРОВАНИЯ НА УРОВНЕ БАЗЫ.
    -- Для одного мастера (master_id WITH =) не может быть двух ПОДТВЕРЖДЁННЫХ записей,
    -- чьи интервалы [start, end) пересекаются (tsrange ... WITH &&).
    -- '[)' = начало включено, конец нет: 10:00-11:00 и 11:00-12:00 НЕ пересекаются.
    -- Даже если два запроса одновременно пройдут проверку в Java, второй INSERT
    -- PostgreSQL отклонит с ошибкой 23P01 (exclusion_violation) -> мы вернём 409.
    CONSTRAINT no_overlapping_confirmed_appointments
        EXCLUDE USING gist (master_id WITH =, tsrange(start_time, end_time, '[)') WITH &&)
        WHERE (status = 'CONFIRMED')
);

CREATE INDEX idx_appointments_user ON appointments (user_id, start_time);
CREATE INDEX idx_appointments_master_time ON appointments (master_id, start_time);
CREATE INDEX idx_appointments_status ON appointments (status);

-- История изменений записи: создание, перенос, отмена
CREATE TABLE appointment_history (
    id              BIGSERIAL PRIMARY KEY,
    appointment_id  BIGINT      NOT NULL REFERENCES appointments (id) ON DELETE CASCADE,
    action          VARCHAR(20) NOT NULL CHECK (action IN ('CREATED', 'RESCHEDULED', 'CANCELLED')),
    old_start       TIMESTAMP,
    old_end         TIMESTAMP,
    new_start       TIMESTAMP,
    new_end         TIMESTAMP,
    changed_by      BIGINT      REFERENCES users (id),
    comment         VARCHAR(255),
    changed_at      TIMESTAMP   NOT NULL DEFAULT now()
);

CREATE INDEX idx_history_appointment ON appointment_history (appointment_id, changed_at);
