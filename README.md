# Affittalo

**A peer-to-peer item rental marketplace**

Discover nearby items to rent, or share your own with the community.

---

Affittalo is a cross-platform desktop application for Windows, macOS, and Linux. It connects people who want to rent occasional-use items—such as photographic gear, power tools, camping equipment, scooters, and gaming consoles—with nearby owners. Listings show availability, daily rates, and security deposits.

> Developed for the Software Engineering course (Academic Year 2026/2027)  
> University of Cassino and Southern Lazio

## Development team · Group 03

| Team member | Role |
|:--|:--|
| Andrea Molle | Product Owner |
| Tommaso Zerre | Scrum Master |
| Giulia Coletta | Developer |
| Valdis Seghesio | Developer |
| Pier Paolo Caramadre | Developer |

## Contents

- [Features](#features)
- [Out of scope](#out-of-scope)
- [Technology stack](#technology-stack)
- [Prerequisites](#prerequisites)
- [Quick start](#quick-start-with-docker-and-mysql)
- [Run with in-memory H2](#run-with-in-memory-h2)
- [Demo data](#demo-data)
- [Useful commands](#useful-commands)
- [Resolve a port 3306 conflict](#resolve-a-port-3306-conflict)

## Features

| | Feature | Details |
|:--:|:--|:--|
| 📦 | **Listings** | Publish, edit, and delete items with 1 to 5 photos, category, city, daily rate, security deposit, and availability periods. |
| 🔎 | **Search and location** | Filter by keyword, category, city, date range, and minimum and maximum price, even without logging in. With a date range, results show only the items available for the whole period. |
| 📅 | **Bookings and messaging** | Request date intervals with automatic overlap prevention. The owner accepts a request, also at a lower agreed price, or rejects it. A confirmed rental is concluded when both sides confirm its end, or automatically once more than 14 days have passed since its end date. Users can chat with each other; an open chat updates every 5 seconds. |
| 👤 | **Accounts and profiles** | Register and authenticate with passwords stored as hashes. The personal profile collects listings, requests, messages, and reviews; the public profile shows photo, city, average rating, reviews, and active listings. |
| 💳 | **Payments and deposits** | Calculate the total as `daily rate × days + deposit`, record the simulated payment, and record the deposit refund when a paid rental is concluded. |
| ⭐ | **Reviews and administrator** | Leave mutual 1–5-star reviews, with an optional comment, after a concluded rental. The administrator uses the application like any other user and can also delete any listing that breaks the rules. |

## Out of scope

- Real payment processing or external payment gateways
- Shipping, insurance, and permanent sales
- An application server or REST API; each desktop client connects directly to the shared database
- Search by distance, GPS position, and maps: the area is chosen with the city filter
- Listing reports
- Real-time chat and push notifications

## Technology stack

| Component | Technology |
|:--|:--|
| Language and build | Java 21 · Maven Wrapper (`./mvnw`) |
| User interface | JavaFX 21 · FXML · CSS |
| Backend and persistence | Spring Framework · Spring Data JPA · Hibernate |
| Database | MySQL 8.4 in Docker, or the in-memory H2 profile |
| Testing | JUnit 5 |

Hibernate generates the schema through `ddl-auto` and initializes the database with demo data.

## Prerequisites

- Java JDK 21 installed and available on your `PATH`
- Docker and Docker Compose

> **Windows users:** Start Docker Desktop before launching the database.

## Quick start with Docker and MySQL

1. **Clone the repository**

   ```bash
   git clone https://github.com/pierpaolocaramadre26/Affittalo_G03.git
   cd Affittalo_G03
   ```

2. **Start MySQL**

   ```bash
   docker compose up -d
   ```

   On first startup, MySQL may take about 30 seconds to initialize the empty `affittalo_g03` database and become healthy.

3. **Launch the application**

   **Linux / macOS**

   ```bash
   ./mvnw javafx:run
   ```

   **Windows · PowerShell**

   ```powershell
   .\mvnw.cmd javafx:run
   ```

   The first launch downloads Maven dependencies and may take a few minutes. Hibernate generates the tables and loads demo data automatically; later launches should be faster.

## Run with in-memory H2

Use the temporary H2 database if Docker is unavailable, will not start, or port `3306` is occupied. **Data is not retained after the application closes.**

**Linux / macOS**

```bash
SPRING_PROFILES_ACTIVE=h2 ./mvnw javafx:run
```

**Windows · PowerShell**

```powershell
$env:SPRING_PROFILES_ACTIVE="h2"; .\mvnw.cmd javafx:run
```

## Demo data

On the first launch with an empty database, the application loads demo data from `src/main/resources/demo_data/`: 50 Italian municipalities with their coordinates, 8 categories, 10 users and an administrator, 201 items, 262 availability periods (151 items have at least one, the other 50 have none), 33 bookings (5 requests waiting for an answer, 15 confirmed of which 3 already started, 13 concluded), 20 reviews, 14 messages in 3 chats and the photos of items and users. Later launches find the users already there and load nothing.

| File | Content |
|:--|:--|
| `comuni.csv` | name, province code, latitude, longitude |
| `categorie.csv` | category name, photo of the category |
| `utenti.csv` | first name, last name, email, municipality, province, administrator (`si`/`no`), profile photo (optional) |
| `oggetti.csv` | title, description, price per day, deposit, category, owner email, municipality, province, photos (optional) |
| `disponibilita.csv` | item title, start, end of an availability period |
| `prenotazioni.csv` | item title, renter email, start, end, status (`PENDING`, `CONFIRMED` or `COMPLETED`), paid (`si`/`no`) |
| `messaggi.csv` | sender email, recipient email, text, minutes ago |
| `recensioni.csv` | item title, renter email, author email, rating (1–5), comment (optional) |

The files are UTF-8, separated by `;`, with a header line.

Every item has at least one photo, because the photo is required when publishing. The 25 items shown first in the list (the newest, all of the category «Feste ed eventi») have photos of their own in `foto/annunci/`, listed in the column `foto` of `oggetti.csv` and separated by `|` (the first is the cover); 16 of them have a gallery of 2 or 3 photos. The column is empty for the other items, which get the photo of their category from `foto/categorie/`. All the photos come from Wikimedia Commons under free licenses; authors and licenses are in `foto/CREDITI.md`.

Periods and bookings use dates relative to the day of the load: `+0` is today, `+3` is three days later, `-3` three days ago. The demo data never expires: whenever the database is created, the requests waiting for an answer are in the future, while the rentals already started (still to be concluded) and the concluded ones (paid, usable for the reviews) are in the past; a period starts in the past only when it holds one of those rentals. Messages are sent the given number of minutes before the load; a message is read when its recipient answered after it, so the last messages of a chat are unread. The loader also checks that the periods of an item do not overlap, that every booking falls inside a period of its item, that two confirmed or concluded bookings of the same item never share a day, that a request waiting for an answer starts today or later and is not on confirmed days, that a concluded rental ended before today and is paid, that nobody rents their own item and that nobody writes to themselves; a wrong line stops the load with the file name and the line number.

> **Already have a MySQL database from an earlier version?** The loader only runs when the `users` table is empty, so a database filled before the periods and bookings were added will not get them, nor the photos. Empty it once with `docker compose down -v`, then `docker compose up -d` and launch the application again. With the H2 profile the database is new at every launch, so nothing needs to be done.

> **Updating to the messages schema (task #166)?** With `ddl-auto=update` Hibernate adds new tables and columns but never changes a CHECK that already exists: the CHECK on `items.status` of an older database does not know `DELETED`, so deleting a listing would fail, and a `messages` table created before this version would keep the old columns. Run `docker compose down -v` once, then `docker compose up -d` and launch the application again: the schema is created from scratch, with the new CHECKs.

Every demo user has the same password, **`Demo2026!`** (saved as a BCrypt hash, like real users). For example, log in as `mario.rossi@example.com`: he has requests waiting for an answer in «Richieste ricevute», a rental of his already started and one concluded, and chats with Sara Ricci, Laura Bianchi and Luca Colombo. The other accounts are listed in `utenti.csv`.

The administrator (user story #161) is **`admin@example.com`**, with the same password `Demo2026!`. The administrator uses the application like every other user, with the same list, searches and buttons. To delete a listing of another user, open it from the list and press «Elimina», next to «Richiedi» and «Contatta», then confirm: the listing disappears from the list and the searches, its requests waiting for an answer and its confirmed rentals that start after today become «Annullata», and the updated list is shown again. The other users and the visitors do not see «Elimina» there; everybody, the administrator included, deletes their own listings from «I miei annunci». It is the only account with `si` in the column `amministratore` of `utenti.csv`; whoever registers from the application is never an administrator.

> **Updating to the administrator column (task #210)?** `ddl-auto=update` adds the column `administrator` by itself. If MySQL refuses it on the users already in the database (a NOT NULL column without a value), run `docker compose down -v` once, then `docker compose up -d` and launch the application again.

## Useful commands

| Task | Command |
|:--|:--|
| Run all automated tests (no Docker or GUI required) | `./mvnw test` |
| Check MySQL container status and health | `docker compose ps` |
| Follow MySQL logs (`Ctrl+C` to exit) | `docker compose logs -f db` |
| Stop the container and preserve volume data | `docker compose down` |
| Stop the container and remove the volume and data | `docker compose down -v` |

## Resolve a port 3306 conflict

If another MySQL instance is using port `3306` and Docker reports `port is already allocated`, create a `.env` file in the project root based on `.env.example`. **Do not commit the `.env` file.**

Set an available port, for example:

```env
AFFITTALO_DB_PORT=3307
```

Then restart the container with docker compose down and docker compose up -d. Nothing else needs to change: the application reads the same .env file, so its JDBC URL uses the new port automatically (default 3306).
