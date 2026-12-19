-- =====================================================================
-- V2: стартовый каталог салона, чтобы приложение было пригодно к работе
-- сразу после установки. Это обычные записи в базе: администратор
-- редактирует, отключает или добавляет их через админ-панель.
-- Пользователи и записи здесь НЕ создаются.
-- =====================================================================

INSERT INTO services (name, description, category, duration_minutes, price) VALUES
('Женская стрижка',      'Консультация, мытьё, стрижка и укладка.',                 'Волосы',   60,  8000.00),
('Мужская стрижка',      'Стрижка машинкой и ножницами, укладка.',                  'Волосы',   45,  5000.00),
('Окрашивание',          'Окрашивание в один тон с уходом.',                        'Волосы',  120, 18000.00),
('Маникюр с покрытием',  'Аппаратный маникюр и покрытие гель-лаком.',               'Ногти',    90, 10000.00),
('Педикюр',              'Аппаратный педикюр без покрытия.',                        'Ногти',    60,  9000.00),
('Оформление бровей',    'Коррекция формы и окрашивание.',                          'Лицо',     30,  4000.00),
('Чистка лица',          'Комбинированная чистка и успокаивающая маска.',           'Лицо',     90, 15000.00);

INSERT INTO masters (name, specialization, description, rating) VALUES
('Айгерим Садыкова', 'Стилист-колорист', 'Сложные окрашивания и женские стрижки. Опыт 8 лет.', 4.9),
('Дана Кенжебаева',  'Мастер ногтевого сервиса', 'Аккуратный маникюр и педикюр, стерильность по стандарту.', 4.8),
('Ерлан Мусин',      'Барбер', 'Мужские стрижки и классические формы.', 4.7),
('Мадина Ахметова',  'Бровист-косметолог', 'Брови и уходовые процедуры для лица.', 4.9);

-- Кто какие услуги делает
INSERT INTO master_services (master_id, service_id)
SELECT m.id, s.id FROM masters m JOIN services s ON
    (m.name = 'Айгерим Садыкова' AND s.name IN ('Женская стрижка', 'Окрашивание')) OR
    (m.name = 'Дана Кенжебаева'  AND s.name IN ('Маникюр с покрытием', 'Педикюр')) OR
    (m.name = 'Ерлан Мусин'      AND s.name IN ('Мужская стрижка')) OR
    (m.name = 'Мадина Ахметова'  AND s.name IN ('Оформление бровей', 'Чистка лица'));

-- Расписания: у каждого мастера свои часы, перерыв и выходные
INSERT INTO master_schedules (master_id, day_of_week, work_start, work_end, break_start, break_end)
SELECT m.id, d.day, '09:00', '18:00', '13:00', '14:00'
FROM masters m CROSS JOIN (VALUES ('MONDAY'),('TUESDAY'),('WEDNESDAY'),('THURSDAY'),('FRIDAY')) AS d(day)
WHERE m.name = 'Айгерим Садыкова';

INSERT INTO master_schedules (master_id, day_of_week, work_start, work_end, break_start, break_end)
SELECT m.id, d.day, '10:00', '19:00', '14:00', '15:00'
FROM masters m CROSS JOIN (VALUES ('TUESDAY'),('WEDNESDAY'),('THURSDAY'),('FRIDAY'),('SATURDAY')) AS d(day)
WHERE m.name = 'Дана Кенжебаева';

INSERT INTO master_schedules (master_id, day_of_week, work_start, work_end, break_start, break_end)
SELECT m.id, d.day, '11:00', '20:00', '15:00', '15:30'
FROM masters m CROSS JOIN (VALUES ('MONDAY'),('WEDNESDAY'),('FRIDAY'),('SATURDAY'),('SUNDAY')) AS d(day)
WHERE m.name = 'Ерлан Мусин';

INSERT INTO master_schedules (master_id, day_of_week, work_start, work_end, break_start, break_end)
SELECT m.id, d.day, '09:00', '17:00', NULL, NULL
FROM masters m CROSS JOIN (VALUES ('MONDAY'),('TUESDAY'),('THURSDAY'),('FRIDAY')) AS d(day)
WHERE m.name = 'Мадина Ахметова';
