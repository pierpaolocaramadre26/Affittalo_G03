# Verifica dello schema su MySQL in Docker (task #83, #100 e #167)

## Parte automatica (senza Docker)

`./mvnw test` esegue `SchemaConstraintsTest` su H2. Le righe sbagliate vengono
scritte in SQL, aggirando il codice Java: se vengono rifiutate, è il database
che le rifiuta (prezzo 0 o negativo, cauzione negativa, proprietario
inesistente, categoria duplicata; dalla task #100 anche disponibilità con fine
prima dell'inizio, prenotazione con stato non previsto, prenotazione su un
oggetto inesistente; dalla task #167 anche annuncio con stato non previsto,
messaggio vuoto o di soli spazi, messaggio a sé stessi, messaggio a un utente
inesistente, e annuncio `DELETED` che invece deve essere accettato).

## Parte su MySQL

1. `docker compose down -v` (cancella il volume: con `ddl-auto=update` un database creato prima della task #166 tiene il vecchio CHECK su `items.status` senza `DELETED` e la vecchia tabella `messages`), poi `docker compose up -d` e aspettare che `docker compose ps` mostri `healthy`.
2. Avviare l'app una volta (`./mvnw javafx:run`): Hibernate crea le tabelle.
3. Eseguire lo script (su Windows PowerShell: `Get-Content db/verify-schema-mysql.sql | docker exec -i affittalo-g03-db mysql -u user1 -ppassword --force -t affittalo_g03`):

   ```bash
   docker exec -i affittalo-g03-db mysql -u user1 -ppassword --force -t affittalo_g03 < db/verify-schema-mysql.sql
   ```

4. Compilare la tabella e incollarla come commento in Taiga (righe 1–7e sulla task #83, righe 7f–8 sulla task #100, righe 7i–7o e 9 sulla task #167).

| # | Controllo | Atteso | Esito |
|---|---|---|---|
| 1 | Tabelle | availabilities, bookings, categories, cities, item_photos, items, messages, reviews, users | ☐ |
| 2 | Colonne | come in `er-diagram.png` | ☐ |
| 3 | Chiavi primarie | `id` in tutte e 9 | ☐ |
| 4 | Chiavi esterne | 13 (con messages.sender_id, messages.recipient_id, reviews.booking_id, reviews.author_id e reviews.recipient_id) | ☐ |
| 5 | UNIQUE | users.email, categories.name, cities(name, province), item_photos(item_id, position), reviews(booking_id, author_id) | ☐ |
| 6 | CHECK | price_per_day > 0, deposit >= 0, status (items e bookings); end_date >= start_date (availabilities e bookings); total > 0; item_photos; items.status con ACTIVE, SUSPENDED, DELETED; ck_messages_text_not_blank, ck_messages_not_self; ck_reviews_rating, ck_reviews_not_self | ☐ |
| 7a | prezzo 0 | ERROR 3819 | ☐ |
| 7b | cauzione −1 | ERROR 3819 | ☐ |
| 7c | email duplicata | ERROR 1062 | ☐ |
| 7d | categoria inesistente | ERROR 1452 | ☐ |
| 7e | annuncio valido | 1 riga inserita | ☐ |
| 7f | disponibilità con fine prima dell'inizio | ERROR 3819 | ☐ |
| 7g | prenotazione con stato non previsto | ERROR 3819 | ☐ |
| 7h | prenotazione su oggetto inesistente | ERROR 1452 | ☐ |
| 7i | annuncio con stato non previsto | ERROR 3819 | ☐ |
| 7j | annuncio con stato DELETED | 1 riga inserita | ☐ |
| 7k | messaggio valido | 1 riga inserita | ☐ |
| 7l | messaggio vuoto | ERROR 3819 | ☐ |
| 7m | messaggio di soli spazi | ERROR 3819 | ☐ |
| 7n | messaggio a sé stessi | ERROR 3819 | ☐ |
| 7o | messaggio a utente inesistente | ERROR 1452 | ☐ |
| 8 | Indici (SHOW INDEX) | idx_availabilities_item_dates e idx_bookings_item_dates su (item_id, start_date, end_date) | ☐ |
| 9 | Indice della chat (SHOW INDEX) | idx_messages_pair su (sender_id, recipient_id, sent_at) | ☐ |
| 10 | Indice delle recensioni (SHOW INDEX) | idx_reviews_recipient su (recipient_id, created_at) | ☐ |

Le righe di prova vengono annullate con `ROLLBACK`.

Nota (task #167): su MySQL il confronto del CHECK sullo stato non distingue
maiuscole e minuscole (collation `utf8mb4_0900_ai_ci`), quindi `'deleted'`
passerebbe, mentre su H2 viene rifiutato. Il caso non è nello script: l'app
scrive sempre il nome dell'enum in maiuscolo.
