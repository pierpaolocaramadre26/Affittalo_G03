# Data model – Sprint III

![ER diagram](er-diagram.png)

The image is generated from `er.dot` with Graphviz: `dot -Tpng er.dot -o er-diagram.png`.
Blue tables come from Sprint I, green tables from Sprint II, the orange table is new in Sprint III.
In Sprint III `items.status` also takes the value DELETED and `bookings` gets the column `paid_at`.

Table and column names are in English, like the Java classes (`User` → `users`).
The user table is called `users` and not `user` because `USER` is a reserved
word in H2 and in standard SQL (a choice already made in `User.java`).

## Entities

| Table (class) | What it represents | Main constraints |
|---|---|---|
| **users** (`User`) | A registered person: publishes items and rents them. | `email` UNIQUE; only the BCrypt hash of the password is stored (`password_hash`); `administrator` false for every registered user (task #210). |
| **items** (`Item`) | A listing: an item offered for rent. | `price_per_day > 0`, `deposit >= 0` (CHECK constraints in the database); `status` ∈ {ACTIVE, SUSPENDED, DELETED}. |
| **categories** (`Category`) | A kind of item (e.g. DIY, Camping). | `name` UNIQUE. |
| **cities** (`City`) | A municipality with its coordinates, for users and items and for the distance search. | `(name, province)` UNIQUE. |
| **item_photos** (`ItemPhoto`) | A photo of an item, with its thumbnail for the list. | From 1 to 5 photos per item; `position` 0..4, 0 is the cover; `(item_id, position)` UNIQUE; only JPEG or PNG, at most 5 MB. |
| **availabilities** (`Availability`) | A period in which the owner makes the item available. | `end_date >= start_date`; the periods of the same item do not overlap (checked by `AvailabilityService`). |
| **bookings** (`Booking`) | A rental request of a user for an item in a period. | `end_date >= start_date`; `price_per_day > 0`, `deposit >= 0`, `total > 0`; `status` ∈ {PENDING, CONFIRMED, REJECTED, IN_PROGRESS, COMPLETED, CANCELLED}; `paid_at` is null until the renter pays. |
| **messages** (`Message`) | A message written by one user to another: a chat is all the messages between two users. | `text` at most 1000 characters and not blank (CHECK); `sender_id <> recipient_id` (CHECK); `is_read` false for a new message. |

## Relationships

- users **1 — N** items (*owns*): every item has exactly one owner.
- categories **1 — N** items (*classifies*): every item has exactly one category.
- cities **1 — N** items (*is located in*): the position of an item is its city.
- cities **1 — N** users (*lives in*): the city chosen at registration.
- items **1 — N** item_photos (*is shown in*): every item has from 1 to 5 photos.
- items **1 — N** availabilities (*is available in*): an item can be offered in several periods.
- items **1 — N** bookings (*is booked in*): an item can be booked many times, never twice on the same day.
- users **1 — N** bookings (*rents*): the user who asks for the booking (`renter_id`).
- users **1 — N** messages (*sends*): the author of the message (`sender_id`).
- users **1 — N** messages (*receives*): the user the message is written to (`recipient_id`).

## Booking states

Only CONFIRMED and IN_PROGRESS bookings block the dates (`BookingService.BLOCKING_STATUSES`): several users can send a request for the same days, and the owner accepts one of them.

| Status | Meaning | Blocks the dates |
|---|---|---|
| PENDING | Request sent, the owner has not answered yet. | no |
| CONFIRMED | Accepted by the owner. | yes |
| IN_PROGRESS | The item is with the renter. | yes |
| REJECTED | Refused by the owner. | no |
| CANCELLED | Cancelled before the start. | no |
| COMPLETED | The item has been returned. | no |

## Design choices

- **Keys**: every table has a surrogate key `id` (BIGINT, AUTO_INCREMENT); relationships are foreign keys.
- **Third normal form**: coordinates are stored only in `cities`; the category name and the owner's data are reached through foreign keys and never copied into the item.
- **Price copied into the booking**: `price_per_day` and `deposit` are copied from the item when the booking is made, and `total` is computed then (days × price, first and last day included). If the owner later changes the price, the bookings already made keep the agreed amounts. This is a deliberate exception to the third normal form, because these values are history.
- **Periods**: both dates are included (`start_date` = `end_date` is one day). Two periods overlap when `start1 <= end2` and `end1 >= start2`; the index `(item_id, start_date, end_date)` speeds up this check in both tables.
- **Amounts** are `DECIMAL(8,2)`: exact values, unlike `DOUBLE`.
- **Logical deletion**: an item deleted by its owner is not removed; its `status` becomes DELETED, so the bookings that point to it keep working, and it is no longer shown anywhere.
- **Messages**: a message does not point to an item, so two users have a single chat whatever listing it was opened from. The column is `is_read` and not `read` because `READ` is a reserved word in MySQL. The index `(sender_id, recipient_id, sent_at)` follows the query of the chat.
- **Photos** are stored in the database as `LONGBLOB`, with a small thumbnail so the list does not load the full images.
- **Hibernate creates the schema** from the annotations of the classes; the SQL script for MySQL is in this same `db/` folder.
- **Out of this sprint**: reviews, reports.
