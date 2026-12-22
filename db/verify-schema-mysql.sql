SELECT '1) Tables (expected: availabilities, bookings, categories, cities, item_photos, items, messages, reviews, users)' AS checking;
SHOW TABLES;

SELECT '2) Columns, types, NOT NULL (compare with db/er-diagram.png)' AS checking;
SELECT TABLE_NAME, COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COLUMN_KEY
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = 'affittalo_g03'
ORDER BY TABLE_NAME, ORDINAL_POSITION;

SELECT '3) Primary keys (expected: id in every table)' AS checking;
SELECT TABLE_NAME, COLUMN_NAME
FROM information_schema.KEY_COLUMN_USAGE
WHERE TABLE_SCHEMA = 'affittalo_g03' AND CONSTRAINT_NAME = 'PRIMARY'
ORDER BY TABLE_NAME;

SELECT '4) Foreign keys (expected 13: users.city_id, items.owner_id, items.category_id, items.city_id, item_photos.item_id, availabilities.item_id, bookings.item_id, bookings.renter_id, messages.sender_id, messages.recipient_id, reviews.booking_id, reviews.author_id, reviews.recipient_id)' AS checking;
SELECT TABLE_NAME, COLUMN_NAME, REFERENCED_TABLE_NAME, CONSTRAINT_NAME
FROM information_schema.KEY_COLUMN_USAGE
WHERE TABLE_SCHEMA = 'affittalo_g03' AND REFERENCED_TABLE_NAME IS NOT NULL
ORDER BY TABLE_NAME, COLUMN_NAME;

SELECT '5) UNIQUE (expected: users.email, categories.name, cities.name+province, item_photos.item_id+position, reviews.booking_id+author_id)' AS checking;
SELECT tc.TABLE_NAME, tc.CONSTRAINT_NAME, GROUP_CONCAT(k.COLUMN_NAME ORDER BY k.ORDINAL_POSITION) AS columns_
FROM information_schema.TABLE_CONSTRAINTS tc
JOIN information_schema.KEY_COLUMN_USAGE k
  ON k.CONSTRAINT_SCHEMA = tc.CONSTRAINT_SCHEMA
 AND k.CONSTRAINT_NAME = tc.CONSTRAINT_NAME
 AND k.TABLE_NAME = tc.TABLE_NAME
WHERE tc.TABLE_SCHEMA = 'affittalo_g03' AND tc.CONSTRAINT_TYPE = 'UNIQUE'
GROUP BY tc.TABLE_NAME, tc.CONSTRAINT_NAME;

SELECT '6) CHECK (expected: items and bookings price_per_day > 0, deposit >= 0, status; end_date >= start_date in availabilities and bookings; bookings.total > 0; item_photos; items.status with ACTIVE, SUSPENDED and DELETED; messages: ck_messages_text_not_blank, ck_messages_not_self; reviews: ck_reviews_rating, ck_reviews_not_self)' AS checking;
SELECT tc.TABLE_NAME, cc.CONSTRAINT_NAME, cc.CHECK_CLAUSE
FROM information_schema.CHECK_CONSTRAINTS cc
JOIN information_schema.TABLE_CONSTRAINTS tc
  ON tc.CONSTRAINT_SCHEMA = cc.CONSTRAINT_SCHEMA AND tc.CONSTRAINT_NAME = cc.CONSTRAINT_NAME
WHERE cc.CONSTRAINT_SCHEMA = 'affittalo_g03';

SELECT '7) Wrong rows: every INSERT marked EXPECTED ERROR must fail' AS checking;
START TRANSACTION;

INSERT INTO cities (name, province, latitude, longitude) VALUES ('ZZ Check', 'ZZ', 41.000000, 13.000000);
SET @city = LAST_INSERT_ID();
INSERT INTO categories (name) VALUES ('ZZ Check');
SET @category = LAST_INSERT_ID();
INSERT INTO users (first_name, last_name, email, password_hash, city_id, registered_at, administrator)
VALUES ('Check', 'Schema', 'zz.check@example.com', '$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy', @city, NOW(), FALSE);
SET @owner = LAST_INSERT_ID();

SELECT '7a) price_per_day = 0 -> EXPECTED ERROR 3819 (check constraint)' AS test;
INSERT INTO items (title, price_per_day, deposit, status, published_at, owner_id, category_id, city_id)
VALUES ('Check', 0.00, 10.00, 'ACTIVE', NOW(), @owner, @category, @city);

SELECT '7b) deposit = -1 -> EXPECTED ERROR 3819 (check constraint)' AS test;
INSERT INTO items (title, price_per_day, deposit, status, published_at, owner_id, category_id, city_id)
VALUES ('Check', 5.00, -1.00, 'ACTIVE', NOW(), @owner, @category, @city);

SELECT '7c) same email again -> EXPECTED ERROR 1062 (duplicate entry)' AS test;
INSERT INTO users (first_name, last_name, email, password_hash, city_id, registered_at, administrator)
VALUES ('Other', 'User', 'zz.check@example.com', '$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy', @city, NOW(), FALSE);

