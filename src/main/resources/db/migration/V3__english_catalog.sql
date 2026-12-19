-- =====================================================================
-- V3: сайт работает только на английском — переводим стартовый каталог из V2.
-- V2 не меняем: Flyway хранит контрольную сумму применённых файлов,
-- и изменение старого файла сломало бы запуск у тех, у кого он уже выполнен.
-- Обновляем строки по старым русским названиям: если админ уже переименовал
-- услугу или мастера, его версия останется нетронутой.
-- =====================================================================

UPDATE services SET name = 'Women''s haircut',  category = 'Hair',  description = 'Consultation, wash, cut and styling.'          WHERE name = 'Женская стрижка';
UPDATE services SET name = 'Men''s haircut',    category = 'Hair',  description = 'Clipper and scissor cut, styling.'             WHERE name = 'Мужская стрижка';
UPDATE services SET name = 'Hair colouring',    category = 'Hair',  description = 'Single-tone colour with nourishing care.'      WHERE name = 'Окрашивание';
UPDATE services SET name = 'Manicure with gel', category = 'Nails', description = 'Hardware manicure and gel polish.'             WHERE name = 'Маникюр с покрытием';
UPDATE services SET name = 'Pedicure',          category = 'Nails', description = 'Hardware pedicure without polish.'             WHERE name = 'Педикюр';
UPDATE services SET name = 'Brow shaping',      category = 'Face',  description = 'Shape correction and tinting.'                 WHERE name = 'Оформление бровей';
UPDATE services SET name = 'Facial cleansing',  category = 'Face',  description = 'Combined cleansing with a soothing mask.'      WHERE name = 'Чистка лица';

UPDATE masters SET name = 'Aigerim Sadykova', specialization = 'Stylist & colourist', description = 'Complex colouring and women''s cuts. 8 years of experience.' WHERE name = 'Айгерим Садыкова';
UPDATE masters SET name = 'Dana Kenzhebayeva', specialization = 'Nail artist',        description = 'Neat manicure and pedicure, sterile by the book.'            WHERE name = 'Дана Кенжебаева';
UPDATE masters SET name = 'Yerlan Mussin',     specialization = 'Barber',             description = 'Men''s cuts and classic shapes.'                              WHERE name = 'Ерлан Мусин';
UPDATE masters SET name = 'Madina Akhmetova',  specialization = 'Brow & skin specialist', description = 'Brows and facial care treatments.'                        WHERE name = 'Мадина Ахметова';

UPDATE users SET full_name = 'Administrator' WHERE full_name = 'Администратор';
