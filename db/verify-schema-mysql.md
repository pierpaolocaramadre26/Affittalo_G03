# Verifica dello schema su MySQL in Docker (task #83)

## Parte automatica (senza Docker)

`./mvnw test` esegue `SchemaConstraintsTest` su H2. Le righe sbagliate vengono
scritte in SQL, aggirando il codice Java: se vengono rifiutate, è il database
che le rifiuta (prezzo 0 o negativo, cauzione negativa, proprietario
inesistente, categoria duplicata).

## Parte su MySQL

1. `docker compose up -d`, poi aspettare che `docker compose ps` mostri `healthy`.
2. Avviare l'app una volta (`./mvnw javafx:run`): Hibernate crea le tabelle.
3. Eseguire lo script (su Windows PowerShell: `Get-Content db/verify-schema-mysql.sql | docker exec -i affittalo-g03-db mysql -u user1 -ppassword --force -t affittalo_g03`):

   ```bash
   docker exec -i affittalo-g03-db mysql -u user1 -ppassword --force -t affittalo_g03 < db/verify-schema-mysql.sql
   ```

4. Compilare la tabella e incollarla come commento sulla task #83 in Taiga.

| # | Controllo | Atteso | Esito |
|---|---|---|---|
| 1 | Tabelle | categories, cities, items, users | ☐ |
| 2 | Colonne | come in `er-diagram.png` | ☐ |
| 3 | Chiavi primarie | `id` in tutte e 4 | ☐ |
| 4 | Chiavi esterne | 4 | ☐ |
| 5 | UNIQUE | users.email, categories.name, cities(name, province) | ☐ |
| 6 | CHECK | price_per_day > 0, deposit >= 0, status | ☐ |
| 7a | prezzo 0 | ERROR 3819 | ☐ |
| 7b | cauzione −1 | ERROR 3819 | ☐ |
| 7c | email duplicata | ERROR 1062 | ☐ |
| 7d | categoria inesistente | ERROR 1452 | ☐ |
| 7e | annuncio valido | 1 riga inserita | ☐ |

Le righe di prova vengono annullate con `ROLLBACK`.