SELECT '7d) unknown category -> EXPECTED ERROR 1452 (foreign key)' AS test;
INSERT INTO items (title, price_per_day, deposit, status, published_at, owner_id, category_id, city_id)
VALUES ('Check', 5.00, 10.00, 'ACTIVE', NOW(), @owner, 999999, @city);

SELECT '7e) valid item with deposit 0 -> MUST SUCCEED' AS test;
INSERT INTO items (title, price_per_day, deposit, status, published_at, owner_id, category_id, city_id)
VALUES ('Valid check', 5.00, 0.00, 'ACTIVE', NOW(), @owner, @category, @city);
SELECT ROW_COUNT() AS rows_inserted_expected_1;
SET @item = LAST_INSERT_ID();

SELECT '7f) availability ending before its start -> EXPECTED ERROR 3819 (check constraint)' AS test;
INSERT INTO availabilities (item_id, start_date, end_date)
VALUES (@item, '2027-05-07', '2027-05-05');

SELECT '7g) booking with a status that is not one of the six -> EXPECTED ERROR 3819 (check constraint)' AS test;
INSERT INTO bookings (item_id, renter_id, start_date, end_date, requested_at, status, price_per_day, deposit, total)
VALUES (@item, @owner, '2027-05-05', '2027-05-07', NOW(), 'UNKNOWN', 5.00, 0.00, 15.00);

SELECT '7h) booking of an item that does not exist -> EXPECTED ERROR 1452 (foreign key)' AS test;
INSERT INTO bookings (item_id, renter_id, start_date, end_date, requested_at, status, price_per_day, deposit, total)
VALUES (999999, @owner, '2027-05-05', '2027-05-07', NOW(), 'PENDING', 5.00, 0.00, 15.00);

SELECT '7i) item with a status that is not ACTIVE, SUSPENDED or DELETED -> EXPECTED ERROR 3819 (check constraint)' AS test;
INSERT INTO items (title, price_per_day, deposit, status, published_at, owner_id, category_id, city_id)
VALUES ('Check', 5.00, 10.00, 'UNKNOWN', NOW(), @owner, @category, @city);

SELECT '7j) item with status DELETED -> MUST SUCCEED (fails with 3819 on a database created before #166: run docker compose down -v)' AS test;
INSERT INTO items (title, price_per_day, deposit, status, published_at, owner_id, category_id, city_id)
VALUES ('Deleted check', 5.00, 10.00, 'DELETED', NOW(), @owner, @category, @city);
SELECT ROW_COUNT() AS rows_inserted_expected_1;

INSERT INTO users (first_name, last_name, email, password_hash, city_id, registered_at, administrator)
VALUES ('Check', 'Recipient', 'zz.recipient@example.com', '$2a$10$abcdefghijklmnopqrstuuJ8yGd6vO9u2mZ3Wq1yQ0z8h2nGq4eXy', @city, NOW(), FALSE);
SET @recipient = LAST_INSERT_ID();

SELECT '7k) valid message -> MUST SUCCEED' AS test;
INSERT INTO messages (sender_id, recipient_id, text, sent_at, is_read)
VALUES (@owner, @recipient, 'Ciao, posso noleggiare il trapano?', NOW(), FALSE);
SELECT ROW_COUNT() AS rows_inserted_expected_1;

SELECT '7l) empty message -> EXPECTED ERROR 3819 (check constraint)' AS test;
INSERT INTO messages (sender_id, recipient_id, text, sent_at, is_read)
VALUES (@owner, @recipient, '', NOW(), FALSE);

SELECT '7m) message of only spaces -> EXPECTED ERROR 3819 (check constraint)' AS test;
INSERT INTO messages (sender_id, recipient_id, text, sent_at, is_read)
VALUES (@owner, @recipient, '   ', NOW(), FALSE);

SELECT '7n) message to oneself -> EXPECTED ERROR 3819 (check constraint)' AS test;
INSERT INTO messages (sender_id, recipient_id, text, sent_at, is_read)
VALUES (@owner, @owner, 'Ciao', NOW(), FALSE);

SELECT '7o) message to a user who does not exist -> EXPECTED ERROR 1452 (foreign key)' AS test;
INSERT INTO messages (sender_id, recipient_id, text, sent_at, is_read)
VALUES (@owner, 999999, 'Ciao', NOW(), FALSE);

ROLLBACK;
SELECT 'Done: every test row undone by ROLLBACK' AS checking;

SELECT '8) Indexes for the searches by period (expected: item_id, start_date, end_date in this order)' AS checking;
SHOW INDEX FROM availabilities WHERE Key_name = 'idx_availabilities_item_dates';
SHOW INDEX FROM bookings WHERE Key_name = 'idx_bookings_item_dates';
SELECT '9) Index for the chat (expected: sender_id, recipient_id, sent_at in this order)' AS checking;
SHOW INDEX FROM messages WHERE Key_name = 'idx_messages_pair';
SELECT '10) Index for the reviews of a profile (expected: recipient_id, created_at in this order)' AS checking;
SHOW INDEX FROM reviews WHERE Key_name = 'idx_reviews_recipient';
