# Data model – Sprint I

![ER diagram](er-diagram.png)

Table and column names are in English, like the Java classes (`User` → `users`).
The user table is called `users` and not `user` because `USER` is a reserved
word in H2 and in standard SQL (a choice already made in `User.java`).

## Entities

| Table (class) | What it represents | Main constraints |
|---|---|---|
| **users** (`User`) | A registered person: publishes items and, from Sprint II, rents them. | `email` UNIQUE; only the BCrypt hash of the password is stored (`password_hash`). |
| **items** (`Item`) | A listing: an item offered for rent. | `price_per_day > 0`, `deposit >= 0` (CHECK constraints in the database); `status` ∈ {ACTIVE, SUSPENDED}. |
| **categories** (`Category`) | A kind of item (e.g. DIY, Camping). | `name` UNIQUE. |
| **cities** (`City`) | A municipality with its coordinates, for users and items (and for the distance search in Sprint II). | `(name, province)` UNIQUE. |

## Relationships

- users **1 — N** items (*owns*): every item has exactly one owner.
- categories **1 — N** items (*classifies*): every item has exactly one category.
- cities **1 — N** items (*is located in*): the position of an item is its city.
- cities **1 — N** users (*lives in*): the city chosen at registration.

## Design choices

- **Keys**: every table has a surrogate key `id` (BIGINT, AUTO_INCREMENT); relationships are foreign keys.
- **Third normal form**: coordinates are stored only in `cities`; the category name and the owner's data are reached through foreign keys and never copied into the item.
- **Amounts** are `DECIMAL(8,2)`: exact values, unlike `DOUBLE`.
- **Hibernate creates the schema** from the annotations of the classes (`ddl-auto=update`); the SQL script for MySQL (task #82) goes in this same `db/` folder.
- **Out of this sprint**: availability, bookings, payments, reviews, conversations, reports.
