# Verifica dello schema su MySQL in Docker (task #83 e #100)

## Parte automatica (senza Docker)

`./mvnw test` esegue `SchemaConstraintsTest` su H2. Le righe sbagliate vengono
scritte in SQL, aggirando il codice Java: se vengono rifiutate, è il database
che le rifiuta (prezzo 0 o negativo, cauzione negativa, proprietario
inesistente, categoria duplicata; dalla task #100 anche disponibilità con fine
prima dell'inizio, prenotazione con stato non previsto, prenotazione su un
oggetto inesistente).

## Parte su MySQL

1. `docker compose up -d`, poi aspettare che `docker compose ps` mostri `healthy`.
2. Avviare l'app una volta (`./mvnw javafx:run`): Hibernate crea le tabelle.
3. Eseguire lo script (su Windows PowerShell: `Get-Content db/verify-schema-mysql.sql | docker exec -i affittalo-g03-db mysql -u user1 -ppassword --force -t affittalo_g03`):

   ```bash
   docker exec -i affittalo-g03-db mysql -u user1 -ppassword --force -t affittalo_g03 < db/verify-schema-mysql.sql
   ```

4. Compilare la tabella e incollarla come commento in Taiga (righe 1–7e sulla task #83, righe 7f–8 sulla task #100).

| # | Controllo | Atteso | Esito |
|---|---|---|---|
| 1 | Tabelle | availabilities, bookings, categories, cities, item_photos, items, users | ☐ |
| 2 | Colonne | come in `er-diagram.png` | ☐ |
| 3 | Chiavi primarie | `id` in tutte e 7 | ☐ |
| 4 | Chiavi esterne | 8 | ☐ |
| 5 | UNIQUE | users.email, categories.name, cities(name, province), item_photos(item_id, position) | ☐ |
| 6 | CHECK | price_per_day > 0, deposit >= 0, status (items e bookings); end_date >= start_date (availabilities e bookings); total > 0; item_photos | ☐ |
| 7a | prezzo 0 | ERROR 3819 | ☐ |
| 7b | cauzione −1 | ERROR 3819 | ☐ |
| 7c | email duplicata | ERROR 1062 | ☐ |
| 7d | categoria inesistente | ERROR 1452 | ☐ |
| 7e | annuncio valido | 1 riga inserita | ☐ |
| 7f | disponibilità con fine prima dell'inizio | ERROR 3819 | ☐ |
| 7g | prenotazione con stato non previsto | ERROR 3819 | ☐ |
| 7h | prenotazione su oggetto inesistente | ERROR 1452 | ☐ |
| 8 | Indici (SHOW INDEX) | idx_availabilities_item_dates e idx_bookings_item_dates su (item_id, start_date, end_date) | ☐ |

Le righe di prova vengono annullate con `ROLLBACK`.
