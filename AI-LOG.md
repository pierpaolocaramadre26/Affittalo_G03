# AI_LOG — Affittalo (Gruppo 03)

Registro dell'uso dell'intelligenza artificiale nel progetto, come chiesto dalla
Definition of Done (punto 7) e dalla scheda di progetto (voce 15).

Ogni membro, a fine sprint, aggiunge le proprie righe nella tabella dello sprint (e, se
vuole, qualche riga nella propria sezione) con una normale pull request. Sul task in Taiga
si mette il tag «AI». Chi consegna codice scritto con l'aiuto dell'AI deve saperlo spiegare.

**Team**: Pier Paolo Caramadre · Giulia Coletta · Andrea Molle · Valdis Seghesio · Tommaso Zerre

---

## Sprint 1 (27/11/2026 – 01/12/2026)

| Sprint | Data | Membro | Strumento | Storia o task | Cosa è stato chiesto | Cosa si è usato | Come è stato verificato |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Sprint 1 | 27/11/2026 | Tommaso Zerre | Gemini | Storia #84 (ambiente) | File docker-compose per MySQL sul modello di quello del corso, adattato ad Affittalo_G03; commenti tradotti in inglese | Bozza di docker-compose.yml (mysql:8.4, volume, healthcheck, variabili con valori di ripiego), poi modificata prima del commit: credenziali predefinite cambiate e healthcheck reso dinamico (`-p$$MYSQL_ROOT_PASSWORD`) | Avviato con `docker compose` e funzionante; chiesto all'AI perché parte anche senza .env (sintassi `${VAR:-default}`) per capire il file prima di caricarlo |
| Sprint 1 | 27/11/2026 | Tommaso Zerre | Gemini | Storia #84 (ambiente) | Se docker-compose.yml e .env si possono caricare su GitHub | .env in .gitignore e un .env.example senza segreti; il .env.example caricato è stato ampliato con commenti propri (chi legge il file, come cambiare porta, `docker compose down -v`) | Scelta valutata prima del primo commit: caricati docker-compose.yml, .env.example e .gitignore, non il .env |
| Sprint 1 | 27/11/2026 | Tommaso Zerre | Gemini | Storia #84 (ambiente) | README per GitHub con funzionalità e comandi di avvio presi dal LEGGIMI; poi traduzione in inglese e sezione del team in cima | README.md | Testo fatto tradurre in inglese e riordinare (sezione del team in cima) prima del commit |
| Sprint 1 | 29/11/2026 | Giulia Coletta | Claude | Storia #80 · Task #81 | Diagramma entità-relazione dello Sprint 1 (utenti, città, categorie, oggetti) con chiavi primarie ed esterne e spiegazione del modello dei dati, in inglese | db/er.dot, db/er-diagram.png, db/data-model.md | Vincoli dello schema poi verificati con la task #83 (SchemaConstraintsTest); PR #3 |
| Sprint 1 | 29/11/2026 | Giulia Coletta | Claude | Storia #19 · Task #63 | Entità City con coordinate e repository, collegamento dell'utente alla città con chiave esterna, adeguamento dei test esistenti | City, CityRepository, modifiche a User, RegistrationRequest e UserRegistrationService | Nuovi test CityTest e CityRepositoryTest; test esistenti adeguati |
| Sprint 1 | 29/11/2026 | Giulia Coletta | Claude | Storia #3 · Task #67 | Entità Item e Category con repository, vincoli CHECK su prezzo e cauzione, stato attivo o sospeso | Item, Category, ItemStatus, ItemRepository, CategoryRepository | Test ItemTest e ItemRepositoryTest sui vincoli e sullo stato |
| Sprint 1 | 29/11/2026 | Giulia Coletta | Claude | Storia #75 · Task #77 | Servizio di accesso con verifica dell'hash BCrypt, stesso messaggio «Email o password errate» per email inesistente e password sbagliata, gestione del database non raggiungibile | AuthService, InvalidCredentialsException, DatabaseUnavailableException | Messaggio unico richiesto dai criteri della storia #75; servizio poi coperto dai 22 test del task #78; PR #4 |
| Sprint 1 | 29/11/2026 | Giulia Coletta | Claude | Storia #19 · Task #66 | Errori di registrazione con campo sbagliato e messaggi dei criteri («Email non valida», «Email già in uso», «Almeno 8 caratteri»), traduzione del database non raggiungibile | Modifiche a UserRegistrationService, InvalidRegistrationDataException, EmailAlreadyRegisteredException | Test UserRegistrationErrorHandlingTest (8) con i testi esatti dei criteri; PR #4 |
| Sprint 1 | 29/11/2026 | Giulia Coletta | Claude | Storia #80 · Task #83 | Verifica dei vincoli dello schema: test automatico su H2 e script di controllo per MySQL in Docker | SchemaConstraintsTest, db/verify-schema-mysql.sql, db/verify-schema-mysql.md | Test automatico su H2 e script di prova su MySQL in Docker |
| Sprint 1 | 29/11/2026 | Giulia Coletta | Claude | Supporto e consultazione | Pulizia del codice consegnato (commenti rimossi) e passaggi Git per aprire le PR | — | PR #3 e #4 aperte su GitHub |
| Sprint 1 | 29/11/2026 | Pier Paolo Caramadre | Claude | Storia #84 · Task #85 | Scheletro dell'interfaccia JavaFX nello stile del Lab 04: avvio dell'app, finestra, navigazione tra schermate, schermata principale vuota, stile grafico, test sulla separazione degli strati | AffittaloGuiApp, AffittaloWindow, Navigator, Forms, MainController, PersistenceBootstrap, DatabaseUnavailableException, principale.fxml, stile.css, ArchitectureTest | Codice letto e studiato riga per riga; `./mvnw test` (BUILD SUCCESS); app avviata con profilo h2; PR #2 approvata da Giulia |
| Sprint 1 | 01/12/2026 | Pier Paolo Caramadre | Claude | Storia #75 · Task #76 | Schermata di accesso con email e password, link «Registrati», nome dell'utente in alto, pulsante «Esci», «Pubblica annuncio» disattivato senza accesso, controllo dei criteri di accettazione della guida aggiornata | LoginController, accesso.fxml, MainController, Navigator, AffittaloWindow | Criteri della guida aggiornata controllati uno per uno; PR #9 approvata da Giulia |
| Sprint 1 | 01/12/2026 | Pier Paolo Caramadre | Claude | Storia #19 · Task #62 | Schermata di registrazione con città da elenco, campo mancante evidenziato, messaggi del servizio, «Registrazione completata», «Impossibile completare la registrazione, riprova più tardi», pulsante «Torna all'accesso» | RegistrationController, registrazione.fxml, CatalogService, CatalogServiceTest, stile.css | Test CatalogServiceTest; PR #10 approvata da Giulia |
| Sprint 1 | 01/12/2026 | Pier Paolo Caramadre | Claude | Storia #3 · Task #70 | Modulo di pubblicazione in finestra separata con categoria e città da elenco, prezzo e cauzione in euro, campo sbagliato evidenziato, dati che restano nel modulo, «Annulla» senza salvare, «Annuncio pubblicato» dopo il salvataggio | PublishController, pubblica.fxml, Navigator | _Da confermare (Pier Paolo)_ |
| Sprint 1 | 29/11–01/12/2026 | Pier Paolo Caramadre | Claude | Supporto e consultazione | Pulizia del codice (commenti rimossi), passaggi Git e spiegazione del codice del progetto | Documento di spiegazione del codice | Usato per studiare il codice e saperlo spiegare alla Review |
| Sprint 1 | 29/11/2026 | Andrea Molle | Claude | Storia #84 · Task #86 | Porta, utente e password del database letti dal file .env (prima la porta era fissa a 3306) | application.properties, .env.example, README.md, docker-compose.yml | `./mvnw test` verde; patch rifiutata, file rivisti e committati a mano; PR #5 rivista e unita da Tommaso |
| Sprint 1 | 29–30/11/2026 | Andrea Molle | Claude | Storia #90 · Task #91, #92 | File CSV con dati dimostrativi (50 città, 8 categorie, 10 utenti, 201 oggetti) e caricatore all'avvio solo con database vuoto | demo/*.csv, CaricatoreDatiDemo, CaricatoreDatiDemoTest | `./mvnw test` verde (74 test); patch rifiutata, file rivisti e committati a mano; PR #6 rivista e unita da Pier Paolo |
| Sprint 1 | 30/11/2026 | Andrea Molle | Claude | Storia #75 · Task #78 | Test JUnit dell'accesso: credenziali giuste, password sbagliata, email inesistente, campi vuoti, database non raggiungibile | AuthServiceTest (20 test con mock), AuthServiceH2Test (2 test su H2) | `./mvnw test` verde (92 test); controllato che i messaggi attesi fossero il testo italiano esatto della guida; PR #7 rivista e unita da Pier Paolo |
| Sprint 1 | 01/12/2026 | Andrea Molle | Claude | Storia #19 · Task #65 | Verifica dei test della registrazione già presenti | Test storedPasswordIsNotPlainText in UserRegistrationServiceH2Test (la password salvata su H2 è un hash BCrypt, non il testo in chiaro) | Letti i 31 test esistenti: mancava solo il controllo sull'hash letto dal database, aggiunto quello; `./mvnw test` verde; PR #8 rivista e unita da Pier Paolo |
| Sprint 1 | 01/12/2026 | Andrea Molle | Claude | Storia #75 · Task #79 | Schermata «Servizio non disponibile» con pulsante «Riprova» quando il database è spento | non-disponibile.fxml, UnavailableController, modifiche a Navigator, AffittaloGuiApp, LoginController, timeout di connessione a 3 s, DatabaseOutageTest, AuthServiceDatabaseDownTest | Prova a mano con MySQL spento e poi riacceso (screenshot); `./mvnw test` verde (80 test); PR #11 rivista e unita da Pier Paolo |
| Sprint 1 | 01/12/2026 | Andrea Molle | Claude | Storia #8 · Task #72 | Filtro degli annunci per categoria e città, con gli annunci sospesi esclusi | ItemRepository.findActiveByCategoryAndCity, SearchService.filter(Category, City), ItemFilterQueryTest (5), SearchServiceTest (2) | `./mvnw test` verde (80 test); firma del metodo concordata prima con il task #71 che la usa; PR #12 rivista e unita da Pier Paolo |
| Sprint 1 | 01/12/2026 | Andrea Molle | Claude | Storia #8 · Task #71 | Schermata elenco con filtri «Categoria» e «Città», «Azzera filtri», «Nessun annuncio trovato» | elenco.fxml, ItemListController, modifiche a MainController, Navigator, stile.css, ItemListScreenTest (10) | `./mvnw test` verde (124 test); prova a mano con profilo h2 e 201 annunci; controller che usano solo i service (ArchitectureTest); elenco vuoto su H2 capito e risolto (branch nato prima dei dati demo, aggiornato con `main`); PR #13 in revisione |
| Sprint 1 | 01/12/2026 | Andrea Molle | Claude | Storia #8 · Task #74 | Misura del tempo di caricamento dell'elenco con 200 annunci | Misura: circa 13 ms con 201 annunci; indici del database (`@Index` su categoria e città degli annunci) non necessari per la velocità di risposta | Tempo confrontato con il criterio 8 della storia #8 (sotto i 2 secondi) |
| Sprint 1 | 29/11–01/12/2026 | Andrea Molle | Claude | Supporto e consultazione | Analisi dello stato di `main` rispetto ai criteri e delle dipendenze tra task; domande sull'architettura a strati; traccia per la Review; impaginazione di questo registro | — | Confronto con i criteri aggiornati di Taiga e con il codice del progetto |
| Sprint 1 | 28/11/2026 | Valdis Seghesio | Claude | Storia #19 · Task #64 | pom.xml del progetto sul modello del Lab 04, scelta della libreria per l'hash, entità User con email unica anche nel database, repository, servizio di registrazione con BCrypt e casi limite (email con maiuscole e spazi, limite di 72 byte di BCrypt, due registrazioni con la stessa email nello stesso istante), profilo H2 | pom.xml, AffittaloApplication, PasswordConfig, User, UserRepository, RegistrationRequest, UserRegistrationService, RegistrationException, InvalidRegistrationDataException, EmailAlreadyRegisteredException, application-h2.properties; UserRegistrationServiceTest, UserRegistrationServiceH2Test, UserRepositoryTest, AffittaloApplicationTest, UserRegistrationMySqlIT | `./mvnw test` verde (27 test); errore su H2 con la tabella `user` capito e risolto (`USER` è parola riservata, tabella rinominata `users`); controllato che nel database finisca solo l'hash e che `matches` riconosca la password giusta; test su MySQL saltato se Docker è spento; codice poi esteso da #63, #65, #66 e #62 |
| Sprint 1 | 01/12/2026 | Valdis Seghesio | Claude | Storia #3 · Task #68 | Servizio di pubblicazione: solo con utente collegato, campi obbligatori, «Il prezzo deve essere maggiore di 0», «La cauzione non può essere negativa», categoria esistente, salvataggio in transazione con «Annuncio pubblicato» solo dopo il commit, database spento tradotto in «Servizio non disponibile» | ListingService, PublishRequest, ListingException, InvalidListingDataException, NotLoggedInException; ListingServiceTest (28 con mock), ListingServiceH2Test (2 su H2) | `./mvnw test` verde (161 test, con il JDK 21: con il 27 Mockito non crea i mock); messaggi confrontati con il testo esatto dei criteri 4 e 5 della storia #3; regole riusate da `Item` (#67) invece di riscriverle; firma `publish(PublishRequest)` e campo sbagliato (`getField()`) pensati per il modulo del #70 |
| Sprint 1 | 01/12/2026 | Valdis Seghesio | Claude | Storia #3 · Task #69 | Test JUnit delle regole dell'annuncio: i 7 casi della guida, valori di confine, ordine degli errori con più campi sbagliati, casi della guida anche sul database | ListingServiceTest riorganizzato con `@Nested` (52 casi, gruppo «Casi della guida #69»), ListingServiceH2Test esteso (7 test con commit reale) | `./mvnw test` verde (190 test); ogni caso della guida riconoscibile per nome nel report; messaggi attesi scritti a mano nei test; un test sbagliato (due verifiche nello stesso test) trovato e diviso |
| Sprint 1 | 02/12/2026 | Valdis Seghesio | Claude | Storia #90 · Task #93 | Test JUnit: nessun duplicato al secondo avvio; l'app avviata davvero due volte sullo stesso database H2 (non solo `load()` chiamato due volte nella stessa transazione), conteggi e righe invariati, password salvate come hash BCrypt e non in chiaro | DemoDataSecondLaunchTest (3 test: secondo avvio, password dopo due avvii, caricatore che guarda solo la tabella utenti) con `PersistenceBootstrap.start`, H2 con nome casuale, `DB_CLOSE_DELAY=-1` e `ddl-auto=update` | `./mvnw test` verde (193 test); controllato che il test fallisca togliendo per prova il controllo sulla tabella utenti nel caricatore (3 test rossi), poi codice rimesso com'era; nessuna modifica al codice di produzione |
| Sprint 1 | 02/12/2026 | Valdis Seghesio | Claude | Storia #8 · Task #73 | Test JUnit del filtro: i 5 casi della guida (nessun filtro, solo categoria, solo città, entrambi, nessun risultato) passando da `SearchService`, il metodo che usa la schermata; annunci sospesi mai mostrati con qualsiasi combinazione di filtri; filtro controllato sui 201 annunci dimostrativi | SearchServiceH2Test (22 test con `@Nested`: «Casi della guida #73», annunci sospesi con `@CsvSource` su 11 combinazioni, dati dimostrativi con somme per categoria e città e intersezione dei due filtri), SearchServiceTest (3 test in più: id passati al repository) | `./mvnw test` verde (218 test); i test di Andrea (#72) lasciati com'erano e completati; controllato che i test falliscano togliendo per prova dalla query la condizione sullo stato (14 rossi) e quella sulla città (6 rossi), poi query rimessa com'era |
| Sprint 1 | 28/11–01/12/2026 | Valdis Seghesio | Claude | Supporto e consultazione | Spiegazione riga per riga del codice di #64, #68, #69, #93 e #73, domande sulle transazioni di Spring e sui test, passaggi Git, messaggi per il team | — | Usato per saper spiegare il codice alla Review |

## Sprint 2 (02/12/2026 - 09/12/2026)

| Sprint | Data | Membro | Strumento | Storia o task | Cosa è stato chiesto | Cosa si è usato | Come è stato verificato |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Sprint 2 | 03/12/2026 | Valdis Seghesio | Claude | Storia #96 · Task #99 | Entità Availability e Booking con chiavi esterne, CHECK sulle date e sugli importi, indici su (oggetto, inizio, fine), stati della prenotazione con etichetta italiana, prezzo e cauzione copiati nella prenotazione, regole nel costruttore come in Item | BookingStatus, Availability, Booking; AvailabilityTest (4), BookingTest (14), AvailabilityBookingSchemaTest (15 su H2) | `./mvnw test` verde (251 test); tabelle generate con `ddl-auto=update` e SQL letto nel log (CHECK con i nomi giusti, CHECK sui sei stati, due indici); righe sbagliate inserite con SQL nativo e rifiutate dal database; prezzo dell'oggetto cambiato dopo la prenotazione e prenotazione rimasta con il prezzo vecchio |
| Sprint 2 | 06/12/2026 | Valdis Seghesio | Claude | Storia #128 · Task #137 | Test JUnit delle regole sulle foto, un test per regola: JPG valido, PNG valido, formato non ammesso, file oltre 5 MB creato in memoria, file non leggibile come immagine, nessuna foto, 5 foto accettate, 6 rifiutate, ordine conservato con la prima come copertina, miniatura larga 120 px, errore sulla terza foto che annulla l'annuncio e le prime due | File di prova in src/test/resources/photos (trapano.jpg, bicicletta.png, lampada.gif, non-una-foto.jpg); PhotoRulesTest (12 test su H2 con commit reale, l'errore sulla terza foto provato due volte: file sbagliato e database che rifiuta la terza riga dopo aver scritto le prime due); `*.jpg` e `*.gif` binari in .gitattributes | `./mvnw test` verde (386 test); controllato che i test servano rompendo per prova il codice: miniatura a 100 px, foto salvate in ordine inverso, estensione non controllata, salvataggio senza transazione: ogni volta diventa rosso il test della regola giusta, poi codice rimesso com'era; un primo test sull'ordine con foto PNG, JPG, PNG passava anche al contrario: cambiato in PNG, JPG, JPG |
| Sprint 2 | 07/12/2026 | Valdis Seghesio | Claude | Storia #4 · Task #105 | AvailabilityRepository con `findByItemIdOrderByStartDateAsc` e la ricerca delle sovrapposizioni; trovato già su `main` (Andrea #101, Giulia #106), chiesto cosa mancava al «Finito quando» | AvailabilityRepositoryTest (18 test su H2: il test del «Finito quando», ordine per data di inizio, solo l'oggetto giusto, lista vuota, sovrapposizioni ai bordi con `@CsvSource`: un solo giorno in comune sì, periodi adiacenti no, altro oggetto no); nessuna modifica al codice di produzione | `./mvnw test` verde (473 test); controllato che i test servano rompendo per prova la query: con `<` al posto di `<=` diventano rossi i due casi con un solo giorno in comune, senza la condizione sull'oggetto il test sull'altro oggetto, con «solo periodi contenuti» 8 test; poi query rimessa com'era |
| Sprint 2 | 07/12/2026 | Valdis Seghesio | Claude | Storia #9 · Task #109 | Query di ricerca in ItemRepository sullo stile di `findActiveByCategoryAndCity`, con parola, date, prezzo massimo, categoria e città tutti facoltativi; prima controllato cosa c'era già (il #110 di Giulia filtra parola e prezzo in Java, dopo la query per categoria e città) | `ItemRepository.searchActive` (una sola query: `lower(...) like` su titolo e descrizione, `exists` di una disponibilità che copre tutto il periodo, `not exists` di una prenotazione CONFIRMED o IN_PROGRESS che lo sovrappone, solo ACTIVE, dal più recente); ItemSearchQueryTest (49 test su H2, di cui 32 per tutte le combinazioni dei 5 filtri) | `./mvnw test` verde (504 test); controllato che i test servano rompendo per prova la query: prezzo con `<`, `exists` al posto di `not exists`, disponibilità che copre solo l'inizio, parola cercata solo nel titolo, prenotazione che finisce il primo giorno non contata, ordine crescente: ogni volta test rossi (da 2 a 23), poi query rimessa com'era |
| Sprint 2 | 07/12/2026 | Valdis Seghesio | Claude | Storia #9 · Task #111 | Test JUnit della ricerca estendendo ItemFilterQueryTest e SearchServiceTest con gli 11 casi della task (parola nel titolo e nella descrizione, maiuscole, date coperte o solo in parte, prenotazione confermata esclusa e «In attesa» inclusa, prezzo massimo, combinazione con categoria e città, date invertite, una sola data); chiesto di provare il servizio anche su un database vero e non solo con i mock | ItemFilterQueryTest: dati estesi (descrizioni, prezzi, disponibilità, prenotazioni) e classe `Search` con 12 test su H2 che passano da `SearchService.search` e confrontano ogni risultato con `ItemRepository.searchActive` (#109); SearchServiceTest: classe `Search` con 12 test con mock, il mock delle prenotazioni risponde come il database usando gli stati che il servizio gli passa | `./mvnw test` verde (593 test, 24 nuovi); rotto per prova il prezzo massimo nel servizio (`<` al posto di `<=`): 4 test rossi, poi rimesso com'era |
| Sprint 2 | 07/12/2026 | Valdis Seghesio | Claude | Storia #14 · Task #121 | BookingRepository con la ricerca delle prenotazioni CONFIRMED sovrapposte e `findByRenterIdOrderByRequestedAtDesc`; trovato già su `main` (Giulia #122, usato da BookingService), chiesto cosa mancava al «Finito quando» e come provare gli stati che in Java non si possono impostare | BookingRepositoryTest (28 test su H2: il test del «Finito quando», dal più recente al più vecchio con `requested_at` fissato via SQL, solo il noleggiatore giusto, tutti gli stati nella lista, lista vuota; sovrapposizioni ai bordi con `@CsvSource`, altro oggetto no, ogni stato diverso da CONFIRMED ignorato con `@EnumSource`, IN_PROGRESS contato solo con `BLOCKING_STATUSES`); nessuna modifica al codice di produzione | `./mvnw test` verde (621 test); controllato che i test servano rompendo per prova la query con `<` al posto di `<=`: 5 test rossi (i due casi con un solo giorno in comune, il test del «Finito quando» e due sugli stati), poi query rimessa com'era |
| Sprint 2 | 04/12–05/12/2026 | Tommaso Zerre | Claude | Storia #128 · Task #136 | Controlli e salvataggio delle foto nel servizio di pubblicazione (criteri 2, 3, 4, 7, 8, 11): da 1 a 5 foto, solo JPG e PNG, massimo 5 MB, file leggibile, miniatura da 120 px, annuncio e foto nella stessa transazione; spiegazione di PhotoFiles, delle miniature e di come eseguire i test in IntelliJ | PublishRequest (campo photos), PhotoFiles, ListingService, Field.PHOTOS in InvalidListingDataException, PublishController (lista vuota in attesa del pulsante «Aggiungi foto» di un'altra task); ListingServiceTest (gruppo «Foto (storia #128)», 24 casi + 1 a database non raggiungibile), ListingServiceH2Test (6 test), TestPhotos | `./mvnw test` senza togliere test esistenti; messaggi confrontati con il testo esatto dei criteri; rollback verificato su H2 facendo fallire il salvataggio delle foto dopo la scrittura dell'annuncio |
| Sprint 2 | 05/12/2026 | Tommaso Zerre | Claude | Storia #96 · Task #100 | Verifica dei vincoli su H2 e su MySQL in Docker (criteri 3, 5, 6): disponibilità con fine prima dell'inizio, prenotazione con stato non previsto e prenotazione su un oggetto inesistente, inserite in SQL aggirando Java e tutte rifiutate; indici su (oggetto, inizio, fine) per le ricerche per periodo; stile e struttura dei test esistenti mantenuti | SchemaConstraintsTest (4 test in più su H2 con SQL nativo, di cui uno con righe valide per provare che gli inserimenti funzionano); db/verify-schema-mysql.sql (casi 7f–7h nella transazione chiusa da ROLLBACK, sezione 8 con SHOW INDEX, valori attesi aggiornati alle 7 tabelle); db/verify-schema-mysql.md (tabella con le righe 7f, 7g, 7h e 8); nessuna modifica al codice di produzione | `./mvnw test` (391 test); nel log di H2 ogni riga rifiutata dal vincolo giusto; controllato che il test serva togliendo per prova il CHECK sulle date di Availability (test rosso), poi codice rimesso com'era; app avviata una volta su MySQL 8.4 in Docker e script eseguito: ERROR 3819 (`ck_availabilities_dates`), 3819 (`bookings_chk_1`, i sei stati) e 1452 (`fk_bookings_item`), i due indici in SHOW INDEX su (item_id, start_date, end_date), nessuna riga rimasta dopo il ROLLBACK |
| Sprint 2 | 06/12/2026 | Tommaso Zerre | Claude | Storia #97 · Task #102 | Schermata della scheda annuncio (criteri 2, 3, 4, 6), solo la parte grafica: titolo, descrizione o «Nessuna descrizione», categoria, città, prezzo al giorno, cauzione, proprietario e data di pubblicazione; importi in euro con due decimali come nell'elenco; spazio per i pulsanti «Disponibilità» (#4) e «Richiedi» (#14); stile e struttura del codice esistente mantenuti; spiegazione della griglia (`GridPane`) dei dati | scheda.fxml, ItemDetailController (riceve solo l'`Item`, nessun servizio: si apre anche senza accesso; importi con `ItemCard.formatEuro`), tre stili nuovi in stile.css, `actionBox` vuoto per i pulsanti futuri; ItemDetailScreenTest (7 test: FXML caricato davvero con Monocle headless, ogni campo, «Nessuna descrizione», formato degli importi e della data) | `./mvnw test` (381 test); anteprima della scheda generata come immagine (con e senza descrizione) con un programma fuori dal progetto, per vedere com'era prima del commit; messaggio di commit letto e corretto prima del commit |
| Sprint 2 | 06/12/2026 | Tommaso Zerre | Claude | Storia #97 · Task #103 | Apertura della scheda con un clic su una scheda dell'elenco e ritorno con «Torna all'elenco» senza perdere categoria e città scelte (criteri 1, 5); nessuna classe di test, compito di un'altra task | `Navigator.openItemDetail(item, backToList)`; MainController collega `setOnItemSelected` dell'elenco e mostra la scheda al posto dell'elenco, poi rimette lo stesso nodo dell'elenco senza ricaricarlo (filtri e scorrimento restano); ItemDetailController con `setOnBack` e pulsante «Torna all'elenco»; scheda.fxml centrata in uno `ScrollPane`, perché non è più una finestra a parte | `./mvnw test` (381 test, nessuno tolto); percorso provato con un programma fuori dal progetto sulla finestra principale vera, senza utente collegato: scelti «Fai da te» e «Cassino (FR)», clic sulla prima scheda, «Torna all'elenco», filtri ancora selezionati (tre istantanee) |
| Sprint 2 | 07/12/2026 | Tommaso Zerre | Claude | Storia #145 · Task #146 | Finestra modale riutilizzabile che invita ad accedere o a registrarsi (criteri 1, 2, 4–8) seguendo le indicazioni della task, con stile e struttura del codice esistente; dopo una prova a mano dell'app, chiesto di collegare anche «Richiedi» (criterio 3, inizialmente lasciato alla #14) | invito-accesso.fxml, LoginInviteController (riceve il messaggio, «Accedi» e «Registrati» chiudono la finestra e ricordano la scelta, la X non cambia nulla), costanti `PUBLISH_MESSAGE` e `REQUEST_MESSAGE`, `Navigator.openLoginInvite(String)`; «Pubblica annuncio» (MainController) e «Richiedi» (`Navigator.addDetailActions`) sempre attivi: senza accesso aprono l'invito, dopo l'accesso il modulo e la scelta delle date; tolti tooltip, suggerimento e `LOGIN_HINT`; commenti di AuthServiceTest e NotLoggedInException aggiornati; LoginInviteScreenTest (12 test nello stile di ItemListScreenTest) | `./mvnw test`, nessun test tolto; app provata a mano: trovato «Richiedi» ancora disattivato e fatto correggere prima del commit |
| Sprint 2 | 08/12/2026 | Tommaso Zerre | Claude | Storia #14 · Task #125 | Sezione «Le mie richieste» (criterio 10) seguendo le indicazioni della task, con stile e struttura del codice esistente: pulsante nella barra di principale.fxml visibile solo con l'accesso (come «Esci»), tabella con oggetto, date del noleggio, totale da pagare e stato con l'etichetta italiana di `BookingStatus`, solo le richieste dell'utente collegato dalla più recente | richieste.fxml, MyRequestsController (righe da `BookingService.myBookings()` già esistente, colonne non ordinabili per tenere l'ordine del servizio, «Non hai ancora inviato richieste», riquadro rosso a database non raggiungibile; «Totale da pagare» = noleggio + cauzione come nel riepilogo della #124), `Navigator.openMyRequests`, pulsante `myRequestsButton` e `onMyRequests` in MainController (la sezione prende il posto dell'elenco come la scheda della #103, con «Torna all'elenco»); MyRequestsScreenTest (12 test nello stile di BookingRequestScreenTest) | `./mvnw test`, nessun test tolto; app provata a mano |
| Sprint 2 | 02/12–03/12/2026 | Andrea Molle | Claude | Storia #128 · Task #135 | Entità JPA delle foto dell'annuncio con repository: da 1 a 5 foto, la prima è la copertina, solo JPG e PNG fino a 5 MB, miniatura già ridotta per l'elenco; senza modificare `Item` per non creare conflitti con le task dei compagni | ItemPhoto (tabella `item_photos`, `@ManyToOne` LAZY verso `Item` con `ON DELETE CASCADE`, CHECK sulla posizione 0–4 e sul tipo, UNIQUE (annuncio, posizione), `@Lob` con `Length.LONG32`), ItemPhotoRepository (foto in ordine di posizione, conteggio, copertine di più annunci con una sola query), record ItemThumbnail; ItemPhotoTest (23 test senza database), ItemPhotoRepositoryTest (10 test su H2) | `./mvnw test` eseguito in locale, verde (251 test su `main` aggiornato, ArchitectureTest compreso); funzionamento provato anche a mano nell'app; DDL generato con il dialetto MySQL per controllare che le foto diventino `longblob` e non `tinyblob` (con il solo `@Lob` una foto di 5 MB non entrava); sesta foto rifiutata dal database con un INSERT scritto a mano; PR #19 rivista e unita da Pier Paolo |
| Sprint 2 | 03/12/2026 | Andrea Molle | Claude | Storia #96 · Task #101 | Periodi di disponibilità e prenotazioni confermate nei dati dimostrativi (criterio 8), con date relative a oggi così i dati non scadono, caricati dopo gli oggetti e controllati con le stesse regole che avrebbero avuto le storie #4 e #14 | disponibilita.csv (252 periodi su 151 oggetti, 50 oggetti lasciati apposta senza periodi), prenotazioni.csv (12 confermate), AvailabilityRepository, BookingRepository, `Booking.confirm()` (solo da «In attesa» a «Confermata»), `CaricatoreDatiDemo.load(LocalDate)`; 9 test nuovi in CaricatoreDatiDemoTest, 2 in BookingTest, README aggiornato | `./mvnw test` eseguito in locale, verde (262 test, 11 nuovi); funzionamento provato anche a mano nell'app; caricamento dei dati demo sotto il secondo; controllato che una riga sbagliata (periodi sovrapposti, prenotazione fuori dai periodi, proprietario che prenota il proprio oggetto) fermi il caricamento con file e numero di riga senza salvare nulla; PR #21 rivista e unita da Giulia |
| Sprint 2 | 05/12/2026 | Andrea Molle | Claude | Storia #141 · Task #144 | Test dell'elenco a schede: segnaposto quando manca la copertina, testi della scheda, copertina non deformata, `elenco.fxml` caricato davvero; senza aprire finestre, così i test girano su qualsiasi computer | CardListScreenTest (8 test) con JavaFX avviato in modalità headless (Monocle, dipendenza di test `openjfx-monocle` nel pom.xml, rendering software); servizi finti con Mockito, nessun database | `./mvnw test` eseguito in locale, verde (373 test); funzionamento provato anche a mano nell'app; scelta di Monocle discussa prima di scrivere il codice (un avvio normale di JavaFX fallisce dove non c'è uno schermo); scoperto e segnalato che `Map.of().get(null)` lancia `NullPointerException`, problema poi evitato nella #142; PR #27 rivista e unita da Pier Paolo |
| Sprint 2 | 05/12/2026 | Andrea Molle | Claude | Storia #4 · Task #106 (issue) | Controllo dei messaggi del servizio delle disponibilità rispetto ai criteri della storia #4; trovati quattro testi diversi, aperta la issue su Taiga e chiesta una correzione minima | Quattro costanti di AvailabilityService con il testo esatto dei criteri 3, 4, 5 e 7 («Periodo salvato», «Il periodo non può iniziare nel passato», ...); AvailabilityServiceTest aggiornato con il test `savedMessage`; branch nuovo da `main` invece di riaprire quello già unito | `./mvnw test` eseguito in locale, verde (366 test); funzionamento provato anche a mano nell'app; testi confrontati parola per parola con Taiga e scritti a mano nei test; controllato che la schermata della #108 mostrasse il nuovo messaggio senza toccarne il codice; PR #28 rivista e unita da Pier Paolo |
| Sprint 2 | 05/12/2026 | Andrea Molle | Claude | Storia #4 · Task #107 | Test JUnit delle regole sui periodi su un database vero e non solo con i mock: periodo valido, fine prima dell'inizio, inizio nel passato, sovrapposizione parziale e contenuta, periodi adiacenti, solo il proprietario | AvailabilityRulesH2Test (8 test con `@DataJpaTest`, orologio fisso al 1° dicembre 2026, `AuthService` finto); aggiunto il caso «stesso ultimo giorno» per mostrare dove passa il confine della sovrapposizione | `./mvnw test` eseguito in locale, verde (382 test, 8 nuovi); funzionamento provato anche a mano nell'app; in ogni caso rifiutato controllato anche che nel database non sia stato salvato nulla; PR #29 rivista e unita da Pier Paolo |
| Sprint 2 | 06/12/2026 | Andrea Molle | Claude | Storia #141 · Task #142 | Copertine vere nell'elenco a schede, lette con una sola query e solo le miniature (task ancora senza branch, presa in carico per non bloccare la storia) | `SearchService.coverThumbnails(List<Item>)` (una query per tutto l'elenco, mappa in sola lettura che regge `get(null)`, database spento tradotto in «Servizio non disponibile»), `ItemListController.covers()` di una riga; SearchServiceCoversH2Test, 3 test in SearchServiceTest, 1 in CardListScreenTest | `./mvnw test` eseguito in locale, verde (381 test, 7 nuovi); funzionamento provato anche a mano nell'app; contate le query con le statistiche di Hibernate (1 sola istruzione SQL, nessuna entità `ItemPhoto` caricata); ArchitectureTest verde (la GUI non tocca i repository); PR #31 rivista e unita da Pier Paolo |
| Sprint 2 | 08/12–09/12/2026 | Andrea Molle | Claude | Storie #9 e #14 (correzioni dopo la prova a mano) | Dopo aver provato l'app sul Mac: filtro «Prezzo minimo» accanto al massimo, periodi di disponibilità leggibili nella finestra di richiesta, date scrivibili anche a tastiera, finestra che si allarga quando compare il riepilogo | SearchFilters (campo `minPrice` e costruttore a 6 parametri per non toccare i test esistenti), SearchService («Il prezzo minimo non può essere negativo», «... non può superare il prezzo massimo»), InvalidSearchException, `Forms.allowTypedDates` e `Forms.fitWindow`, tabella Dal/Al/Giorni in richiesta.fxml, BookingRequestController, elenco.fxml, disponibilita.fxml; 37 test nuovi (servizio e schermate headless) | `./mvnw test` eseguito in locale, verde (679 test); funzionamento provato anche a mano nell'app; branch controllato contro `main` aggiornato, unione senza conflitti; PR #48 rivista e unita da Tommaso |
| Sprint 2 | 09/12/2026 | Andrea Molle | Claude | Storia #97 (bug su macOS) | Capire perché dopo aver pubblicato un annuncio con foto l'app sul Mac non apriva più la scheda («Could not load scheda.fxml») | Una riga in `Navigator.load`: `loader.setClassLoader(...)`; NavigatorClassLoaderTest che riproduce l'errore (context class loader nullo sul thread JavaFX) | `./mvnw test` eseguito in locale, verde (655 test); funzionamento provato anche a mano nell'app; test che fallisce senza la correzione con la stessa `NullPointerException` vista sul Mac e passa con la correzione; PR #49 rivista e unita da Tommaso |
| Sprint 2 | 09/12/2026 | Andrea Molle | Claude | Storia #141 (copertine sfocate) | Copertine nitide nell'elenco sugli schermi Retina | Miniatura portata da 120 a 480 px (`ItemPhoto.THUMBNAIL_WIDTH`) e 3 test aggiornati; scartata la proposta più grande dell'AI (ricalcolo delle miniature già salvate) | `./mvnw test` eseguito in locale, verde; copertine controllate a mano nell'app sullo schermo Retina del Mac; PR #50 rivista e unita da Tommaso |
| Sprint 2 | 11/12/2026 | Andrea Molle | Claude | Storia #128 · Task #140 | Foto nei dati dimostrativi: tutti i 201 annunci con almeno una foto, foto vere per gli annunci che si vedono per primi, licenze libere | 51 foto da Wikimedia Commons (pubblico dominio, CC0, CC BY, CC BY-SA) ridotte a 960 px e circa 100 KB, CREDITI.md con autore e licenza, colonna `foto` in oggetti.csv e categorie.csv, `PhotoFiles.check(byte[])` riusato dal caricatore, 219 foto in tutto (25 annunci con foto proprie, 16 con galleria, foto di categoria per gli altri) | `./mvnw test` eseguito in locale, verde (798 test); funzionamento provato anche a mano nell'app; verificato su H2 quali annunci compaiono per primi nell'elenco; foto guardate una per una in un'anteprima prima del commit; dopo il primo commit chieste foto proprie per tutti i 25 annunci di «Feste ed eventi»; PR #62 in revisione |
| Sprint 2 | 02/12–09/12/2026 | Andrea Molle | Claude | Supporto e consultazione | Controllo dello stato di `main` e dei branch prima di ogni task, spiegazione del codice consegnato per l'orale, testi di commit e PR in inglese | Schede di ripasso (ItemPhoto, #142, #103) | Usato per saper spiegare il codice alla Review |

---

## Sprint 3 (09/12/2026 - 16/12/2026)

| Sprint | Data | Membro | Strumento | Storia o task | Cosa è stato chiesto | Cosa si è usato | Come è stato verificato |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Sprint 3 | 10/12/2026 | Valdis Seghesio | Claude | Storia #152 · Task #186 | MessageRepository e servizio dei messaggi con invio e lettura della chat seguendo la task (`send(User to, String text)`, `conversationWith(User other)`, messaggi più recenti di un istante per l'aggiornamento, `NotLoggedInException` senza accesso); prima controllato che su `main` e sui branch non ci fosse ancora niente dei messaggi; una sola chat per coppia di utenti (criterio 4), messaggi dal più vecchio al più recente (6), testi esatti dei criteri 3, 5, 7, 8 e 9 | Message (mittente, destinatario, testo VARCHAR(1000), data; CHECK `sender_id <> recipient_id`; regole nel costruttore come in Booking), MessageRepository (`findChat`: una query con le due direzioni, `order by sentAt, id`; `findChatAfter` per i messaggi dopo un istante), MessageService (`send`, `conversationWith` anche con l'istante, `firstTextFor`), MessageException; costruttore con testo in NotLoggedInException; MessageTest (6 test) | `./mvnw test` verde; tabella generata con `ddl-auto` e SQL letto nel log; i 1000 caratteri contati come li conta MySQL (un'emoji vale 1, `String.length()` la conterebbe 2); testo per il messaggio a sé stessi («Non puoi scrivere a te stesso») scelto da noi perché non è nei criteri |
| Sprint 3 | 10/12/2026 | Valdis Seghesio | Claude | Storia #152 · Task #187 | Test JUnit delle regole dei messaggi, un gruppo per ogni caso della task: vuoto o di soli spazi, 1000 caratteri ammessi e 1001 rifiutati, messaggio a sé stessi, chat A-B e B-A uguali e in ordine di data, senza accesso errore | MessageServiceTest (28 test con mock in 7 gruppi `@Nested`, spazi provati con `@ValueSource`, salvataggio fallito → «Messaggio non inviato, riprova»); MessageRulesH2Test (12 test su H2 con commit reale: solo i messaggi dopo un istante per l'aggiornamento, messaggi salvati apposta in disordine per provare che l'ordine viene dalla data e non dall'id, chat vista da tutti e due gli utenti, terzo utente escluso, 1001 caratteri e messaggio a sé stessi rifiutati anche scrivendo in SQL nella tabella) | `./mvnw test` verde (751 test, 46 nuovi con la #186); controllato che i test servano rompendo per prova il codice: `>=` al posto di `>` sui 1000 caratteri (4 test rossi), query con una sola direzione (2), ordine per id invece che per data (1), `isEmpty` al posto di `isBlank` (6), lunghezza con `String.length()` (1), `>=` al posto di `>` sull'istante dell'aggiornamento (1); poi codice rimesso com'era |
| Sprint 3 | 12/12/2026 | Valdis Seghesio | Claude | Storia #158 · Task #177 | Modifica dell'annuncio e delle foto nel servizio annunci (criteri 2, 3, 6, 7, 8): `Item.update(...)` con gli stessi controlli del costruttore, `ListingService.update(Item item, PublishRequest request)` con gli stessi controlli e messaggi di `publish`, solo il proprietario («Puoi modificare solo i tuoi annunci»), foto sostituite nella stessa transazione, prenotazioni non toccate; prima controllato che su `main` e sui branch non ci fosse già | Item (`update` e costruttore che usano lo stesso metodo privato `setData`, tutti i controlli prima della prima assegnazione), ListingService (controlli del modulo spostati in `checkForm`, usato da `publish` e `update`; annuncio riletto nella transazione, annuncio eliminato non modificabile), ItemPhotoRepository (`deleteByItemId`: un solo DELETE con `@Modifying`, senza caricare le foto); ItemUpdateTest (11 test), ListingUpdateH2Test (16 test su H2 con commit reale) | `./mvnw test` verde (820 test, 27 nuovi); in ogni rifiuto il test controlla che nel database restino i dati e la foto di prima, byte per byte, anche con il database che rifiuta la terza foto dopo UPDATE, DELETE e due INSERT già inviati; codice rotto per prova in quattro punti (senza controllo del proprietario, annuncio eliminato modificabile, foto vecchie non cancellate, titolo assegnato prima dei controlli): ogni volta rosso il test giusto, poi codice rimesso com'era |
| Sprint 3 | 12/12/2026 | Valdis Seghesio | Claude | Storia #158 · Task #178 | Test JUnit della modifica dell'annuncio con i sei casi della task: modifica valida; prezzo 0 e cauzione negativa rifiutati con i messaggi della pubblicazione; nessuna foto → «Aggiungi almeno una foto»; utente diverso dal proprietario → errore; una prenotazione esistente conserva il vecchio prezzo; errore nel salvataggio delle foto → dati invariati | ListingUpdateTest (21 test con mock: gruppo `@Nested` «Casi della task #178» con i sei casi nell'ordine della task, più proprietario controllato prima del modulo e di nuovo sui dati del database, annuncio eliminato, vecchie foto cancellate prima delle nuove con `InOrder`, copia sullo schermo non toccata, database spento); gli stessi casi su H2 erano già in ListingUpdateH2Test (#177) | `./mvnw test` verde (845 test, 21 nuovi); «dati invariati» controllato con il rollback chiamato e il commit mai chiamato sul transaction manager finto (su H2 rileggendo il database); codice rotto per prova in quattro punti (senza primo controllo del proprietario, senza secondo controllo, foto nuove salvate prima di cancellare le vecchie, modifica fatta sulla copia dello schermo): ogni volta rosso il test giusto, poi codice rimesso com'era; confrontata la #177 con i criteri della storia #158: aggiunto il testo «Modifiche salvate» (criterio 7) |
| Sprint 3 | 13/12/2026 | Valdis Seghesio | Claude | Storia #162 · Task #166 | Entità Message con i vincoli della task e stato Eliminato dell'annuncio (criteri 2-6); prima controllato cosa c'era già su `main`: Message della #186 (senza «letto» e senza CHECK sul testo vuoto), `ItemStatus.DELETED` della #170 e `Item.delete()` della #180 | Message: campo e colonna `text` (VARCHAR(1000)) come nella task, colonna `is_read` (`read` è parola riservata in MySQL) con `isRead()` e `markAsRead()`, `@Check` `ck_messages_text_not_blank` (`char_length(trim(text)) > 0`) e `ck_messages_not_self`, indice `idx_messages_pair` su (sender_id, recipient_id, sent_at); nota nel README su `docker compose down -v`; MessageTest (+2 test), MessageRulesH2Test (+1 test: testo di soli spazi rifiutato dal database) | `./mvnw test` verde (900 test, 3 nuovi); app avviata con il profilo H2 e dati demo caricati; CHECK, colonne e indice letti da `INFORMATION_SCHEMA` di H2; tolto per prova il CHECK sul testo (rosso il test giusto) e messo `read = true` nel costruttore (rosso il test giusto), poi codice rimesso com'era; corretti i due INSERT SQL dei test della #187, che senza `is_read` avrebbero fallito per il motivo sbagliato |
| Sprint 3 | 13/12/2026 | Valdis Seghesio | Claude | Storia #162 · Task #167 | Verifica dei vincoli su H2 e su MySQL in Docker (criteri 3, 4, 5): messaggio vuoto, messaggio a sé stessi e stato dell'annuncio fuori dai valori rifiutati, `DELETED` ammesso; stessi casi nello script MySQL, provati dopo `docker compose down -v` | SchemaConstraintsTest (+7 test con INSERT in SQL che aggirano il codice Java: annuncio `DELETED` accettato, stato `UNKNOWN` rifiutato, messaggio valido accettato, vuoto, di soli spazi, a sé stessi e a utente inesistente rifiutati); `db/verify-schema-mysql.sql` (casi 7i–7o e indice `idx_messages_pair` al punto 9, tabelle e chiavi esterne attese aggiornate con `messages`) e tabella da compilare in `verify-schema-mysql.md` | `./mvnw test` verde (907 test, 7 nuovi); script eseguito su MySQL 8.4 in Docker con schema creato da zero: tutti i casi sbagliati rifiutati (3819 per i CHECK, 1452 per la chiave esterna), `DELETED` e messaggio valido inseriti, tutto annullato dal `ROLLBACK`; rimesso per prova il vecchio CHECK senza `DELETED`: il caso 7j fallisce, e così si vede perché serve `down -v`; tolto per prova il CHECK a sé stessi: rosso il test giusto, poi codice rimesso com'era |
| Sprint 3 | 14/12/2026 | Valdis Seghesio | Claude | Storia #162 · Task #168 | Dati dimostrativi con richieste «In attesa», prenotazioni confermate già iniziate, prenotazioni concluse e messaggi fra utenti (criterio 7), caricati con gli stessi controlli di coerenza e senza duplicati ai successivi avvii; prima controllato che su `main` e sui branch non ci fosse ancora niente e che `Booking` non avesse un modo per arrivare a «Conclusa» | prenotazioni.csv (+11 righe: 5 `PENDING`, di cui due sugli stessi giorni del trapano; 3 `CONFIRMED` con date `-N` già iniziate; 3 `COMPLETED` pagate), 6 periodi di disponibilità che ora iniziano nel passato, messaggi.csv nuovo (mittente;destinatario;testo;minuti fa: 3 chat di Mario Rossi, 14 messaggi, letto se il destinatario ha risposto dopo); CaricatoreDatiDemo (date `+N`/`-N`, stati `PENDING`/`CONFIRMED`/`COMPLETED`, controlli: richiesta non nel passato e non su date confermate, conclusa finita prima di oggi e pagata, nessun messaggio a sé stessi; `load(LocalDateTime)` per i minuti); `Booking.complete()`; CaricatoreDatiDemoTest (+7 test), BookingTest (+2), DemoDataSecondLaunchTest conta anche i messaggi | `./mvnw test` verde (916 test, 9 nuovi); ogni controllo nuovo provato rompendo per prova una riga dei CSV (richiesta nel passato, su date confermate, conclusa nel futuro, conclusa non pagata, messaggio a sé stessi, minuti negativi): ogni volta il caricamento si ferma con file e riga; codice rotto per prova in due punti (messaggi mai segnati come letti, `complete()` non chiamato): rosso il test giusto, poi codice rimesso com'era |
| Sprint 3 | 10/12/2026 | Andrea Molle | Claude | Storia #156 · Task #170 | Ricerca dei miei annunci per la scheda «I miei annunci» del profilo (criterio 4): solo quelli non eliminati, dal più recente | `ListingService.myListings()` senza parametri (il proprietario è sempre l'utente collegato), `ItemRepository.findByOwnerIdAndStatusNotOrderByPublishedAtDesc`, valore `ItemStatus.DELETED`; MyListingsH2Test (4 test su H2) | `./mvnw test` eseguito in locale, verde (709 test); funzionamento provato anche a mano nell'app; test su H2 e non con i mock, perché la query la scrive Spring Data dal nome del metodo; segnalato al team il possibile conflitto su `ItemStatus` con la task del modello dei dati; PR #55 rivista e unita da Valdis |
| Sprint 3 | 10/12–11/12/2026 | Andrea Molle | Claude | Storia #164 · Task #193 | Pagamento simulato nel servizio delle prenotazioni: solo prenotazioni confermate e non ancora pagate, solo il noleggiatore, pagamento salvato solo se il salvataggio riesce | `Booking.paidAt`, `pay()` e `isPaid()` (nessun campo booleano in più), `BookingService.canPay()` e `pay()` con `TransactionTemplate` come `request()`, testo «Puoi pagare solo i tuoi noleggi» (criterio 7), colonna `pagata` in prenotazioni.csv (4 prenotazioni demo pagate) | `./mvnw test` eseguito in locale, verde (771 test); funzionamento provato anche a mano nell'app; controllate prima le dipendenze (`confirm()` già su `main`, nessun branch che toccasse `paidAt`); verificato che la colonna nuova non richieda `docker compose down -v`; PR #57 rivista e unita da Pier Paolo |
| Sprint 3 | 11/12/2026 | Andrea Molle | Claude | Storia #164 · Task #194 | Test JUnit del pagamento: confermata pagata con la data, secondo pagamento rifiutato, stati non confermati, solo il noleggiatore, salvataggio fallito che lascia la prenotazione da pagare | BookingPaymentTest (7 test con Mockito; il repository finto restituisce una copia della prenotazione, come fa JPA, così il caso del salvataggio fallito dimostra davvero qualcosa) | `./mvnw test` eseguito in locale, verde (778 test); funzionamento provato anche a mano nell'app; PR aperta prima sul branch della #193 e poi pulita su `main`; PR #59 rivista e unita da Tommaso |
| Sprint 3 | 11/12/2026 | Andrea Molle | Claude | Storia #164 · Task #195 | Pulsante «Paga» con riepilogo nella sezione delle richieste inviate (criteri 1, 2, 3, 5, 6) | Colonna «Pagamento» e pulsante «Paga» in richieste.fxml, MyRequestsController (pulsante attivo solo se `canPay`, finestra «Conferma pagamento» / «Annulla» con totale noleggio, cauzione e totale da pagare, «Pagamento registrato» solo dopo il salvataggio, riga «Pagato il gg/mm/aaaa»); MyRequestsPaymentTest (6 test headless) | `./mvnw test` eseguito in locale, verde (786 test); funzionamento provato anche a mano nell'app; provata prima l'unione con le PR dei compagni ancora aperte, senza conflitti; le regole restano nel servizio e la schermata non le ripete; PR #60 rivista e unita da Tommaso |
| Sprint 3 | 10/12/2026 | Giulia Coletta | Claude | Storia #151 · Task #173 | Query di BookingRepository per la scheda «Richieste ricevute»: tutte le richieste arrivate sugli annunci dell'utente collegato, dalla più recente (criteri 1 e 10), e le altre richieste «In attesa» dello stesso oggetto che hanno almeno un giorno in comune con quella che si accetta (criterio 6) | `findByItemOwnerIdOrderByRequestedAtDesc` con `@EntityGraph` (oggetto, città, proprietario e noleggiatore caricati nella stessa query, così la tabella non fa una query per riga), `findPendingOverlapping` in JPQL (solo PENDING, stesso oggetto, esclusa la richiesta che si sta accettando, condizione di sovrapposizione `inizio <= fine` e `fine >= inizio` come nelle query già presenti); ReceivedRequestsQueryTest (11 test su H2 in tre gruppi `@Nested`) | `./mvnw test` eseguito in locale, verde; funzionamento provato anche a mano; test su H2 e non con i mock, perché la risposta la dà la query; `requested_at` fissato via SQL per provare davvero l'ordine; ogni stato diverso da PENDING escluso con `@EnumSource`; periodi solo prima o solo dopo lasciati fuori; richieste di un altro proprietario e di un altro oggetto escluse; PR #53 rivista e unita da Andrea |
| Sprint 3 | 11/12/2026 | Giulia Coletta | Claude | Storia #151 · Task #174 | Accetta e rifiuta nel servizio delle prenotazioni con i testi esatti dei criteri: solo il proprietario dell'annuncio, solo richieste ancora «In attesa», niente accettazione se le date sono già prenotate o se il noleggio doveva già iniziare, rifiuto automatico delle altre richieste sovrapposte | `BookingService.receivedRequests()`, `accept()` e `reject()` con `TransactionTemplate` come `request()`; `Booking.reject()` (solo da «In attesa» a «Rifiutata», sul modello di `confirm()`); costanti «Richiesta accettata», «Richiesta rifiutata», «Date già prenotate», «Non puoi accettare un noleggio che doveva già iniziare», «Puoi gestire solo le richieste dei tuoi annunci», «Questa richiesta non è più in attesa», «Accedi per gestire le richieste ricevute» | `./mvnw test` eseguito in locale, verde; funzionamento provato anche a mano; testi confrontati parola per parola con i criteri aggiornati su Taiga; controllato che accettazione e rifiuti delle altre richieste siano nella stessa transazione (o tutto o niente); il servizio rilegge la richiesta dal database invece di fidarsi della copia mostrata a schermo; regole poi coperte dagli 11 test della #175; PR #58 rivista e unita da Andrea |
| Sprint 3 | 13/12/2026 | Giulia Coletta | Claude | Storia #156 · Task #172 | Test della schermata «Il mio profilo»: prima confrontati i criteri con i 9 test già presenti (task #169), poi aggiunto solo quello che mancava, cioè il comportamento dalla finestra principale (criteri 1, 5 e 9) | ProfileScreenTest (2 test nuovi headless con Monocle che caricano tutta `principale.fxml` con un vero `MainController` e un `Navigator` finto): `fromTheNameToTheProfileAndBack` (clic sul nome → profilo, «Torna all'elenco» → lo stesso identico elenco con la parola cercata prima) e `fromTheProfileToTheDetails` (annuncio scelto nel profilo → scheda → indietro al profilo); un solo file modificato, nessun codice di produzione toccato | `./mvnw test` eseguito in locale, verde (868 test, nessuna finestra aperta); funzionamento provato anche a mano nell'app; `assertSame` sul nodo dell'elenco per dimostrare che i filtri non si perdono; criteri 7 e 8 lasciati alla #171, che non era ancora su `main` (un test oggi sarebbe stato rosso); PR #69 rivista e unita da Tommaso |
| Sprint 3 | 13/12/2026 | Giulia Coletta | Claude | Storia #151 · Task #175 | Test JUnit di accetta e rifiuta con i sei casi della task, nello stesso ordine, più i limiti presi dai criteri della storia | BookingAcceptRejectH2Test (11 test su H2: 6 casi della task e 5 limiti: rifiuto di una richiesta in attesa, il rifiuto non tocca le altre richieste, doppia accettazione rifiutata, inizio oggi ancora accettabile, un solo giorno in comune basta per «Date già prenotate»); un solo file nuovo | `./mvnw test` eseguito in locale, verde (877 test); funzionamento provato anche a mano nell'app; test su H2 con la transazione del test spenta (`NOT_SUPPORTED`), così ogni controllo rilegge lo stato salvato davvero, come in `BookingRulesH2Test`; richieste preparate con il repository e non con `request()`, per poter avere anche una data di inizio già passata; messaggi scritti per intero nel test; PR #70 rivista e unita da Tommaso |
| Sprint 3 | 13/12/2026 | Giulia Coletta | Claude | Storia #157 · Task #185 | Test del profilo pubblico: prima confrontati i criteri con i test già presenti (`PublicProfileScreenTest` della #183 e `ActiveListingsOfTest` con i mock), poi aggiunto solo quello che mancava | MyListingsH2Test: test nuovo `publicProfileShowsOnlyActiveItems` su H2 (solo gli annunci attivi del proprietario, dal più recente, senza accesso: criteri 4 e 7); PublicProfileScreenTest: il test del criterio 3 controlla anche che l'hash della password non compaia e legge tutti i `Labeled` (etichette, pulsanti, link), non solo le `Label`; 2 file esistenti, +42 righe | `./mvnw test` eseguito in locale, verde (867 test); funzionamento provato anche a mano nell'app; l'annuncio sospeso e quello eliminato sono apposta i più recenti, così un filtro sullo stato che non funziona li farebbe comparire in cima; `logout()` prima della query per provare il criterio 7; criteri 1 e 8 lasciati alla #184, che non era ancora su nessun branch; PR #71 rivista e unita da Tommaso |
| Sprint 3 | 14/12/2026 | Giulia Coletta | Claude | Storia #162 · Task #165 | Aggiornamento del diagramma ER e del modello dei dati dello Sprint 3: nuova tabella dei messaggi, stato «Eliminato» degli annunci, colonna del pagamento nelle prenotazioni; poi corretta un'incoerenza nel testo sugli stati che bloccano le date | db/er.dot (tabella `messages` con `sender_id`, `recipient_id`, `text`, `sent_at`, `is_read`, i due CHECK e l'indice; due relazioni 1—N con `users`, *sends* e *receives*; `DELETED` in `items.status`; `paid_at` in `bookings`; titolo Sprint III), db/er-diagram.png rigenerato con Graphviz, db/data-model.md (tabelle, relazioni, scelte «Logical deletion» e «Messages»); stesso testo nella pagina Wiki «Modello dei dati» | Nomi delle colonne presi da `Message.java`, `ItemStatus.java` e `Booking.java` su `main`, non inventati; corretta la tabella degli stati: PENDING non blocca le date, come in `BookingService.BLOCKING_STATUSES`; nessun codice Java cambiato; PR #79 rivista e unita da Pier Paolo |
| Sprint 3 | 14/12/2026 | Giulia Coletta | Claude | Storia #158 · Task #179 | Modulo di pubblicazione in modalità modifica, aperto da «I miei annunci» (criteri 1, 4, 5): campi e foto già compilati, titolo «Modifica annuncio», pulsante «Salva modifiche», «Annulla» che non cambia nulla; prima controllato che i prerequisiti (#177, #178, #180-#182) fossero già su `main` | PublishController con un secondo costruttore e `Item` facoltativo (`fillFrom()`; `update` al posto di `publish`; «Puoi modificare solo i tuoi annunci» se il servizio rifiuta), `Navigator.openEdit` sul modello di `openPublish` con la finestra in comune in `showPublishForm`, pulsante «Modifica» in profilo.fxml e ProfileController (attivo solo con una riga selezionata, poi «Modifiche salvate»), due `fx:id` in pubblica.fxml; EditListingScreenTest (5 test headless) | `./mvnw test` eseguito in locale, verde (921 test); funzionamento provato anche a mano nell'app (modifica di titolo e prezzo, tabella e scheda aggiornate, «Annulla» senza effetti); le regole restano nel servizio della #177 e la schermata mostra solo i suoi messaggi; PR #78 rivista e unita da Pier Paolo |
| Sprint 3 | 11/12/2026 | Tommaso Zerre | Claude | Storia #159 · Task #180 | Eliminazione dell'annuncio nel servizio annunci (criteri 2, 3, 4, 5, 7) seguendo le indicazioni della task, con stile e struttura del codice esistente: solo il proprietario, rifiuto con noleggi confermati, richieste «In attesa» rifiutate nella stessa transazione, prenotazioni conservate; solo la logica, parte grafica e test compito di altre task; poi chiesto di togliere il messaggio «Accedi per eliminare un annuncio», perché «I miei annunci» si vede solo dopo l'accesso, e di spiegare cosa resta nel database | `Item.delete()` (stato `DELETED`, eliminazione solo logica: nessuna riga cancellata) e `isDeleted()`; `ListingService.delete(Item)` con `TransactionTemplate` (annuncio riletto dal database, testi «Puoi eliminare solo i tuoi annunci» e «Non puoi eliminare un annuncio con noleggi confermati»); `existsByItemIdAndStatusIn` e `findByItemIdAndStatus` in BookingRepository; costruttore di ListingService con BookingRepository, tenuto anche quello vecchio per i test esistenti | `./mvnw test` senza errori, test esistenti compresi (nessun test nuovo in questa task); controllato nel codice che elenco, ricerca, «I miei annunci» e profilo pubblico filtrino già per stato e che «Richieste inviate» non lo faccia; scelto di bloccare l'eliminazione anche con un noleggio «In corso», che la task non nomina, perché non è ancora concluso |
| Sprint 3 | 12/12/2026 | Tommaso Zerre | Claude | Storia #159 · Task #181 | Test JUnit delle regole di eliminazione con i sei casi della task, con stile e struttura del codice esistente: senza prenotazioni; con prenotazione confermata futura → rifiutata; con prenotazione conclusa → ammessa; richieste «In attesa» → rifiutate; utente diverso dal proprietario → errore; annuncio eliminato assente da SearchService; poi chiesto se gli stessi test vadano riscritti anche per MySQL | ListingDeletionH2Test (15 test su H2 con commit reale: gruppo `@Nested` «Casi della task #181» con i sei casi nell'ordine della task, più noleggio in corso, prenotazioni rifiutate o annullate, prenotazioni di altri annunci, nessun accesso, annuncio già eliminato o mai salvato, errore del database che annulla tutto); nessuna modifica al codice dell'applicazione | `./mvnw test` (860 test, 15 nuovi); H2 e non i mock, perché quali prenotazioni bloccano l'eliminazione e cosa trova la ricerca lo decidono le query; codice rotto per prova in sei punti, in una copia temporanea (confermata che non blocca, conclusa che blocca, richieste non rifiutate, proprietario non controllato, annuncio non eliminato, ricerca che ignora lo stato); test non riscritti per MySQL, perché il servizio è lo stesso; emerso che un database MySQL creato prima di `DELETED` può rifiutare l'eliminazione per il vecchio CHECK sullo stato |
| Sprint 3 | 13/12/2026 | Tommaso Zerre | Claude | Storia #159 · Task #182 | Pulsante «Elimina» con conferma nella scheda «I miei annunci» (criteri 1, 6) seguendo le indicazioni della task, con stile e struttura del codice esistente: «Annuncio eliminato» solo dopo il salvataggio, annuncio invariato se il salvataggio fallisce; poi chiesto di far sparire subito l'annuncio anche dall'elenco principale e di rendere pulsante e finestre coerenti con lo stile grafico dell'applicazione | Pulsante in profilo.fxml, attivo solo con un annuncio selezionato; ProfileController (`Forms.confirm` con «Eliminare l'annuncio «titolo»? L'operazione non si può annullare.», errori con il testo dell'eccezione, `setOnListingDeleted`); terzo parametro di `Navigator.openProfile`, con cui MainController rilegge l'elenco mantenendo i filtri; `Forms.applyStyle` e regole in stile.css, valide per tutte le finestre di conferma e di avviso, compreso il riepilogo di «Paga»; DeleteListingScreenTest (8 test headless) e un test in più in ProfileScreenTest | `./mvnw test` (884 test, 9 nuovi); codice rotto per prova mostrando «Annuncio eliminato» prima del salvataggio: 4 test falliti, poi codice ripristinato; aspetto di schermata e finestre controllato su immagini generate dal codice, da cui è emerso che i pulsanti della pagina venivano schiacciati in una finestra bassa (corretto); con un filtro non valido l'elenco si aggiorna solo dopo averlo corretto, comportamento che aveva già |
| Sprint 3 | 14/12/2026 | Tommaso Zerre | Claude | Storia #153 · Task #190 | Elenco delle chat e conteggio dei non letti nel servizio messaggi (criteri 1, 2, 3, 5) seguendo le indicazioni della task, con stile e struttura del codice esistente: una riga per ogni altro utente con ultimo messaggio, data e numero dei non letti, dalla più recente; messaggi ricevuti da un utente segnati come letti; nessuna classe di test, compito della #191 | `MessageService.myChats()` e `markAsRead(User other)`, record ChatSummary (in `service`, come BookingSummary) e UnreadCount (in `repository`, come ItemThumbnail); tre query in MessageRepository: `findLastOfEachChat` (ultimo messaggio di ogni chat nelle due direzioni; a parità di data vale l'ultimo salvato, come in `findChat`), `countUnreadBySender` e `markAsRead` (un solo UPDATE con `@Modifying`); stessi errori di `conversationWith` senza accesso e a database non raggiungibile | `./mvnw test`, test esistenti compresi; ordine, una riga per utente, date uguali, conteggio e `markAsRead` provati su H2 con un test temporaneo, poi cancellato |
| Sprint 3 | 14/12/2026 | Tommaso Zerre | Claude | Storia #153 · Task #191 | Test JUnit dell'elenco delle chat e dei messaggi letti con i cinque casi della task, con stile e struttura del codice esistente: tre messaggi con lo stesso utente → una sola riga; ordine per ultimo messaggio; non letti solo sui ricevuti; dopo `markAsRead` conteggio 0; testo troncato a 50 caratteri; poi chiesto di aggiungere «…» ai testi tagliati, non previsto dalla task ma utile a chi legge l'elenco | ChatListH2Test (9 test su H2 con commit reale: messaggi salvati apposta in disordine, date uguali, chat di soli messaggi inviati, messaggi inviati che restano non letti per l'altro utente, nuovo messaggio dopo `markAsRead`, chat fra altri utenti escluse) e ChatListTest (7 test con mock: contenuto della riga, 50 e 51 caratteri, emoji, nessun accesso, database non raggiungibile); in MessageService il taglio a 50 caratteri (`PREVIEW_LENGTH`), che la #190 non citava | `./mvnw test` (925 test, 16 nuovi); H2 per i casi che dipendono dalle query, mock per il resto; caratteri contati come in `Message.length`, così un'emoji vale 1 e non viene tagliata a metà; controllato che nella chat il messaggio lungo resti intero |
| Sprint 3 | 15/12/2026 | Tommaso Zerre | Claude | Storia #153 · Task #192 | Scheda «Messaggi» in «Il mio profilo» (criteri 1-6) seguendo le indicazioni della task, con stile e struttura del codice esistente: una riga per chat con nome, ultimo messaggio e data, in grassetto con «(n)» se ci sono messaggi non letti; doppio clic che apre la chat ed elenco aggiornato alla sua chiusura; «Non hai ancora messaggi» se è vuota; test headless | messaggi.fxml e MyChatsController, inseriti nella nuova scheda di profilo.fxml come le due schede delle richieste; dati da `MessageService.myChats()` (#190), messaggi su più righe mostrati su una sola; `Navigator.openChat` esegue `onClose` anche se la finestra della chat era già aperta (prima andava perso); `Forms.fitColumnsToContent` può misurare le celle in grassetto, così il testo delle righe non lette non viene tagliato; regola per il grassetto in stile.css; MyChatsScreenTest (9 test headless) e test delle schede aggiornato in ProfileScreenTest | `./mvnw test` (957 test, 9 nuovi); funzionamento provato anche a mano nell'app; grassetto e testo non tagliato controllati nei test sulle celle disegnate con stile.css; percorso dal profilo alla chat e ritorno provato con il vero Navigator e i servizi simulati; finché la chat è aperta la sua riga resta in grassetto, perché la task chiede di aggiornare l'elenco alla chiusura |

## Sprint 4 (16/12/2026 - 23/12/2026)

| Sprint | Data | Membro | Strumento | Storia o task | Cosa è stato chiesto | Cosa si è usato | Come è stato verificato |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Sprint 4 | 17/12/2026 | Andrea Molle | Claude | Storia #155 · Task #203 | Doppia conferma della fine del noleggio e conclusione automatica nel servizio delle prenotazioni, rispettando i criteri aggiornati della storia (1, 2, 5, 6, 7, 8, 9, 10, 11, 12): pulsanti possibili solo su una prenotazione «Confermata», pagata e già iniziata; ogni parte conferma una sola volta; con due conferme la prenotazione diventa «Conclusa»; dopo più di 14 giorni dalla fine si conclude da sola; data di restituzione della cauzione e di versamento al proprietario; codice leggibile con commenti nello stile delle esercitazioni del professore, solo if/else | Booking (colonne `owner_confirmed_end` e `renter_confirmed_end` con `@ColumnDefault("false")`, `deposit_returned_at`; `confirmEndByOwner(today)` e `confirmEndByRenter(today)`; `complete()` che valorizza `depositReturnedAt` se la prenotazione è pagata); BookingService (`canConfirmEnd` senza query come `canPay`, `confirmEnd` con `TransactionTemplate` come `pay()` e prenotazione riletta dal database, `completeOverdue(today)` con `AUTO_COMPLETE_DAYS = 14`, chiamato in `myBookings()` e `receivedRequests()`; costanti «Conferma registrata», «Puoi confermare solo i tuoi noleggi», «Il noleggio non è stato ancora pagato»); `BookingRepository.findByStatusAndEndDateBefore` (query derivata dal nome); OverdueRentalsRunner nuovo con `@Order(2)` e `@Order(1)` su CaricatoreDatiDemo | `./mvnw test` eseguito in locale sul Mac, verde (969 test, nessuno rotto dalle colonne nuove); funzionamento provato anche a mano nell'app con le prenotazioni demo pagate e già iniziate; tre test dello schema con INSERT scritti a mano (SchemaConstraintsTest, AvailabilityBookingSchemaTest) fallivano per le colonne NOT NULL: da lì il valore predefinito `false`, che tiene valide anche le prenotazioni già salvate in MySQL; criteri confrontati uno per uno con la storia aggiornata su Taiga; test JUnit lasciati alla #204; PR #89 rivista e unita da Valdis |
| Sprint 4 | 17/12/2026 | Andrea Molle | Claude | Storia #155 · Task #204 | Test JUnit della fine del noleggio con tutti i casi della task: conferma del proprietario e poi del noleggiatore e nell'ordine inverso, prenotazione futura, stati diversi da «Confermata», terzo utente, seconda conferma della stessa parte, salvataggio fallito, prenotazione non pagata, data della cauzione, conclusione automatica dopo 15 giorni e non dopo 14, richieste «In attesa» vecchie non toccate | BookingEndOfRentalTest (12 test con Mockito e orologio fisso al 20/12/2026; il repository finto restituisce una copia della prenotazione, come `findById` di JPA, con lo schema di BookingPaymentTest; stati PENDING, REJECTED e COMPLETED con `@EnumSource`) e CompleteOverdueH2Test (4 test su H2 con il giorno passato a `completeOverdue`); due casi limite in più presi dai criteri (noleggio che inizia oggi già confermabile; conclusione automatica con una sola conferma); nessun file di `src/main` toccato | `./mvnw test` eseguito in locale sul Mac, verde (985 test, 16 nuovi); funzionamento provato anche a mano nell'app; mock per le regole del servizio, dove il salvataggio fallito si simula facilmente, e H2 per il limite dei 14 giorni, che lo decide la query; confine controllato con fine noleggio il 5/12 (conclusa) e il 6/12 (resta confermata); le scritte del criterio 12 non esistevano ancora nel codice: test non inventati, spostati nella #205; PR #90 rivista e unita da Valdis |
| Sprint 4 | 17/12/2026 | Andrea Molle | Claude | Storia #155 · Task #205 | Pulsanti «Oggetto restituito» in «Richieste ricevute» e «Noleggio senza problemi» in «Richieste inviate» (criteri 1-5, 8, 11, 12): attivi solo quando il servizio lo permette, finestra di conferma con le domande esatte dei criteri, «Conferma registrata» solo dopo il salvataggio, chi ha già confermato nella colonna dello stato, messaggio se il noleggio non è pagato, date di cauzione e versamento a noleggio concluso; più i 3 test del criterio 12 rimasti dalla #204 | MyRequestsController (`noProblemsButton`, etichetta verde `doneLabel`, `confirmEnd()` separato da `onNoProblems()` per poterlo testare senza finestre, metodi statici `describeRowStatus`, `showNotPaid`, `confirmNoProblems` e `describePayment` a tre casi: vuoto, «Pagato il … · trattenuto fino alla conclusione», «Cauzione restituita il …» / «Pagamento versato il …»), ReceivedRequestsController (`returnedButton`, `confirmReturned`, stessi testi richiamati da MyRequestsController), richieste.fxml e richieste-ricevute.fxml; MyRequestsPaymentTest (+10 test headless) e ReceivedRequestsScreenTest (+4); servizio non toccato | `./mvnw test` eseguito in locale sul Mac, verde (983 test con la #203, 999 insieme ai test della #204, quindi i due branch non si ostacolano); funzionamento provato anche a mano nell'app con la Xbox Series X dei dati demo: Mario Rossi conferma «Oggetto restituito» e la riga diventa «Confermata · Confermato dal proprietario», poi Luca Colombo conferma «Noleggio senza problemi» e la riga diventa «Conclusa» con «Cauzione restituita il …» per lui e «Pagamento versato il …» per Mario; data fissata nei test con `ReflectionTestUtils`, così il testo atteso non dipende dal giorno; PR #91 rivista e unita da Valdis |
| Sprint 4 | 17/12/2026 | Andrea Molle | Claude | Issue #225 | Capire perché sul mio Mac l'app non partiva: con MySQL in Docker Hibernate dava «No database selected», con il profilo h2 JavaFX si chiudeva con un errore sulla lista degli schermi vuota | Diagnosi di Claude sul mio Mac: con MySQL l'URL del database nella mia copia locale di `application.properties` aveva perso il nome del database (rimesso a posto solo in locale, su `main` era già giusto); con h2 Spring Boot avvia l'applicazione in modalità headless e su macOS JavaFX non trova lo schermo. Claude ha proposto una sola riga, `.headless(false)` nell'avvio di Spring in PersistenceBootstrap, e l'ho accettata | Claude ha avviato l'app sul mio Mac con il profilo h2 e con MySQL in Docker: prima si chiudeva, dopo parte; `./mvnw test` eseguito in locale, verde; issue aperta su Taiga; PR #100 rivista e unita da Tommaso |
| Sprint 4 | 18/12/2026 | Andrea Molle | Claude | Issue #226 | Due problemi che avevo notato: un noleggiatore poteva mandare più richieste con le stesse date per lo stesso oggetto (con date diverse sì, con le stesse no), e il timore che il noleggiatore potesse cambiare da solo il prezzo concordato; chiesto quanto codice servisse, nello stile del professore e senza appesantire lo studio | Proposta di Claude, accettata: `BookingRepository.existsByItemIdAndRenterIdAndStartDateAndEndDateAndStatus` (query derivata dal nome), costante «Hai già inviato una richiesta per queste date» e un `if` nella transazione di `request()`; il controllo guarda solo le richieste «In attesa», così dopo un rifiuto si può richiedere di nuovo (comportamento che mi sono fatto confermare); BookingRulesH2Test (+3 test) | `./mvnw test` eseguito in locale, verde (1150 test); test su H2: stesse date rifiutate, date diverse accettate, stesse date di nuovo ammesse dopo un rifiuto; sul prezzo concordato Claude ha verificato nel codice che lo imposta solo il proprietario in «Accetta» e che il pagamento usa il totale salvato, quindi nessuna modifica; issue aperta su Taiga con la soluzione proposta; PR #101 rivista e unita da Tommaso |
| Sprint 4 | 20/12/2026 | Andrea Molle | Claude | Storia #160 · Task #227 | Completare la task delle recensioni nei dati dimostrativi, senza consegnare i miei commenti personali di studio | `demo_data/recensioni.csv` nuovo (20 recensioni: oggetto, noleggiatore, autore, voto, commento), 10 noleggi conclusi in più in prenotazioni.csv con i loro periodi in disponibilita.csv, `loadReviews` in CaricatoreDatiDemo (noleggio cercato fra i conclusi con oggetto e noleggiatore, data della recensione la sera dell'ultimo giorno); alcuni profili lasciati senza recensioni e alcuni noleggi lasciati da recensire, per la prova a mano; test aggiornati (CaricatoreDatiDemoTest, DemoDataSecondLaunchTest, SearchServiceH2Test, ReviewDemoRentalTest) | `./mvnw test` eseguito in locale, verde (1170 test); funzionamento provato anche a mano nell'app; emerso che `@DataJpaTest` esegue anche il caricatore dei dati demo, quindi i test che svuotano il database devono cancellare prima le recensioni; PR #105 rivista e unita da Valdis |
| Sprint 4 | 20/12–21/12/2026 | Andrea Molle | Claude | Storia #160 · Task #228 | Sezione «Le mie recensioni» in «Il mio profilo», come appare nei profili degli altri utenti, sotto il nome, con altezza fissa e scorrimento (anche con 100 recensioni deve occupare lo stesso spazio) e sotto le schede già presenti; chiesto anche in quale storia di Taiga metterla | profilo.fxml (ScrollPane alto 120 px; Claude l'ha messo nella stessa parte del nome perché con una scheda in più la tabella «I miei annunci» si riduceva a una riga), `ProfileController.showMyReviews` chiamato da `Navigator.openProfile` (costruttore invariato, perché lo usano altri test), riuso del metodo che disegna le recensioni in PublicProfileController; ProfileScreenTest (+2 test), MyChatsScreenTest (ReviewService finto, altrimenti due test fallivano) | `./mvnw test` eseguito in locale, verde (1171 test); funzionamento provato anche a mano nell'app; task aggiunta alla storia #160 su consiglio di Claude; PR #106 rivista e unita da Valdis |
| Sprint 4 | 21/12/2026 | Andrea Molle | Claude | Enhancement #229 | «I miei annunci» con le schede con miniatura di «Annunci attivi» dei profili degli altri utenti, senza stravolgere la struttura esistente; doppio clic su una richiesta inviata o ricevuta per aprire l'oggetto, come da «I miei annunci» | ProfileController (FlowPane di ItemCard in uno ScrollPane, un clic seleziona la scheda e attiva «Modifica» ed «Elimina», doppio clic apre l'annuncio, data «Pubblicato il» sulla scheda), `Forms.onDoubleClick` usato da tutte e due le tabelle delle richieste, MyRequestsController e ReceivedRequestsController, profilo.fxml e stile.css (bordo della scheda selezionata); test aggiornati (ProfileScreenTest, DeleteListingScreenTest, EditListingScreenTest) e un test del doppio clic in MyRequestsPaymentTest e ReceivedRequestsScreenTest | `./mvnw test` eseguito in locale, verde (1173 test); funzionamento provato anche a mano nell'app; prima di creare il branch ho chiesto di controllare che le PR precedenti fossero su `main`, per evitare conflitti; PR #107 rivista e unita da Valdis |
| Sprint 4 | 22/12/2026 | Andrea Molle | Claude | Refactoring | Togliere il costruttore a 6 parametri di SearchFilters, che avevo notato essere usato solo dai test, su un branch nuovo senza consegnare i miei commenti personali; lasciato apposta SearchServiceFiltersTest, che doveva eliminare Tommaso | SearchFilters (-10 righe); test passati al costruttore completo, con `null` per «nessun prezzo minimo» (ItemFilterQueryTest, SearchServiceTest, SearchServiceFiltersTest, ListingDeletionH2Test); tolto il test del vecchio costruttore in SearchServiceMinPriceTest | `./mvnw test` eseguito in locale, verde (1208 test); l'app usa solo il costruttore completo, quindi il comportamento non cambia; PR #116 rivista e unita da Tommaso |
| Sprint 4 | 22/12/2026 | Andrea Molle | Claude | Refactoring | Per sei punti deboli che avevo annotato in vista dell'orale, sapere quante righe costerebbe correggerli e se ne vale la pena; poi togliere i metodi non usati, su un branch separato dai miei commenti | Valutazione di Claude sul codice di `main`, con prove: sul `catch` delle letture il difetto non c'era (spento un MySQL vero ad app aperta, compare «Servizio non disponibile»). Dei sei punti ho scelto di correggere solo i metodi non usati, togliendo `AvailabilityService.isAvailable()` e `BookingService.bookedPeriods()`, chiamati solo dai test, la query di BookingRepository usata solo da `bookedPeriods()` e i loro test (32 righe in meno, 5 file) | `./mvnw test` eseguito in locale, verde (1208 test); i controlli delle prenotazioni usano ancora `covers()` ed `existsOverlapping()`, quindi l'app si comporta come prima; PR #117 rivista e unita da Tommaso |
| Sprint 4 | 22/12/2026 | Andrea Molle | Claude | Correzione | Errore trovato provando l'app con MySQL: doppio clic su una richiesta nel profilo → LazyInitializationException sulla categoria dell'oggetto; ho mandato lo stack trace e chiesto come risolverlo, e se una mia correzione di qualche giorno prima fosse andata persa | Claude ha verificato che una correzione precedente per questo errore non era mai esistita (quella dei giorni prima riguardava le classi FXML su macOS) e ha trovato la causa: gli `@EntityGraph` delle due query delle richieste in BookingRepository non comprendevano `item.category`, e con un grafo esplicito quello che manca non viene caricato prima che la sessione si chiuda; aggiunti `item.category` e `item.owner.city` ai due grafi; un test nuovo in BookingRulesH2Test, proposto da Claude | Il test nuovo su H2 fallisce con la stessa LazyInitializationException senza la correzione e passa con la correzione; i test delle schermate non se ne accorgevano perché usano servizi finti; `./mvnw test` eseguito in locale, verde (1158 test, dopo la pulizia dei test della PR #118); PR #119 rivista e unita da Tommaso |
| Sprint 4 | 22/12/2026 | Andrea Molle | Claude | Documentazione | Allineare al codice consegnato il README, il modello dei dati e lo script di verifica dello schema su MySQL, togliendo le funzionalità non realizzate | README.md (tolte le funzionalità non realizzate, come annunci sospesi e segnalazioni; descritti filtri, prezzo concordato, fine del noleggio, profili e recensioni; numeri dei dati demo aggiornati), db/data-model.md (stati delle prenotazioni, prezzo concordato, eliminazione da parte dell'amministratore), db/verify-schema-mysql.sql e .md (gli utenti di prova impostano `administrator`, valori attesi con 9 tabelle e 13 chiavi esterne) | Lo script di verifica era rotto dalla colonna `administrator` (INSERT rifiutato): corretto, e Claude l'ha rieseguito su MySQL 8.4 in Docker; nessun codice Java cambiato; PR #121 rivista e unita da Tommaso, PR #122 e #124 in revisione |
| Sprint 4 | 17/12/2026 | Valdis Seghesio | Claude | Storia #154 · Task #200 | Prezzo concordato nella conferma della prenotazione (criteri 3, 4, 6, 7, 9) seguendo il «Cosa fare» della task: `confirm(BigDecimal)` in Booking, nuova `accept(booking, prezzo)` con gli stessi controlli e la stessa `TransactionTemplate` di quella già su `main`, messaggi dei criteri 3 e 4 controllati prima della transazione, `accept(booking)` che usa il prezzo della richiesta, riepilogo della finestra calcolato nel servizio; prima controllato che su `main` e sui branch non ci fosse già e che la #203 di Andrea, che tocca gli stessi file, si unisse senza conflitti | Booking (`confirm(BigDecimal)`: stato, prezzo e totale cambiano insieme, cauzione invariata; regola `isValidAgreedPrice`: maggiore di 0, non sopra il prezzo della richiesta, al massimo due decimali per DECIMAL(8,2)); BookingService (`accept(Booking, BigDecimal)`, `acceptSummary(Booking, BigDecimal)` che restituisce un BookingSummary senza leggere il database, costanti pubbliche «Il prezzo deve essere maggiore di 0», «Il prezzo concordato non può superare quello della richiesta» e, per prezzo vuoto o con tre decimali, «Inserisci un importo in euro, per esempio 12,50» del criterio 5); BookingTest (+9 test), BookingAgreedPriceH2Test (12 test su H2 con commit reale), BookingAgreedPriceSaveFailureTest (3 test con mock) | `./mvnw test` verde (993 test, 24 nuovi); «finito quando» controllato rileggendo dal database prezzo 6,00 × 3 giorni = 18,00 e cauzione 20,00 invariata; il limite è il prezzo della richiesta e non quello attuale dell'annuncio (provato alzando il prezzo dell'annuncio dopo la richiesta); salvataggio fallito simulato con il mock: la richiesta sullo schermo resta «In attesa» con prezzo e totale di prima; codice rotto per prova in tre punti (totale non ricalcolato, `>=` al posto di `>` sul criterio 4, controlli tolti prima della transazione): ogni volta rossi i test giusti, poi codice rimesso com'era |
| Sprint 4 | 17/12/2026 | Valdis Seghesio | Claude | Storia #160 · Task #206 | Entità delle recensioni con i vincoli dei criteri 3 e 6 seguendo il «Cosa fare» della task: tabella `reviews` con prenotazione, autore, destinatario, voto da 1 a 5, commento facoltativo di al massimo 500 caratteri e data; CHECK sul voto, vincolo unico `(booking_id, author_id)`, repository, diagramma ER, modello dei dati e Wiki; prima controllato che su `main` e sui branch non ci fosse già niente sulle recensioni | Review (costruttore che rifiuta voto fuori da 1..5, commento oltre 500 caratteri contati come MySQL, autore e destinatario che non sono noleggiatore e proprietario della prenotazione; commento vuoto salvato come null; `isValidRating` e `isValidComment` pubblici per il servizio della #207; CHECK `ck_reviews_rating` e `ck_reviews_not_self`, UNIQUE `uk_reviews_booking_author`, indice `(recipient_id, created_at)` per il profilo pubblico); ReviewRepository (`existsByBookingIdAndAuthorId` per il criterio 6, `findReceived` dalla più recente, `countByRecipientId`, `averageRating` per il criterio 8); db/er.dot (tabella viola dello Sprint IV, tre relazioni, più le colonne della #203 di Andrea che mancavano in `bookings`), er-diagram.png rigenerato con Graphviz, data-model.md; ReviewTest (18 test) e ReviewRepositoryTest (21 test su H2) | `./mvnw test` verde (1062 test, 39 nuovi); «finito quando» controllato con INSERT scritti in SQL su H2 che aggirano il codice Java: voto 0, 6 e −1, commento di 501 caratteri, seconda recensione dello stesso autore, recensione a sé stessi, prenotazione o autore inesistenti rifiutati dal database, e accanto a ogni rifiuto un caso valido (voti 1 e 5, 500 caratteri, noleggiatore e proprietario che recensiscono la stessa prenotazione); avvio dell'app su H2 provato con AffittaloApplicationTest; regola «solo noleggio concluso» e messaggi lasciati alla #207 |
| Sprint 4 | 17/12/2026 | Valdis Seghesio | Claude | Storia #160 · Task #207 | Servizio delle recensioni con i criteri 1, 2, 4, 5, 6, 7, 8 e 10 seguendo il «Cosa fare» della task: `review(Booking, Integer, String)` con autore l'utente collegato e destinatario l'altra parte, messaggi esatti dei criteri 4-7, salvataggio con la stessa `TransactionTemplate` di BookingService, `canReview` per il pulsante «Recensisci», voto medio ed elenco dalla più recente; prima controllato che il servizio non ci fosse già e che l'entità della #206 sul branch Hal9000 avesse le query necessarie | ReviewService (controlli di voto e commento prima della transazione con `Review.isValidRating` e `isValidComment`; nella transazione prenotazione riletta dal database, utente fra le due parti, stato COMPLETED, `existsByBookingIdAndAuthorId`, `saveAndFlush`; `DataIntegrityViolationException` del vincolo unico tradotta in «Hai già recensito questo noleggio», ogni altro errore del database in `DatabaseUnavailableException`; `canReview` senza query come `canPay`; `averageOf` arrotondato a un decimale HALF_UP, `countOf`, `reviewsOf`, `ratingLineOf` con «4,5 ★ (12 recensioni)», «1 recensione» al singolare e «Nessuna recensione»; costanti pubbliche dei testi, compreso «Recensione pubblicata» per la finestra della #209); ReviewException nuova (checked, come BookingException); ReviewServiceTest (38 test con mock) e ReviewServiceH2Test (5 test su H2 con commit reale) | `./mvnw test` verde (1105 test, 43 nuovi); «finito quando» controllato con un test per ogni regola: voto mancante, 0, 6, −1, estremi 1 e 5, commento di 500 e 501 caratteri, ogni stato diverso da «Conclusa» con `@EnumSource`, seconda recensione della stessa parte, utente estraneo, salvataggio fallito; su H2 le due parti recensiscono una volta ciascuna e lo stato letto è quello del database, non della copia sullo schermo; media (5+4+4)/3 = 4,3 controllata sulla query vera; codice rotto per prova in tre punti (controllo dello stato tolto, arrotondamento HALF_EVEN, vincolo unico non tradotto): ogni volta rossi i test giusti (6, 2 e 1), poi codice rimesso com'era |
| Sprint 4 | 17/12/2026 | Valdis Seghesio | Claude | Storia #160 · Task #208 | Test JUnit delle regole delle recensioni per la Definition of Done («recensione solo a noleggio concluso») seguendo i casi della task, uno per test e nello stesso ordine: noleggio concluso ammesso, non concluso, seconda recensione della stessa parte, voto mancante, voti 0 e 6, commento di 500 e 501 caratteri, media con un decimale, nessuna recensione; prima controllato quali casi coprivano già i test della #207, per non ripeterli con i mock | ReviewRulesH2Test (19 test su H2 attraverso ReviewService con commit reale: noleggi conclusi come nell'app, cioè confermati, pagati e con la fine confermata da entrambe le parti; ogni stato diverso da «Conclusa» costruito con i metodi di Booking dove esistono; fine confermata da una sola parte; l'altra parte che può ancora recensire; commento di 500 caratteri riletto intero dal database; medie 4,333 e 4,25 → 4,3 sulla query vera; media solo delle recensioni ricevute; recensione rifiutata che non conta nel profilo) | `./mvnw test` verde (1124 test, 19 nuovi); accanto a ogni rifiuto controllato che la tabella `reviews` resti vuota; codice rotto per prova in due punti (controllo dello stato tolto, arrotondamento HALF_EVEN): rossi 7 e 1 test, poi codice rimesso com'era |
| Sprint 4 | 17/12/2026 | Valdis Seghesio | Claude | Storia #160 · Task #209 | Interfaccia delle recensioni con i criteri 2, 8, 9 e 10 seguendo il «Cosa fare» della task: «Recensisci» in «Richieste inviate» e in «Richieste ricevute» attivo secondo `ReviewService.canReview` sulla riga selezionata, finestra con 5 stelle (ToggleButton) e commento, voto medio ed elenco delle recensioni nel profilo pubblico; prima controllato che il profilo pubblico si aprisse già dal nome del proprietario (#184 su main) e quali metodi della #207 usare | ReviewController e recensione.fxml nuovi (stelle in un ToggleGroup, la stella scelta e quelle prima piene; ripremendo la stessa nessun voto, così il servizio risponde «Scegli un voto da 1 a 5»; contatore 0/500 che diventa rosso; messaggi del servizio in rosso; «Recensione pubblicata» solo dopo il salvataggio e poi modulo bloccato; titolo «Recensisci il proprietario …» o «… il noleggiatore …»); pulsante «Recensisci» in richieste.fxml e richieste-ricevute.fxml con lo stesso schema di «Paga»; sezione «Recensioni» in profilo-pubblico.fxml con `ratingLineOf` e un riquadro per recensione («★★★★☆ · Nome · gg/mm/aaaa» e commento), errore del database nel suo riquadro; stili in stile.css; Navigator passa ReviewService ai tre controller | `./mvnw test` verde (1139 test, 15 nuovi): ReviewScreensTest (13 test headless con Monocle e ReviewService finto) e ReviewDemoRentalTest (2 test su H2 con i dati demo: sul noleggio «Conclusa» del Kindle noleggiatore e proprietario si recensiscono dalla finestra vera e i due profili mostrano «5,0 ★ (1 recensione)» e «4,0 ★ (1 recensione)», seconda recensione rifiutata); codice rotto per prova in due punti («Recensisci» sempre attivo, «Recensione pubblicata» prima del salvataggio): rossi 1 e 2 test, poi codice rimesso com'era; finestra e profilo guardati in due screenshot |
| Sprint 4 | 18/12/2026 | Tommaso Zerre | Claude | Storia #219 · Task #220 | Campo della foto di profilo in User (criteri 3, 8 e Definition of Done: modello dei dati documentato) seguendo il «Cosa fare» della task, con lo stile del codice esistente: nessuna foto per chi si registra, così vede il segnaposto, e la nuova foto che sostituisce la precedente | User (`byte[] profilePhoto` con `@Lob` e `@Column(name = "profile_photo", length = Length.LONG32)` come `ItemPhoto.data` ma facoltativo, così su MySQL è un LONGBLOB e non un TINYBLOB da 255 byte; il costruttore la lascia null; `getProfilePhoto` e `setProfilePhoto`, che sovrascrive la foto precedente); colonna nullable, quindi aggiunta da `ddl-auto=update` senza toccare le righe esistenti; db/er.dot (riga `profile_photo LONGBLOB (null = no photo)` in `users`), er-diagram.png rigenerato con Graphviz, db/data-model.md (nota dello Sprint IV, vincoli di `users`, scelta «colonna e non tabella», perché un utente ha al massimo una foto) | `./mvnw test` (1170 test) con due test su H2 scritti per la prova, rileggendo l'utente dal database: un nuovo registrato ha la foto null; salvate {1,2,3} e poi {4,5,6,7}, si rilegge solo la seconda; i test della foto consegnati sono quelli della #222 (ProfilePhotoTest) |
| Sprint 4 | 19/12/2026 | Tommaso Zerre | Claude e Gemini | Storia #219 · Task #221 | Cambio della foto di profilo nel servizio (criteri 4-9, 11) seguendo il «Cosa fare» della task, con lo stile del codice esistente: stessi controlli e messaggi delle foto degli annunci («Formato non supportato, usa JPG o PNG», «La foto supera i 5 MB», «Impossibile leggere la foto»), «Foto aggiornata» solo dopo il salvataggio, foto precedente se il salvataggio fallisce; solo la logica, test lasciati alla #222; poi chiesto di dare una foto ai 10 utenti dei dati dimostrativi e, per renderli più realistici, se si potessero usare foto vere | `AuthService.changeProfilePhoto(Path)`: controlli con `PhotoFiles.check`, salvata solo la copia larga 480 px, utente riletto dal database e salvato con `saveAndFlush`, utente collegato aggiornato solo dopo il salvataggio riuscito, `DatabaseUnavailableException` se il database non risponde, `NotLoggedInException` se nessuno è collegato; costante `PHOTO_UPDATED` per l'interfaccia; colonna `foto` in utenti.csv letta da CaricatoreDatiDemo con gli stessi controlli delle foto degli annunci (amministratore senza foto). Per le foto: prima avatar disegnati da Claude con uno script Python; sulla mia domanda delle foto vere Claude ha fatto notare che le licenze di Wikimedia Commons non coprono il diritto all'immagine delle persone ritratte, quindi ho scelto volti generati con Gemini (modello Nano Banana 3), persone che non esistono, solo rinominati da Claude; fonte indicata in foto/CREDITI.md | `./mvnw test` eseguito in locale (1176 test, nessuno rotto dalla colonna nuova di utenti.csv); caricamento dei dati demo con le foto controllato nei test su H2 (nessuna foto rifiutata); foto guardate una per una in un'anteprima prima di abbinarle agli utenti; chiarito che il segnaposto per chi non ha la foto lo mostrerà l'interfaccia, perché nessuna schermata legge ancora la foto; test JUnit consegnati con la #222 |
| Sprint 4 | 19/12/2026 | Tommaso Zerre | Claude | Storia #219 · Task #222 | Test JUnit della foto di profilo per la Definition of Done seguendo i casi della task, nello stesso ordine e con lo stile dei test esistenti: JPG valido salvato come copia larga 480 px, PNG valido ammesso, GIF o PDF, file di 6 MB, file .jpg rovinato, seconda foto che sostituisce la prima, errore nel salvataggio, nessun utente collegato, nuovo utente registrato senza foto, i 10 utenti dei dati dimostrativi con la foto | ProfilePhotoTest (9 test su H2 attraverso il vero AuthService con commit reale, come PhotoRulesTest; file di prova già presenti in src/test/resources/photos, PDF, file di 6 MB e JPG rovinato creati in una cartella temporanea; foto riletta dal database in ogni test; salvataggio fallito simulato con un repository finto che rilegge l'utente vero da H2 e fallisce su `saveAndFlush`); un test in UserRegistrationServiceH2Test (nuovo utente senza foto) e uno in CaricatoreDatiDemoTest (10 foto leggibili larghe 480 px, amministratore senza foto); nessun file di `src/main` toccato | `./mvnw test` eseguito in locale (1187 test, 11 nuovi); accanto a ogni rifiuto controllato che nel database e nell'utente collegato non ci sia nessuna foto; codice rotto per prova in due punti (salvato l'originale invece della copia ridotta, utente collegato aggiornato prima del salvataggio): falliti 3 test, poi codice rimesso com'era |
| Sprint 4 | 21/12/2026 | Tommaso Zerre | Claude | Storia #219 · Task #223 | Foto e pulsante «Cambia foto» in «Il mio profilo» e foto nel profilo pubblico (criteri 1, 2, 3, 4, 9, 10) seguendo il «Cosa fare» della task, con lo stile del codice esistente: foto rotonda di circa 96 × 96 accanto al nome, segnaposto con le iniziali quando la foto manca, scelta di un file JPG o PNG, «Foto aggiornata» solo dopo il salvataggio ed errori nell'etichetta rossa del profilo, stessa foto senza pulsante nel profilo pubblico, test headless con Monocle; dopo la prova a mano chiesto anche di restringere le sezioni del profilo pubblico, perché nelle righe di «Annunci attivi» restava spazio vuoto a destra | profilo.fxml e profilo-pubblico.fxml (ImageView ritagliato con un cerchio e Label delle iniziali nello stesso StackPane; «Cambia foto» con stile «secondario» solo in profilo.fxml); classe «avatar» in stile.css; metodo statico `PublicProfileController.showPhoto`, usato dai due profili, che mostra la foto o le iniziali (anche se i byte salvati non sono un'immagine leggibile) e ritaglia la foto al centro senza deformarla con `ItemCard.topViewport`; in ProfileController `onChangePhoto` con un FileChooser che ha lo stesso filtro di pubblica.fxml, e `changePhoto(Path)` che chiama `AuthService.changeProfilePhoto` e mostra foto e «Foto aggiornata» solo al ritorno del servizio; «Foto aggiornata» in un'etichetta verde sotto la foto, perché quella già presente sta dentro la scheda «I miei annunci» e dalle altre schede non si vedrebbe; sezioni del profilo pubblico larghe 766 px invece di 960, cioè tre schede degli annunci con i margini; ProfilePhotoScreenTest (8 test headless con il vero AuthService intorno a un repository finto), un test in PublicProfileScreenTest e un controllo adattato in ProfileScreenTest; servizio e database non toccati | `./mvnw test` (1184 test, 9 nuovi); salvataggio fallito simulato con il repository finto: messaggio rosso, nessun «Foto aggiornata» e foto precedente sullo schermo; durante il salvataggio il test controlla che lo schermo non sia ancora cambiato; file GIF rifiutato con il messaggio del servizio; righe piene di «Annunci attivi» controllate con la finestra larga 1100 e 900 px; i due profili guardati in screenshot e l'app provata a mano |
| Sprint 4 | 21/12/2026 | Tommaso Zerre | Claude | Issue #230 | Pulsante «Disponibilità» anche in «I miei annunci», accanto a «Modifica» ed «Elimina», con lo stile del codice esistente, perché provando l'app avevo visto che c'era solo nell'elenco principale; poi chiesto se nell'elenco fosse ancora utile, di cercare nel codice i criteri di accettazione collegati e, letta la descrizione della task #108 su Taiga («Pulsante «Disponibilità» nella scheda dell'annuncio, visibile solo se il proprietario è l'utente collegato»), se tenerlo nel dettaglio dei propri annunci; infine toglierlo dall'elenco principale con i test che lo riguardavano, senza scriverne di nuovi | In profilo.fxml il pulsante con stile «secondario» tra «Modifica» ed «Elimina»; in ProfileController `onAvailability` e `setOnOpenAvailability`, sullo schema di «Modifica», con il pulsante attivo solo con una scheda selezionata; Navigator lo collega alla finestra già esistente `openAvailability`, senza duplicarla; un test headless in ProfileScreenTest. Dalla ricerca nel codice: della storia #4 sono citati solo i criteri 3, 4, 5 e 7 (regole e messaggi dei periodi), nessuno sulla posizione del pulsante, e il pulsante era collegato alla storia #4 solo nella scheda di dettaglio (scheda.fxml); per questo ho letto la «scheda dell'annuncio» della #108 come la pagina di dettaglio e lì l'ho tenuto. Dall'elenco tolti il pulsante, i parametri `AuthService` e l'azione dal costruttore di ItemListController e lo stile `.pulsante-scheda`; tolti i due test del pulsante sulla scheda in AvailabilityScreenTest (testo e `isOwner` restano coperti da ContactButtonTest e BookingRequestScreenTest) e adattati al nuovo costruttore CardListScreenTest, ItemListMinPriceScreenTest, OwnerLinkTest e ProfileScreenTest | `./mvnw test` eseguito in locale (1182 test, nessun fallimento); il primo passaggio, con solo il pulsante nuovo, controllato anche da solo con i test delle schermate coinvolte; l'app provata a mano dopo l'aggiunta in «I miei annunci»; i criteri della storia #4 citati nel codice confrontati con la descrizione della task #108 prima di togliere il pulsante dall'elenco |
| Sprint 4 | 22/12/2026 | Tommaso Zerre | Claude | Storia #161 · Task #213 | Pulsante «Elimina» per l'amministratore nella pagina dell'annuncio (criteri 3, 4, 5, 6, 7, 11, 12) seguendo il «Cosa fare» della task, con lo stile del codice esistente: «Elimina» dopo «Richiedi» e «Contatta» solo sugli annunci di altri utenti non già eliminati, stessa conferma di «I miei annunci», «Annuncio eliminato» solo dopo il salvataggio e ritorno all'elenco aggiornato, messaggio d'errore e pagina che resta aperta se il salvataggio fallisce; poi chiesto se l'amministratore vedesse «Elimina» anche sulla scheda di un proprio annuncio | In Navigator il metodo statico `canDeleteAsAdministrator` (amministratore, annuncio non suo e non eliminato) e `deleteFromDetails`, che riusa `Forms.confirm` con `ProfileController.confirmDelete` e `CANNOT_UNDO`, chiama `ListingService.delete` e mostra `Forms.inform` con «Annuncio eliminato»; `detailActions()` non cambia; pulsante con gli stili «secondario» e «pericolo»; MainController rilegge l'elenco e lo mostra (`showItems()` e `showList()`) dopo l'eliminazione; etichetta rossa `formError` in scheda.fxml e in ItemDetailController per `ListingException` e `DatabaseUnavailableException`; AdminDeleteButtonTest (8 test headless con Monocle e servizi finti); README con le istruzioni per l'amministratore. Alla domanda: sui propri annunci l'amministratore vede solo «Disponibilità» e li elimina da «I miei annunci», ma lì `ListingService.delete` applica comunque le regole dell'amministratore (noleggi confermati che non bloccano, richieste annullate invece che rifiutate) | `./mvnw test` eseguito in locale (8 test nuovi, nessun fallimento): «Elimina» presente per l'amministratore e assente per visitatore, altro utente, annuncio proprio e annuncio già eliminato; testo esatto della conferma; con la conferma annullata il servizio non viene chiamato; durante il salvataggio il test controlla che «Annuncio eliminato» non sia ancora comparso; dopo l'eliminazione l'elenco viene riletto e mostrato; con il rifiuto del servizio e con il database spento il messaggio compare e la pagina resta aperta; servizio e regole dell'eliminazione non toccati, già coperti da AdminListingDeletionH2Test (#212) |
| Sprint 4 | 22/12/2026 | Tommaso Zerre | Claude | Storia #161 · Task #231 | Togliere dal servizio annunci l'elenco per la schermata «Amministrazione», che non si fa più, seguendo il «Cosa fare» della task: `allListings()`, la costante `ADMINISTRATORS_ONLY`, la query del repository, i test collegati e i commenti che citano la schermata, senza toccare `delete()` | Tolti `ListingService.allListings()` e `ADMINISTRATORS_ONLY`, `ItemRepository.findByStatusNotOrderByPublishedAtDescIdDesc`, in AdminListingDeletionH2Test il gruppo `AllListings` (3 test), `normalUserCannotListEverything` e i metodi di supporto rimasti inutilizzati (`publishedAt`, `assertDoesNotRefuse`, `ids`) con i loro import; restano 8 test; aggiornati i commenti di User e stile.css e titolo e descrizione di AdminListingDeletionH2Test | Ricerca nel codice prima di togliere: `allListings()` era usato solo dai test da eliminare; dopo, nessun riferimento rimasto ad `allListings`, `ADMINISTRATORS_ONLY` o «Amministrazione»; `./mvnw test` eseguito in locale (1164 test, nessun fallimento; AdminListingDeletionH2Test con 8 test); il totale sceso di 9 test |

---

## Dettaglio per membro

### Tommaso Zerre (Gemini nello Sprint 1, Claude a partire dallo Sprint 2)

**Sprint 1 (#86).** Ho chiesto a Gemini un `docker-compose.yml` per MySQL sul modello di
quello del corso, adattato ad Affittalo_G03 e con i commenti in inglese: immagine `mysql:8.4`,
un volume per i dati, un healthcheck e le variabili lette dall'ambiente con valori di ripiego.
Il file dell'AI non l'ho caricato così com'era: ho cambiato le credenziali predefinite e ho reso
dinamico l'healthcheck (`-p$$MYSQL_ROOT_PASSWORD` invece della password scritta nel comando). Mi
sono fatto spiegare perché il container partisse anche senza `.env`, per capire la sintassi
`${VAR:-default}` invece di usarla senza saperla spiegare. Prima del primo commit ho chiesto se
`.env` e docker-compose si potessero mettere su GitHub: il `.env` è finito in `.gitignore` e
abbiamo caricato solo un `.env.example` senza segreti, a cui ho aggiunto commenti miei su chi
legge il file, su come cambiare porta e su `docker compose down -v`. Ho avviato il container con
`docker compose` e funzionava. Sulla stessa task Andrea ha poi fatto leggere all'app porta, utente
e password da `.env`, che prima aveva la porta fissa a 3306.

**Sprint 1 (#88).** Ho chiesto un `README.md` per GitHub con le funzionalità dell'app e i comandi
di avvio presi dal LEGGIMI. Prima del commit l'ho fatto tradurre in inglese e riordinare, con la
sezione del team in cima.

**Sprint 2 (#136).** Ho chiesto di aggiungere al servizio di pubblicazione del #68 i controlli
e il salvataggio delle foto (criteri 2, 3, 4, 7, 8 e 11 della storia #128), seguendo la struttura
del codice già presente. `PublishRequest` ha ora una lista di foto, in cui la posizione è l'indice
e la prima è la copertina; `InvalidListingDataException` ha il nuovo campo `PHOTOS`. I controlli
su ogni file sono in una classe nuova, `PhotoFiles`, visibile solo nel pacchetto `service`:
estensione, peso massimo di 5 MB letto prima di caricare il file, contenuto riconosciuto dai primi
byte (così un file rinominato .jpg non passa) e immagine leggibile, ognuno con il messaggio esatto
dei criteri. Mi sono fatto spiegare la differenza tra «Formato non supportato» (GIF o BMP) e
«Impossibile leggere la foto» (un file che non è un'immagine). Per ogni foto si salvano sia
l'originale sia una miniatura da 120 px: l'elenco mostra solo quella della copertina, ma la colonna
è `NOT NULL` e così ogni foto è già pronta se in futuro diventa copertina. `ListingService.publish`
controlla prima il numero di foto (da 1 a 5), legge i file fuori dalla transazione e poi salva
annuncio e foto nella stessa transazione: se il salvataggio di una foto fallisce, l'annuncio non
resta nel database (provato su H2). `PublishController` per ora passa una lista vuota, perché il
pulsante «Aggiungi foto» è di un'altra task.

**Sprint 2 (#100).** Per la storia #96 ho chiesto di verificare a livello di database i vincoli
delle tabelle `availabilities` e `bookings` create da Valdis nel #99, mantenendo lo stile della
verifica del #83 di Giulia. In `SchemaConstraintsTest` ho fatto aggiungere quattro test che
scrivono le righe in SQL nativo, aggirando i costruttori Java: una disponibilità e una
prenotazione valide (per provare che gli inserimenti in sé funzionano), una disponibilità che
finisce prima di iniziare, una prenotazione con uno stato che non è uno dei sei previsti e una
prenotazione di un oggetto inesistente. Gli stessi tre casi sono stati aggiunti allo script
`db/verify-schema-mysql.sql` (7f–7h, dentro la transazione chiusa da `ROLLBACK`), con una nuova
sezione 8 che controlla con `SHOW INDEX` i due indici su (oggetto, inizio, fine). Nello script i
valori attesi descrivevano ancora le quattro tabelle dello Sprint 1: li ho fatti aggiornare alle
sette tabelle attuali, insieme alla tabella di controllo in `verify-schema-mysql.md`. Il codice di
produzione non è stato toccato. Per essere sicuro che il test serva ho fatto togliere per prova il
CHECK sulle date di `Availability`: il test diventa rosso, poi il codice è stato rimesso com'era.
Su MySQL in Docker i tre inserimenti sono rifiutati (3819, 3819 e 1452) e i due indici compaiono.

**Sprint 2 (#102).** Per la storia #97 ho chiesto prima solo la parte grafica della scheda
dell'annuncio, lasciando l'apertura e la chiusura a un'altra task: `scheda.fxml` e
`ItemDetailController` mostrano titolo, descrizione, categoria, città, prezzo al giorno, cauzione,
proprietario e data di pubblicazione. Gli importi usano lo stesso formato in euro delle schede
dell'elenco (`ItemCard.formatEuro`) e la data lo stesso formato della schermata delle
disponibilità; un annuncio senza descrizione, o con solo spazi, mostra «Nessuna descrizione». Il
controller riceve solo l'`Item`, senza servizi e senza utente collegato, ed è per questo che la
scheda si apre anche senza accesso. I quattro dati principali sono in una griglia (`GridPane`) a
due colonne: mi sono fatto spiegare cos'è e ho deciso di tenerla. In fondo c'è un `actionBox` vuoto
per i pulsanti «Disponibilità» (#4) e «Richiedi» (#14). In `stile.css` ci sono tre stili nuovi.
Prima del commit ho chiesto un'anteprima della scheda come immagine, con e senza descrizione,
generata da un programma fuori dal progetto, per vedere com'era senza modificare il codice.

**Sprint 2 (#103).** Poi ho chiesto di collegare la scheda all'elenco, senza scrivere classi di
test perché spettano a un collega. Il clic su una scheda dell'elenco mostra la scheda di
quell'annuncio al centro della finestra principale, al posto dell'elenco
(`Navigator.openItemDetail`, collegato a `setOnItemSelected` in `MainController`). Il pulsante
«Torna all'elenco» rimette lo stesso nodo dell'elenco senza ricaricarlo, così categoria, città e
scorrimento restano come li avevo lasciati. Siccome la scheda non era più una finestra a parte,
l'aspetto del #102 è cambiato: il riquadro è centrato, largo al massimo 640 px, dentro uno
`ScrollPane` per le descrizioni lunghe. Il percorso è stato provato sulla finestra principale vera
senza utente collegato: con «Fai da te» e «Cassino (FR)» scelti, clic sulla prima scheda e ritorno
con i due filtri ancora selezionati.

**Sprint 2 (#146).** Per la storia #145 ho chiesto una finestra modale riutilizzabile che invita
ad accedere o a registrarsi: `invito-accesso.fxml` e `LoginInviteController` ricevono il messaggio
da mostrare e hanno i pulsanti «Accedi» e «Registrati», che chiudono la finestra e ricordano la
scelta; chiudendo con la X non cambia nulla. `Navigator.openLoginInvite` apre la finestra e poi
mostra la schermata di accesso o di registrazione. «Pubblica annuncio» non è più disattivato
senza accesso: senza utente apre l'invito con «Solo gli utenti registrati possono pubblicare un
annuncio», con l'utente apre il modulo. Nella prima versione «Richiedi» era rimasto disattivato,
perché l'AI aveva lasciato il criterio 3 alla #14: l'ho scoperto provando l'app a mano e ho chiesto
di collegarlo. Ora anche «Richiedi» è sempre attivo e senza accesso apre la stessa finestra con
«Solo gli utenti registrati possono richiedere un noleggio»; l'accesso è controllato al momento
del clic. Sono stati tolti i suggerimenti dei due pulsanti disattivati e la costante `LOGIN_HINT`,
e aggiornati i commenti che parlavano ancora dei pulsanti disattivati. Un limite che conosco: dopo
l'accesso dall'invito l'app torna all'elenco, quindi per premere «Richiedi» bisogna riaprire
l'annuncio.

**Sprint 2 (#125).** Per la storia #14 (criterio 10) ho chiesto la sezione «Le mie richieste»,
sul modello della scheda del #103. Il pulsante nella barra in alto compare solo con l'accesso,
come «Esci», e la sezione prende il posto dell'elenco con «Torna all'elenco»
(`Navigator.openMyRequests`). `richieste.fxml` e `MyRequestsController` mostrano una tabella con
oggetto, date del noleggio, totale da pagare e stato con l'etichetta italiana di `BookingStatus`
(«In attesa», «Confermata», …). Le righe vengono da `BookingService.myBookings()`, che c'era già:
solo le richieste dell'utente collegato, dalla più recente. Le colonne non si possono riordinare,
così l'ordine resta quello del servizio. Senza richieste compare «Non hai ancora inviato
richieste», e a database non raggiungibile il solito riquadro rosso. Il «Totale da pagare»
comprende la cauzione, come nel riepilogo della schermata di richiesta (#124); se il team lo vuole
senza cauzione basta cambiare una riga in `MyRequestsController.totalToPay`.

**Sprint 3 (#180).** Per la storia #159 ho chiesto solo la logica dell'eliminazione di un annuncio,
lasciando parte grafica e test ad altre task. `ListingService.delete` rilegge l'annuncio dentro una
transazione, lo permette solo al proprietario, lo rifiuta se ci sono noleggi confermati e porta a
«Rifiutata» le richieste «In attesa». Ho fatto togliere il messaggio «Accedi per eliminare un
annuncio», perché la scheda «I miei annunci» si vede solo dopo l'accesso. Mi sono fatto spiegare
cosa resta nel database: l'eliminazione è solo logica (stato `DELETED`), così le prenotazioni
continuano a funzionare. Ho chiesto se un annuncio senza prenotazioni si potesse cancellare davvero;
l'AI lo ha sconsigliato e ho lasciato il codice com'era. Il blocco vale anche per i noleggi «In
corso», che la task non nomina ma che non sono ancora conclusi. In questa task la verifica è stata
la compilazione, test esistenti compresi (`./mvnw test`).

**Sprint 3 (#181).** Ho chiesto i test JUnit con i sei casi della task. `ListingDeletionH2Test` ha
15 test su H2: i sei casi nell'ordine della task più i casi limite, tra cui un errore del database
che deve annullare tutto. Si usa H2 e non i mock perché sono le query a decidere quali prenotazioni
bloccano e cosa trova la ricerca. I test previsti sono stati superati con successo (860 test) e,
rompendo per prova il codice in sei punti in una copia temporanea, ogni volta i test sono falliti.
Ho chiesto se andassero riscritti per MySQL: no, il servizio è lo stesso. È però emerso
che un database MySQL creato prima dello stato `DELETED` può rifiutare l'eliminazione per il vecchio
CHECK, da controllare con `SHOW CREATE TABLE items`.

**Sprint 3 (#182).** Ho chiesto il pulsante «Elimina» in «I miei annunci», con conferma, il
messaggio «Annuncio eliminato» solo dopo il salvataggio e l'annuncio invariato se il salvataggio
fallisce. L'AI mi ha segnalato che l'annuncio eliminato restava nell'elenco principale fino alla
rilettura successiva: ho chiesto di farlo sparire subito, mantenendo i filtri. Poi ho chiesto di
rendere pulsante e finestre coerenti con lo stile dell'app: le regole stanno in `Forms.applyStyle` e
`stile.css`, quindi valgono anche per le altre finestre di conferma e di avviso. Guardando le
immagini delle schermate generate dal codice, l'AI ha trovato e corretto i pulsanti schiacciati in
una finestra bassa. I test previsti sono stati superati con successo (884 test).

**Sprint 3 (#190, #191).** Per la storia #153 ho chiesto prima il servizio (`myChats()` e
`markAsRead`), senza classi di test, e poi i test con i cinque casi della #191. La #190 non citava
il taglio dell'ultimo messaggio a 50 caratteri, richiesto invece dalla #191: è stato aggiunto in
`MessageService`. Ho chiesto anche di aggiungere «…» ai testi tagliati, che la task non prevede ma
che aiuta chi legge l'elenco. Le classi di test sono due: `ChatListH2Test` per i casi che dipendono
dalle query e `ChatListTest`, con i mock, per il resto. I test previsti sono stati superati con
successo (925 test). Le query nuove durante queste task sono state provate solo su H2.

**Sprint 3 (#192).** Ho chiesto la scheda «Messaggi» in «Il mio profilo»: una riga per chat con
nome, ultimo messaggio e data, in grassetto con il numero dei non letti, doppio clic per aprire la
chat e rispondere, «Non hai ancora messaggi» se è vuota. Il contenuto sta in `messaggi.fxml` e
`MyChatsController`. L'AI ha anche corretto `Navigator.openChat`, che con la finestra già aperta
perdeva l'azione da eseguire alla chiusura. Provando l'app a mano le funzionalità della scheda
andavano, ma nella finestra della chat l'elenco dei messaggi non scorreva bene. Ho chiesto prima di
spiegarmi la causa senza toccare il codice: la larghezza del testo era legata a quella della cella,
che vale 0 quando la `ListView` la misura, e le celle risultavano molto più alte del vero. Il
difetto veniva dalla #188 e non dalla nuova scheda. Ho poi chiesto la correzione: ora la larghezza
dipende da quella della lista, e due test nuovi in `ChatScreenTest`, che aprono davvero la finestra,
falliscono con la vecchia riga. Ho chiesto anche due chiarimenti: i 6 px che possono mancare in
fondo quando l'ultimo messaggio è molto lungo e gli altri brevi, e la barra che cambia dimensione
scorrendo, che è il comportamento normale della `ListView`. I test previsti sono stati superati con
successo (969 test).

**Sprint 4 (#220).** Per la storia #219 ho chiesto il campo della foto di profilo in `User`, con due
requisiti: chi si registra non ha foto e vede il segnaposto, e la nuova foto sostituisce la
precedente. `profilePhoto` è facoltativo e usa lo stesso tipo di colonna di `ItemPhoto.data`, così
su MySQL è un LONGBLOB e `ddl-auto=update` lo aggiunge senza toccare le righe esistenti. È una
colonna di `users` e non una tabella a parte, perché ogni utente ha al massimo una foto. Sono stati
aggiornati anche `db/er.dot`, l'immagine del diagramma e `db/data-model.md`. Claude ha provato i due
requisiti con due test su H2 (1170 test superati con successo); i test consegnati sulla foto sono
poi quelli della #222.

**Sprint 4 (#221).** Ho chiesto solo la logica del cambio foto, con i messaggi dei criteri e senza
nuove classi di test. `AuthService.changeProfilePhoto` controlla il file con `PhotoFiles`, come per
le foto degli annunci, salva solo la copia larga 480 px e aggiorna l'utente collegato solo dopo il
salvataggio: se il database non risponde resta la foto precedente. Poi ho fatto aggiungere le foto
ai 10 utenti dei dati dimostrativi (l'amministratore resta senza). I primi erano avatar disegnati da
uno script; quando ho chiesto foto vere, l'AI mi ha fatto notare che la licenza di un'immagine non
copre il diritto della persona ritratta e mi ha consigliato foto senza volti riconoscibili. Ho
scelto invece volti di persone inesistenti: li ho generati con Gemini (Nano Banana 3), Claude li ha
solo rinominati e ha indicato la fonte in `foto/CREDITI.md`. Con la colonna nuova in `utenti.csv`,
un primo script aveva rovinato i fine riga e dato una foto anche all'amministratore; l'errore è
stato corretto subito. I test esistenti, che caricano anche i dati demo, sono passati (1176).

**Sprint 4 (#222).** Ho chiesto i test JUnit con i casi della task. `ProfilePhotoTest` ha 9 test su
H2 con il vero `AuthService`: JPG e PNG validi, formati non ammessi, file troppo grande o rovinato,
sostituzione della foto, salvataggio fallito e nessun utente collegato. Altri due test controllano
che un nuovo registrato non abbia la foto e che i 10 utenti demo ce l'abbiano. Il totale è salito a
1187 test, tutti superati con successo. Rompendo per prova `AuthService` in due punti sono falliti 3
test, poi il codice è stato rimesso com'era.

**Sprint 4 (#223).** Ho chiesto la parte grafica: in «Il mio profilo» la foto rotonda accanto al
nome, le iniziali se manca e «Cambia foto»; nel profilo pubblico la stessa foto senza pulsante.
«Foto aggiornata» compare solo dopo il salvataggio, e il metodo che mostra foto o iniziali è uno
solo per le due schermate. Provando l'app ho visto che nel profilo pubblico le righe di «Annunci
attivi» lasciavano spazio vuoto a destra: ho fatto portare tutte le sezioni da 960 a 766 px, la
misura di tre schede. La suite completa è passata prima di questa modifica (1183 test, 1 saltato);
dopo sono stati rilanciati solo i test dell'interfaccia, compreso quello nuovo sulle righe piene.

**Sprint 4 (Issue #230).** Provando l'app ho notato che «Disponibilità» c'era nell'elenco principale
ma non in «I miei annunci», e l'ho fatto aggiungere accanto a «Modifica» ed «Elimina». Poi ho
chiesto se nell'elenco servisse ancora. Prima di decidere ho fatto cercare nel codice i criteri
collegati e ho riportato la descrizione della task #108, che vuole il pulsante nella «scheda
dell'annuncio». L'abbiamo intesa come la pagina di dettaglio, anche se «scheda» può indicare pure il
riquadro nell'elenco: lì il pulsante è rimasto, mentre dall'elenco l'ho fatto togliere, con i test
che lo riguardavano e senza scriverne di nuovi. Alla fine i test erano 1182, tutti superati senza
problemi.

**Sprint 4 (#213).** Per la storia #161 ho chiesto «Elimina» nella pagina di un annuncio altrui,
visibile solo all'amministratore, con la stessa conferma di «I miei annunci». «Annuncio eliminato»
compare solo dopo il salvataggio, poi si torna all'elenco aggiornato; se il salvataggio fallisce la
pagina resta aperta con il messaggio d'errore. Ho chiesto se sulla scheda di un proprio annuncio
l'amministratore vedesse il pulsante: no, lo elimina da «I miei annunci», dove però
`ListingService.delete` applica comunque le regole dell'amministratore, per esempio i noleggi
confermati non bloccano. L'ho lasciato così. Gli 8 test nuovi e il resto della suite sono passati
(1173 test).

**Sprint 4 (#231).** La schermata «Amministrazione» non si fa più, quindi ho chiesto di togliere il
codice che serviva solo a lei: `allListings()`, il suo messaggio, la query del repository e i test,
senza toccare `delete()`. I test sono scesi da 1173 a 1164, 9 in meno anche se la task ne toglieva
4: l'AI ha controllato e gli altri 5 venivano da una classe già cancellata dal repository, ma ancora
compilata in `target/`.

### Giulia Coletta (Claude)

**Sprint 1: cosa ho chiesto.** Il diagramma ER e il modello dei dati (#81), le entità City, Item e
Category con i repository (#63, #67), il servizio di accesso con BCrypt (#77), gli errori
della registrazione con i messaggi dei criteri (#66) e la verifica dei vincoli dello schema (#83).

**Sprint 1: come ho verificato.** Ogni entità ha i suoi test (CityTest, CityRepositoryTest, ItemTest,
ItemRepositoryTest); i vincoli dello schema sono controllati da SchemaConstraintsTest su H2
e da uno script su MySQL in Docker. I messaggi d'errore sono quelli esatti dei criteri
(«Email o password errate», «Email non valida», «Email già in uso», «Almeno 8 caratteri»).

**Sprint 1: dopo l'AI.** Il codice generato l'ho fatto ripulire dai commenti e l'ho consegnato con PR mie. Sulle
entità e sul servizio di accesso il team ha poi continuato a lavorare: la query di filtro
del #72 è costruita su Item e Category, e AuthService è coperto dai 22 test del #78.

**Sprint 3: cosa ho chiesto.** Nello Sprint 3 ho usato Claude su tutte le mie task. Per la storia
#151 (richieste ricevute) le query delle richieste ricevute e delle richieste in attesa sovrapposte
(#173), accetta e rifiuta nel servizio delle prenotazioni (#174) e i loro test (#175). Poi i test
della schermata «Il mio profilo» (#172) e del profilo pubblico (#185), il diagramma ER aggiornato con
i messaggi (#165) e il modulo di pubblicazione in modalità modifica (#179). Per ogni task ho
allegato la user story con i criteri aggiornati su Taiga e ho chiesto codice leggibile, con commenti
che spiegano il funzionamento, sullo stile delle esercitazioni del corso. Prima di ogni task ho chiesto
di controllare lo stato di `main`, per sapere se dipendeva da codice dei compagni non ancora unito, e
cosa c'era già nei test esistenti, per scrivere solo quello che mancava.

**Sprint 3: come ho verificato.**
- `./mvnw test` eseguito in locale a ogni task prima del commit: 867 test con la #185, 868 con la
  #172, 877 con la #175, 921 con la #179. La #165 non tocca codice Java.
- Ogni task l'ho provata anche a mano nell'app: la scheda «Richieste ricevute» con accetta e
  rifiuta, il profilo aperto dal nome in alto e il ritorno all'elenco con i filtri, il profilo
  pubblico senza accesso, la modifica di un annuncio con «Salva modifiche» e con «Annulla».
- Per le query della #173 e per i test della #175 ho voluto H2 e non i mock: quali richieste si
  sovrappongono lo decide la query, e con un mock la risposta l'avrei scritta io nel test. Nella #175
  la transazione del test è spenta, così ogni controllo rilegge lo stato salvato davvero.
- I messaggi d'errore della #174 li ho confrontati parola per parola con i criteri, e nei test della
  #175 sono scritti per intero, così un testo cambiato per sbaglio fa fallire il test.
- Per la #172 e la #185 ho prima fatto una tabella criterio per criterio con i test che c'erano già:
  per ogni criterio sapevo se era coperto, coperto a metà o non ancora testabile.
- Nella #185 il test su H2 mette apposta l'annuncio sospeso e quello eliminato come i più recenti: se
  il filtro sullo stato non funzionasse comparirebbero in cima e il test fallirebbe.
- Per la #165 i nomi delle colonne nel diagramma li ho fatti prendere dalle classi Java su `main`
  (`Message`, `ItemStatus`, `Booking`) e non dalla descrizione della task.
- Ogni PR è stata rivista e unita da un compagno: Andrea per la #173 e la #174, Tommaso per la #172,
  la #175 e la #185, Pier Paolo per la #165 e la #179.

**Sprint 3: cosa ho cambiato rispetto alla proposta dell'AI.**
- Non ho applicato patch: ho ricevuto i file completi, li ho letti e ho fatto io commit e push, un
  branch e una PR per task, aggiungendo con `git add` solo i file della task.
- Nella #174 `reject()` di `Booking` permette solo il passaggio da «In attesa» a «Rifiutata», come
  `confirm()`, invece di un setter libero dello stato. Accettazione e rifiuto delle altre richieste
  sovrapposte stanno nella stessa transazione, scritta con il `TransactionTemplate` già usato in
  `request()`, così un errore non lascia metà delle richieste cambiate.
- Sempre nella #174 il servizio rilegge la richiesta dal database prima di accettarla o rifiutarla:
  se nel frattempo è cambiata, compare «Questa richiesta non è più in attesa» invece di sovrascriverla.
- Nella #172 e nella #185 non ho riscritto i test esistenti: due test nuovi nella #172, un test nuovo
  e un test esteso nella #185, nessun file nuovo. I criteri che dipendevano da task non ancora unite
  (7 e 8 della #172 con la #171, 1 e 8 della #185 con la #184) li ho lasciati a quelle task invece di
  scrivere test che sarebbero stati rossi o codice che non era mio.
- Nella #165 il diagramma diceva che anche le richieste «In attesa» bloccano le date, mentre il codice
  blocca solo le confermate e quelle in corso: ho chiesto di correggere il testo per farlo coincidere
  con `BookingService.BLOCKING_STATUSES`, perché più utenti devono poter chiedere gli stessi giorni.
  Il PNG l'ho fatto rigenerare da `er.dot` invece di modificarlo a mano.
- Nella #179 ho tenuto un solo controller per pubblicare e modificare, con l'annuncio facoltativo nel
  costruttore: il modulo è identico e due controller avrebbero duplicato campi, controlli e messaggi.
  Le foto già salvate (byte nel database) vengono copiate in file temporanei, così il servizio della
  #177 le tratta come tutte le altre senza essere modificato.

### Pier Paolo Caramadre (Claude)

**Cosa ho chiesto.** Lo scheletro della GUI JavaFX nello stile del Lab 04 (#85), le
schermate di accesso (#76), registrazione (#62) e pubblicazione (#70).

**Come ho verificato.** Il codice del #85 l'ho letto e studiato riga per riga, ho eseguito
i test (BUILD SUCCESS) e avviato l'app con il profilo h2. Per #76 ho chiesto
esplicitamente di controllare i criteri di accettazione della guida aggiornata. Le PR #2,
#9 e #10 sono state approvate da Giulia prima dell'unione.

**Dopo l'AI.** Ho fatto ripulire il codice dai commenti e mi sono fatto spiegare il progetto per
saperlo raccontare alla Review. Lo scheletro del #85 è stato la base su cui il team ha poi
sviluppato le schermate: Navigator e MainController sono stati estesi nei task #76, #62,
#70, #79 e #71, ognuno rivisto e consegnato con la propria PR.

### Andrea Molle (Claude)

**Sprint 1: cosa ho chiesto.** Prima di tutto un'analisi dello stato del progetto rispetto ai criteri
dello Sprint 1; poi aiuto sui miei task: porta del database da `.env` (#86), dati demo
(#91, #92), test dell'accesso (#78), verifica dei test di registrazione (#65), schermata
«Servizio non disponibile» (#79), filtro (#72), schermata elenco (#71) e misura dei tempi
(#74). Ho fatto anche domande di comprensione sull'architettura a strati.

**Sprint 1: come ho verificato.**
- `./mvnw test` eseguito a ogni task, con il numero di test verdi annotato (da 70 a 124).
- Come riferimento ho usato i criteri di accettazione aggiornati su Taiga e non il PDF
  originale della guida, che in alcuni punti era superato (per esempio niente
  `db/schema.sql`: le tabelle le crea Hibernate).
- Prima di ogni task ho controllato lo stato di `main`, per partire sempre dal codice aggiornato.
- I messaggi d'errore li ho confrontati con il testo italiano esatto della guida.
- Prove a mano dell'app: con MySQL spento e riacceso per il #79, con il profilo h2 e i 201
  annunci demo per il #71.
- Ogni PR è stata rivista e unita da un compagno (Tommaso per il #86, Pier Paolo per le altre); la PR #13 del #71 è in revisione.

**Sprint 1: cosa ho cambiato rispetto alla proposta dell'AI.**
- Non ho applicato le patch generate: ho voluto i singoli file, li ho letti, li ho
  sistemati dove serviva e li ho committati io.
- Prima di partire ho valutato le dipendenze tra i task: la firma di
  `SearchService.filter(Category, City)` del #72 l'ho fissata prima di scrivere la
  schermata del #71, che la usa; il #74
  l'ho misurato solo quando #71, #72 e i dati demo erano pronti.
- Per il #65 non ho riscritto i test esistenti: ho aggiunto solo il controllo che mancava
  (password salvata come hash e non in chiaro).
- Quando con H2 l'elenco era vuoto ho chiesto il perché invece di aggirare il problema: il
  branch era nato prima dell'unione dei dati demo.
- Per il #74 la misura (circa 13 ms con 201 annunci, contro il limite di 2 secondi) mostrava
  che gli indici del database (annotazione `@Index` sulle colonne di categoria e città della tabella degli annunci, che servirebbero a velocizzare la query di filtro) non servivano, quindi non li ho aggiunti.

**Sprint 2: cosa ho chiesto.** Nello Sprint 2 ho usato Claude sulle mie task: l'entità delle foto (#135), i periodi e le prenotazioni
nei dati demo (#101), i test dell'elenco a schede (#144), i test delle regole sui periodi (#107) e
le copertine dell'elenco (#142), che risultava ancora senza branch e che ho preso per non bloccare
la storia #141, e le foto nei dati demo (#140), prese da Wikimedia Commons con licenze libere.
Poi per i controlli sul codice già unito: confrontando i messaggi della #106 con i
criteri della storia #4 ho trovato quattro testi diversi, ho aperto la issue su Taiga e ho fatto una
PR di sole quattro costanti. Infine per le correzioni nate provando l'app a fine sprint (PR #48, #49
e #50).

**Sprint 2: come ho verificato.**
- Prima di ogni task ho controllato lo stato di `main` e delle PR dei compagni: la #101 l'ho
  iniziata solo quando le entità della #99 di Valdis erano unite, la #107 dopo l'unione della
  correzione dei messaggi, così i test usavano già i testi giusti.
- A ogni consegna ho eseguito io `./mvnw test` in locale sul mio Mac prima del commit, con il
  numero di test verdi annotato nella PR (da 251 con la #135 a 679 con le correzioni di fine
  sprint e 798 con la #140), ArchitectureTest compreso. Il codice non l'ho mai consegnato solo perché i test erano
  verdi: ogni funzionalità l'ho provata anche a mano nell'app avviata con il profilo h2.
- Per la #135 ho chiesto di generare il DDL con il dialetto MySQL: con il solo `@Lob` Hibernate crea
  un `tinyblob` da 255 byte, in cui una foto non entra. Con `Length.LONG32` diventa `longblob`. Senza
  quel controllo il problema sarebbe uscito solo su MySQL, non nei test su H2.
- Per la #107 ho voluto i test su H2 e non solo con i mock, perché la regola della sovrapposizione
  sta nella query: con un mock la risposta la decide il test. Ho aggiunto un caso non previsto dalla
  task (due periodi che hanno in comune solo l'ultimo giorno) che, insieme a quello dei periodi
  adiacenti, mostra esattamente dove passa il confine.
- Per la #142 ho fatto contare le query con le statistiche di Hibernate: una sola istruzione SQL per
  tutto l'elenco e nessuna foto originale caricata, solo le miniature.
- I messaggi d'errore li ho confrontati parola per parola con i criteri aggiornati su Taiga, e nei
  test sono scritti a mano, così un testo cambiato per sbaglio fa fallire il test.
- Le prove a mano dell'app sul Mac le ho fatte a ogni task e di nuovo a fine sprint: da lì sono nate le correzioni della PR #48 (prezzo
  minimo, periodi nella richiesta, date scritte a tastiera), il bug della PR #49 e le copertine
  sfocate della PR #50.
- Per la #140 ho fatto verificare su H2 quali annunci compaiono per primi nell'elenco (le ultime
  righe di `oggetti.csv`, perché l'elenco è dal più recente) e ho guardato le foto in un'anteprima
  prima del commit. Ogni foto ha autore e licenza in `CREDITI.md`, come chiedono le licenze CC BY.
- Ogni PR è stata rivista e unita da un compagno (Pier Paolo, Giulia o Tommaso); quella della #140
  è in revisione.

**Sprint 2: cosa ho cambiato rispetto alla proposta dell'AI.**
- Come nello Sprint 1 non ho applicato patch: ho ricevuto i file completi, li ho letti, li ho
  copiati io nel progetto e ho fatto io commit e push, un branch e una PR per task.
- Nella #135 ho chiesto di non toccare `Item` (relazione solo da `ItemPhoto` verso `Item`), per non
  entrare in conflitto con i compagni che lavoravano su quell'entità; il minimo di una foto l'ho
  lasciato al servizio di pubblicazione di Tommaso, perché un CHECK del database guarda una riga
  alla volta e non può accorgersi di un annuncio senza foto.
- Nella #101 ho voluto le date relative a oggi («+3», «+10») invece di date fisse, così i dati demo
  non scadono, e un metodo `confirm()` che permette solo il passaggio da «In attesa» a «Confermata»
  invece di un setter libero dello stato.
- Per la #144 ho scelto Monocle headless dopo aver capito perché `ItemListScreenTest` non poteva
  creare una scheda («Toolkit not initialized»): un avvio normale di JavaFX non funziona dove non c'è
  uno schermo. La stessa tecnica l'hanno poi usata altri test delle schermate.
- Per le copertine sfocate l'AI proponeva anche una classe per ricalcolare le miniature già salvate:
  l'ho scartata e ho tenuto solo la modifica della larghezza da 120 a 480 px, con tre test. Preferisco
  correzioni piccole, che so spiegare riga per riga.
- Per il bug su macOS («Could not load scheda.fxml» dopo una pubblicazione con foto) non mi bastava
  la correzione: ho chiesto il perché (AWT, usato per le miniature, sposta JavaFX su un thread con il
  class loader nullo) e un test che riproducesse l'errore, che senza la riga nuova fallisce.
- Nel filtro del prezzo minimo ho tenuto anche il costruttore vecchio di `SearchFilters`, per non
  modificare una ventina di test dei compagni che lo usavano.
- Per la #140 la prima versione aveva foto vere per 20 annunci; dopo il primo commit ho chiesto foto
  proprie per tutti i 25 annunci di «Feste ed eventi» e più foto per quelli in cima all'elenco. Ho
  chiesto anche che le foto demo passino dagli stessi controlli della pubblicazione vera
  (`PhotoFiles.check(byte[])`) invece di un percorso a parte.

**Sprint 3: cosa ho chiesto.** Nello Sprint 3 ho usato Claude sulle mie task: la ricerca dei miei
annunci per il profilo (#170), il pagamento simulato nel servizio (#193), i suoi test (#194) e il
pulsante «Paga» (#195). Prima di ogni task ho chiesto di controllare che non dipendesse da codice
dei compagni non ancora unito.

**Sprint 3: come ho verificato.**
- `./mvnw test` eseguito in locale a ogni task prima del commit: 709 test con la #170, 771 con la
  #193, 778 con la #194, 786 con la #195.
- Ogni task l'ho provata anche a mano nell'app: gli annunci nella scheda del profilo, il pulsante
  «Paga» attivo solo sulle prenotazioni confermate e non pagate, la finestra di riepilogo e la riga
  «Pagato il ...» dopo il pagamento.
- Per la #170 test su H2, perché la query la scrive Spring Data dal nome del metodo e un mock non
  proverebbe niente.
- Per la #194 mi sono fatto spiegare un punto delicato: con JPA `findById` restituisce un oggetto
  diverso da quello mostrato a schermo. Nel test il repository finto restituisce una copia, così il
  caso del salvataggio fallito dimostra davvero che la riga a schermo resta «da pagare».
- Prima della #195 ho fatto controllare che la mia PR si unisse senza conflitti con quelle dei
  compagni ancora aperte.

**Sprint 3: cosa ho cambiato rispetto alla proposta dell'AI.**
- La #193 chiedeva `@Transactional`: ho tenuto il `TransactionTemplate` già usato in `request()`,
  perché così anche un commit fallito diventa «Servizio non disponibile» invece di uscire dal metodo.
  È la stessa transazione, scritta in forma programmatica.
- In `Booking` nessun campo booleano «pagata»: basta la data del pagamento (`paidAt`), così i due
  dati non possono mai essere in disaccordo.
- La #194 l'ho aperta prima sul branch della #193, che non era ancora unita, e l'ho riportata su
  `main` dopo l'unione, così la PR mostrava solo il file di test.
- Nella #195 le regole («Paga» attivo solo per una prenotazione confermata, non pagata e mia)
  restano nel servizio: la schermata chiede solo `canPay`.

**Sprint 4: cosa ho chiesto.** Nello Sprint 4 ho usato Claude sulle tre task di codice della storia
#155, la fine del noleggio confermata da proprietario e noleggiatore: la logica nel modello e nel
servizio (#203), i test JUnit (#204) e i due pulsanti con le scritte nelle tabelle delle richieste
(#205). Per ogni task ho dato come riferimento i criteri di accettazione aggiornati della storia e la
descrizione della task su Taiga, e ho chiesto codice leggibile, con commenti che spiegano il
funzionamento sul modello delle esercitazioni del professore, solo if/else e niente costrutti
compatti, così da saper spiegare ogni riga all'orale. Per ogni task ho chiesto anche una spiegazione
scritta delle scelte, i comandi git per branch, commit e push e il testo della PR in inglese. Prima di
iniziare ho fatto controllare lo stato di `main` (aggiornato alla PR #87) e quali file della mia
cartella avevano modifiche mie non committate, che non dovevano essere toccate né finire nei commit.

Dopo la storia #155 ho usato Claude su altre parti del codice dello Sprint 4. Due problemi li ho
notati io: la stessa richiesta mandata più volte con le stesse date (issue #226) e, provando l'app con
MySQL, l'errore al doppio clic su una richiesta, di cui ho mandato lo stack trace. Per l'avvio
dell'app sul mio Mac, che non partiva né con MySQL né con il profilo h2, ho chiesto a Claude di
trovare la causa (issue #225). Poi due task della storia #160 sulle recensioni: le recensioni nei dati
demo (#227) e la sezione «Le mie recensioni» nel mio profilo (#228), e il miglioramento di «I miei
annunci» a schede con il doppio clic sulle richieste (#229). Negli ultimi giorni, in vista dell'orale,
ho chiesto quanto costerebbe correggere sei punti deboli che avevo annotato, e di togliere il codice
che non serviva: il costruttore di SearchFilters usato solo dai test, che avevo notato io, e due
metodi dei servizi che nessuna schermata chiamava. Infine ho fatto allineare al codice il README, il
modello dei dati e lo script di verifica dello schema.

**Sprint 4: come ho verificato.**
- A ogni task ho eseguito io `./mvnw test` in locale sul mio Mac prima del commit: 969 test verdi con
  la #203 (nessun test esistente rotto dalle colonne nuove), 985 con i 16 test della #204, 983 con la
  #205 sul branch della #203 e 999 mettendo insieme #204 e #205, per essere sicuro che le due PR non si
  ostacolassero.
- Ogni funzionalità l'ho provata anche a mano nell'app avviata con il profilo h2, usando una
  prenotazione dei dati demo già pagata e iniziata (la Xbox Series X di Mario Rossi noleggiata da Luca
  Colombo): accesso come Mario, «Oggetto restituito» e conferma, riga «Confermata · Confermato dal
  proprietario» con il pulsante ormai disattivato; poi accesso come Luca, «Noleggio senza problemi» e
  conferma, riga «Conclusa» con «Cauzione restituita il …», e di nuovo come Mario con «Pagamento
  versato il …». Ho controllato anche che su una prenotazione confermata ma non pagata i pulsanti
  restino disattivati e compaia «Il noleggio non è stato ancora pagato».
- I testi dei messaggi e delle domande di conferma li ho confrontati parola per parola con i criteri
  aggiornati su Taiga; nel servizio stanno in costanti pubbliche, che le schermate usano senza
  ricopiarle, e nei test sono scritti a mano, così un testo cambiato per sbaglio fa fallire il test.
- Nella #203 tre test dello schema che inseriscono prenotazioni con SQL scritto a mano
  (SchemaConstraintsTest e AvailabilityBookingSchemaTest) fallivano, perché le due colonne nuove delle
  conferme erano NOT NULL. Mi sono fatto spiegare il perché e ho scelto `@ColumnDefault("false")`: lo
  stesso problema l'avrebbero avuto le prenotazioni già salvate nel database MySQL quando Hibernate
  aggiunge la colonna. Le tabelle restano create solo da Hibernate, senza script SQL.
- Per la #204 ho voluto due tecniche diverse e ho chiesto il motivo di ciascuna: i mock per la doppia
  conferma, perché le regole stanno nel servizio e un salvataggio fallito si simula solo con un
  repository finto; H2 per la conclusione automatica, perché quali prenotazioni hanno «più di 14
  giorni» lo decide la query, e un mock darebbe la risposta scritta nel test. Il confine l'ho
  verificato con una prenotazione finita 15 giorni prima (conclusa) e una finita esattamente 14 giorni
  prima (resta confermata).
- Nei test con i mock il repository finto restituisce una copia della prenotazione, come fa
  `findById` con JPA, lo stesso schema che avevo già usato per il pagamento nella #194: così il caso
  del salvataggio fallito dimostra davvero che la riga mostrata a schermo resta invariata e il
  pulsante resta attivo.
- L'orologio è fisso nei test (20/12/2026 nel servizio, data della cauzione fissata con
  `ReflectionTestUtils` nelle schermate), così i risultati non cambiano a seconda del giorno in cui si
  lanciano i test.
- I test delle schermate sono headless con Monocle, come quelli dell'elenco a schede della #144, e non
  aprono finestre.
- Anche per queste modifiche ho eseguito io `./mvnw test` in locale sul Mac prima di ogni commit: 1150
  test con la #226, 1170 con la #227, 1171 con la #228, 1173 con la #229, 1208 con le due pulizie del
  codice, 1158 con la correzione del doppio clic, dopo che Tommaso aveva tolto i test inutili.
- Ogni modifica l'ho provata anche a mano nell'app. L'errore del doppio clic l'ho trovato proprio
  così, con MySQL: i test delle schermate non se ne accorgevano perché usano servizi finti. Claude ha
  proposto un test su H2 che riproduce l'errore: senza la correzione fallisce con la stessa
  LazyInitializationException, con la correzione passa.
- Per l'avvio su macOS Claude ha riprodotto l'errore sul mio Mac e, dopo la correzione, ha avviato
  l'app sia con il profilo h2 sia con MySQL in Docker.
- Per la #226 test su H2, perché la risposta la dà la query: stesse date rifiutate, date diverse
  accettate, stesse date di nuovo ammesse dopo un rifiuto. Prima di consegnare mi sono fatto
  confermare che dopo un rifiuto si possono richiedere di nuovo le stesse date.
- Sui sei punti deboli Claude non si è fermato a una stima: ha provato i casi sul codice di `main`
  (per esempio spegnendo un MySQL vero ad app aperta, che mostra davvero «Servizio non disponibile»)
  e ha contato le righe delle correzioni in una copia a parte.
- Lo script di verifica dello schema, dopo la correzione, Claude l'ha rieseguito su MySQL 8.4 in
  Docker.
- Ogni PR l'ho aperta per la revisione di un compagno e non l'ho mai unita io, come chiede la
  Definition of Done: #89, #90, #91, #105, #106 e #107 le ha riviste e unite Valdis, #100, #101,
  #116, #117, #119 e #121 Tommaso.

**Sprint 4: cosa ho cambiato rispetto alla proposta dell'AI.**
- Come negli sprint precedenti non ho applicato patch: i file li ho ricevuti completi nella cartella
  del progetto, li ho letti e controllati, e branch, commit e push li ho fatti io, uno per task. Ho
  aggiunto ai commit solo i file della task, lasciando fuori le mie modifiche non committate ad altri
  file e i file di istruzioni.
- In `Booking` ho voluto che le conferme ricevessero la data di oggi come parametro invece di leggere
  l'orologio: l'entità non dipende dal giorno in cui gira il programma, la data la passa il servizio
  con il suo `Clock` e nei test si usa un giorno fisso.
- La data della cauzione (`depositReturnedAt`) viene scritta in un solo punto, `complete()`, così le
  tre strade per arrivare a «Conclusa» (due conferme, 14 giorni passati, dati demo) rispettano il
  criterio 12 senza ripetere il codice. Non ho aggiunto un campo booleano «concluso»: come per
  `paidAt` nella #193, basta la data.
- Per la conclusione automatica non ho voluto un timer in background: viene eseguita all'avvio e
  all'apertura delle due schede delle richieste, come chiede il criterio 10. La parte dell'avvio l'ho
  messa in una classe a parte, OverdueRentalsRunner, invece che in `AffittaloApplication`, e con
  `@Order` mi sono fatto spiegare perché deve girare dopo il caricamento dei dati demo.
- Nella #203 non ho modificato `prenotazioni.csv`: ho fatto controllare che contenesse già prenotazioni
  pagate e iniziate (dalla #168) con cui provare i pulsanti. I test li ho lasciati alla #204, che è
  la task apposita.
- Nella #204 l'ultimo punto della task chiedeva di testare le scritte «Pagamento versato il …» e
  «Cauzione restituita il …», che nel codice ancora non esistevano perché arrivano con la #205. Invece
  di far scrivere test su metodi inventati ho annotato il punto in sospeso e ho fatto aggiungere quei 3
  test nella #205, quando le scritte c'erano.
- Nella #205 il servizio non è stato toccato: le regole restano tutte in `canConfirmEnd` e
  `confirmEnd` della #203, e le schermate chiedono solo al servizio se il pulsante va attivato. Ho
  seguito lo stesso schema di «Paga» (#195) e di «Accetta» e «Rifiuta», così all'orale si spiega una
  volta sola. I testi comuni alle due schede stanno una volta sola, in metodi statici di
  MyRequestsController richiamati da ReceivedRequestsController.
- Ho fatto partire il branch della #205 da quello della #203 e non da quello della #204, che contiene
  solo test: così #204 e #205 dipendono solo dalla #203 e non l'una dall'altra, e i compagni possono
  rivederle in parallelo.
- Per l'avvio su macOS Claude ha proposto la correzione più piccola, una riga in PersistenceBootstrap,
  e l'ho accettata. La correzione dell'URL del database riguardava solo la mia copia locale e non
  l'ho messa nella PR.
- Per le richieste doppie ho fissato io la regola: con le stesse date no, con date diverse sì. La
  query derivata dal nome e il controllo limitato alle richieste «In attesa» li ha proposti Claude e li
  ho accettati. Sul prezzo concordato non ho fatto modifiche, perché Claude ha verificato che lo imposta
  già solo il proprietario. Nella issue di Taiga ho chiesto di scrivere la soluzione come proposta, per
  chi prende la issue.
- Nella #228 Claude ha messo le recensioni nella stessa parte del nome invece che in una scheda
  separata, che schiacciava la tabella, e ha riusato il codice del profilo pubblico invece di
  riscriverlo; ho accettato.
- Nella #229 ho chiesto di non stravolgere la struttura esistente. Il branch all'inizio partiva da
  quello della #228, che toccava gli stessi file; quando ho visto che le PR precedenti erano già su
  `main` ho chiesto se potevo ripartire da lì, e il branch è stato creato da `main` aggiornato.
- Il costruttore a 6 parametri di SearchFilters era rimasto dallo Sprint 2, quando con il prezzo
  minimo era stato tenuto per non modificare i test dei compagni; a fine progetto ho notato che serviva
  solo ai test e ho chiesto di toglierlo. SearchServiceFiltersTest l'ho fatto solo aggiornare e non
  eliminare, perché lo doveva eliminare Tommaso e non volevo creargli confusione.
- Dei sei punti deboli ho applicato solo la rimozione dei metodi non usati; gli altri li ho lasciati
  come erano.
- In tutte queste modifiche i miei commenti personali di studio sono rimasti su un branch solo mio:
  ogni correzione l'ho consegnata da un branch nuovo creato da `main`.

### Valdis Seghesio (Claude)

**Cosa ho chiesto.** Per ogni task ho chiesto prima di spiegarmi cosa chiedeva e cosa c'era già
nel codice dei colleghi, poi ho proceduto un passo alla volta facendomi spiegare ogni pezzo. Per il
#64 il pom.xml partendo da quello del Lab 04, quale libreria usare per l'hash (BCrypt con il solo
`spring-security-crypto`), l'entità User, il repository, il servizio di registrazione e i casi limite
che rischiavo di dimenticare. Per il #68 il servizio di pubblicazione, con la domanda su come avere
una transazione e insieme il messaggio «Servizio non disponibile» a database spento. Per il #69 come
rendere i test dei casi della guida facili da verificare alla Review. Per il #93 come provare un vero
«secondo avvio» dell'app in un test, visto che con il profilo h2 il database sparisce alla chiusura. Per il #73 cosa mancava ai test del filtro
già scritti da Andrea con la #72.

**Come ho verificato.**
- `./mvnw test` eseguito a ogni passo, con il numero di test verdi annotato (27 per il #64, 161
  dopo il #68, 190 dopo il #69, 193 dopo il #93, 218 dopo il #73), tutto su H2 perché non ho Docker.
- Il primo `./mvnw test` sul mio PC dopo #68 e #69 dava 72 errori: Maven usava il JDK 27, con cui
  Mockito non riesce a modificare le classi per creare i mock. Ho capito la causa, ho impostato
  `JAVA_HOME` sul JDK 21 (openjdk-21.0.2, la versione del progetto) e rilanciato: tutto verde.
- Prima del #68 ho controllato lo stato di `main`, perché il mio branch era fermo al #64.
- I messaggi d'errore sono confrontati con il testo esatto dei criteri; nei test sono scritti a
  mano e non letti dal servizio, così un testo cambiato per sbaglio fa fallire il test.
- Nel #64 ho controllato con i test che nel database finisca l'hash e non la password e che la
  stessa password dia due hash diversi; nel #68 e #69 che ogni rifiuto non lasci righe nella tabella
  e che l'annuncio si rilegga con proprietario, categoria e città.

**Cosa ho cambiato rispetto alla proposta dell'AI.**
- Il nome della tabella `user` faceva fallire i test su H2: ho chiesto il perché invece di aggirarlo
  (`USER` è una parola riservata) e l'ho rinominata `users`.
- Il servizio di registrazione dipende dall'interfaccia `PasswordEncoder` e non da
  `BCryptPasswordEncoder`, così il login del #77 ha potuto usare lo stesso bean.
- Ho tenuto i nomi in inglese della convenzione del team: `AnnuncioService.pubblica` della guida è
  diventato `ListingService.publish`.
- Per il #68 non ho riscritto le regole su prezzo e cauzione: il servizio usa i metodi di `Item`
  del #67. Al posto di `@Transactional` ho usato `TransactionTemplate`, per lo stesso motivo per cui
  i colleghi l'avevano tolto da `AuthService` e `UserRegistrationService`.
- Ho aggiunto il controllo che esista anche la città e i limiti delle colonne (titolo, descrizione,
  importi): senza, un errore di battitura arrivava al database e l'utente leggeva un messaggio falso.
- Per il #69 non ho riscritto i test del #68: li ho raggruppati per regola e ho aggiunto solo i casi
  che mancavano. Un mio test falliva perché verificava due cose insieme: l'ho diviso.
- Per il #93 c'era già un test di Andrea (#92) che chiamava `load()` due volte, ma dentro la stessa
  transazione di `@DataJpaTest`: non è un secondo avvio. Ho chiesto di avviare l'app vera due volte
  con `PersistenceBootstrap`, come fa la GUI, sullo stesso H2 in memoria (`DB_CLOSE_DELAY=-1` e
  `ddl-auto=update` al posto di `create-drop`). Ho anche chiesto come essere sicuro che il test
  serva: togliendo per prova il controllo sulla tabella utenti nel caricatore i test diventano rossi.
- Per il #73 i cinque casi della guida c'erano già sulla query del repository (#72): non li ho
  riscritti, li ho provati attraverso `SearchService`, con gli annunci sospesi in ogni combinazione
  di filtri e sui 201 annunci dimostrativi. Per essere sicuro che i test servano ho rotto per prova
  la query (senza la condizione sullo stato, poi senza quella sulla città): i test diventano rossi.
- Le patch proposte le ho applicate io con `git apply` sul branch `Hal9000`, dopo averlo allineato
  a `main`, con un commit separato per il #68 e per il #69. Controllando i commit con
  `git show --stat` ho visto che i due file `.patch` erano finiti per errore nel commit del #68:
  prima del push ho rifatto il commit senza (`git cherry-pick -n` e `git rm --cached`).

**Dopo l'AI.** Il codice del #64 è stato la base della storia #19: Giulia ha collegato l'utente
alla città (#63) e messo i messaggi dei criteri (#66), Andrea ha aggiunto il test sull'hash (#65),
Pier Paolo ha costruito la schermata di registrazione (#62). Il servizio del #68 è quello che chiama
il modulo di pubblicazione del #70.

**Sprint 2 (#99).** Ho chiesto un piano prima del codice e ho deciso io i punti aperti: il totale è
prezzo × giorni con entrambe le date incluse (dal 5 al 5 è un giorno) e la cauzione resta a parte,
perché viene restituita. Prezzo e cauzione sono copiati nella prenotazione, così un cambio di prezzo
del proprietario non tocca le richieste già fatte: l'ho fatto provare con un test che cambia il prezzo
nel database dopo la prenotazione. Ho lasciato fuori dalle entità le regole che dipendono da altri dati
o dalla data di oggi (date nel passato, sovrapposizioni, proprietario che prenota il proprio oggetto),
che spettano ai service delle task successive. Ho chiesto anche cosa succede se il totale non sta
in DECIMAL(8,2): il costruttore lo rifiuta prima che arrivi al database.

**Sprint 2 (#137).** I test delle foto del #136 c'erano già, sparsi tra `ListingServiceTest` e
`ListingServiceH2Test` e con le immagini disegnate dal codice. Per la Definition of Done ho chiesto
una classe sola, `PhotoRulesTest`, con un test per ogni caso della task e file veri in
`src/test/resources`, come quelli che sceglie un utente (anche un file di testo rinominato .jpg).
Ho fatto notare che nel servizio le foto si controllano prima della transazione: un file sbagliato
in terza posizione non lascia nulla perché non si scrive niente, non per il rollback. Per provare
davvero l'annullamento ho chiesto un secondo test in cui il database rifiuta la terza foto dopo
aver scritto l'annuncio e le prime due. Per essere sicuro che i test servano ho rotto per prova il
codice in quattro punti: così ho scoperto che il mio test sull'ordine (PNG, JPG, PNG) passava anche
con le foto salvate al contrario, e l'ho cambiato.

**Sprint 2 (#105).** Prima di scrivere il repository ho chiesto cosa c'era già: `AvailabilityRepository`
esisteva da Andrea (#101) e Giulia ci aveva già messo `findByItemIdOrderByStartDateAsc` ed
`existsOverlapping` per il suo servizio (#106). Non l'ho riscritto: ho chiesto cosa mancava rispetto al
«Finito quando», cioè un test sul repository da solo, senza il servizio davanti. Mi sono fatto spiegare
la regola `inizioA <= fineB e inizioB <= fineA` disegnando i periodi su una riga di giorni, e ho chiesto
i casi ai bordi: con le date incluse due periodi che hanno in comune un solo giorno si sovrappongono,
due periodi attaccati (10 e 11) no. La query risponde sì/no e non restituisce i periodi: per i criteri
5 e 6 basta, l'ho lasciata così.

**Sprint 2 (#109).** Anche qui prima ho chiesto cosa c'era già: Giulia nel #110 aveva esteso
`SearchService.search` filtrando parola e prezzo in Java sulla lista di `findActiveByCategoryAndCity` e
le date con due query in più. La task chiedeva invece una query sola nel repository, quindi ho aggiunto
`searchActive` senza toccare il servizio. Mi sono fatto spiegare perché per le date si usa `exists` e non
una join (con la join un oggetto con due prenotazioni tornerebbe due volte) e il trucco
`(:param is null or ...)` per i filtri facoltativi. Per il «Finito quando» («ogni combinazione di
filtri») ho chiesto un test che le provasse tutte: per ogni filtro ho scritto a mano quali oggetti tiene,
e il risultato giusto di una combinazione è l'intersezione. Una differenza con il servizio di Giulia: la
query vuole UNA disponibilità che copra tutto il periodo (come dice la task), il servizio accetta anche due
periodi attaccati (1-10 e 11-20); l'ho segnato nel test e lasciato come punto aperto per il team.

**Sprint 2 (#111).** La task chiedeva di estendere ItemFilterQueryTest e SearchServiceTest. Ho chiesto
prima quale codice usa davvero la schermata: è `SearchService.search` (il #110 di Giulia), non la query
del #109, e fino a oggi era provato solo con i mock. Così in ItemFilterQueryTest, che gira su H2, i casi
passano dal servizio con i repository veri, e per ogni ricerca valida ho fatto confrontare il risultato
con `searchActive`: se un giorno le due strade daranno risposte diverse il test lo dice. In
SearchServiceTest ho chiesto un mock delle prenotazioni che non dica «sì» a caso ma risponda come il
database, guardando gli stati che il servizio gli passa: così «confermata esclusa, In attesa inclusa»
dipende davvero da `BLOCKING_STATUSES`. «Una sola data» l'ho letto in due modi e li ho provati
entrambi: una sola delle due date compilata (errore «Indica entrambe le date») e Dal uguale ad Al
(noleggio di un giorno, valido).

**Sprint 2 (#121).** Come per la #105, prima ho chiesto cosa c'era già: `BookingRepository` aveva sia
`findByRenterIdOrderByRequestedAtDesc` sia la query delle sovrapposizioni, messe da Giulia per il suo
`BookingService` (#122). La query però non è «solo CONFIRMED» come dice la task: riceve gli stati che
contano, e il servizio le passa `BLOCKING_STATUSES` (CONFIRMED e IN_PROGRESS). Non l'ho cambiata: nel test
la provo in tutti e due i modi. Siccome `Booking` in Java passa solo da PENDING a CONFIRMED, ho chiesto
come avere una prenotazione rifiutata, annullata o in corso senza toccare l'entità: un piccolo UPDATE in
SQL dentro il test. Stessa cosa per l'ordine per data di richiesta: `requested_at` è «adesso», e due
prenotazioni salvate di fila possono avere lo stesso istante, quindi l'ho fissato a mano.

**Sprint 3 (#186, #187).** La task #187 era di soli test, ma su `main` e sui branch dei messaggi non
c'era ancora niente; dalla taskboard la #186 (repository e servizio) era mia, quindi l'ho fatta prima
e in un commit separato. Ho chiesto di partire dai criteri della storia #152: una chat è di una coppia
di utenti e non di un annuncio (criterio 4), quindi il messaggio non ha l'oggetto e l'annuncio serve
solo per il testo già scritto nel campo (criterio 5). Mi sono fatto spiegare perché la chat A-B e B-A
è la stessa: la query prende i messaggi nelle due direzioni con un `or`. Per l'ordine ho chiesto un
test in cui i messaggi sono salvati apposta in disordine, perché con messaggi salvati di fila l'ordine
per data e quello per id coincidono e il test passerebbe anche sbagliato. Sui 1000 caratteri ho
scoperto che `String.length()` conta un'emoji come 2, mentre MySQL la conta 1: si contano i code point.
Dopo aver riletto il testo della #186 ho fatto allineare il codice: metodo `conversationWith`, `NotLoggedInException`
senza accesso (con il testo del criterio 3) e i messaggi dopo un istante per l'aggiornamento ogni 5 secondi.
Per il messaggio a sé stessi i criteri non danno un testo (il pulsante «Contatta» non c'è sui propri
annunci): l'ho scelto io e va confermato con il team. Anche qui ho rotto per prova il codice in sei
punti, e ogni volta è diventato rosso il test del caso giusto.

**Sprint 3 (#177).** Prima ho controllato che la modifica non l'avesse già fatta qualcuno: su `main` c'era
appena l'eliminazione (#180, Tommaso), che ho preso come esempio per il controllo del proprietario. Ho
chiesto come avere «gli stessi controlli del costruttore» senza copiarli: il costruttore e `update` chiamano
lo stesso metodo privato, e tutti i controlli vengono prima della prima assegnazione, così un valore
sbagliato non lascia l'oggetto mezzo cambiato. Lo stesso per i messaggi: i controlli di `publish` sono
finiti in un metodo `checkForm` usato da tutti e due. Mi sono fatto spiegare come si sostituiscono le
foto senza violare il vincolo UNIQUE (annuncio, posizione): prima un DELETE di tutte le vecchie, poi gli
INSERT delle nuove, tutto nella stessa transazione, quindi se una foto viene rifiutata tornano anche le
vecchie. Il caso più difficile da provare era proprio questo: nel test il database rifiuta la terza foto
dopo che i dati erano già cambiati e la foto vecchia già cancellata, e l'annuncio deve tornare com'era.
Le prenotazioni non le tocco: copiano già prezzo e cauzione, e c'è un test che lo controlla.

**Sprint 3 (#178).** I test su H2 li avevo già scritti con la #177, quindi per la #178 ho chiesto dei test
con i mock, con un gruppo che ha i sei casi della task nello stesso ordine, così si spuntano uno per uno.
Con i mock non si può rileggere il database, quindi ho chiesto come provare «dati invariati»: il transaction
manager finto deve ricevere il rollback e mai il commit, e la copia dell'annuncio sullo schermo non deve
cambiare. Ho aggiunto due casi che non avevo pensato: un altro utente con il modulo sbagliato deve leggere
«Puoi modificare solo i tuoi annunci» e non l'errore del campo, e il proprietario va ricontrollato anche
sui dati riletti dal database. Con `InOrder` controllo che le foto vecchie siano cancellate prima di
salvare le nuove.
Poi ho confrontato la #177 con i criteri della storia #158: era tutto coperto tranne il testo «Modifiche
salvate» del criterio 7, che ho aggiunto come costante `CHANGES_SAVED` nel servizio (come «Annuncio
pubblicato»), in un commit separato della #177.

**Sprint 3 (#166).** Prima di scrivere ho chiesto cosa ci fosse già: `Message` l'avevo fatto io con la
#186, `DELETED` e `delete()` li avevano già messi Andrea (#170) e Tommaso (#180). Mancavano il «letto
sì/no», il CHECK sul testo vuoto e i nomi esatti della task (colonna `text`, `ck_messages_not_self`,
`idx_messages_pair`). Ho chiesto se `trim` in SQL fa lo stesso di `isBlank()` in Java: no, toglie solo gli
spazi, quindi il costruttore resta il controllo più stretto e il database è la seconda difesa. Leggendo i
test della #187 ho notato che gli INSERT scritti a mano, senza `is_read`, sarebbero stati rifiutati per la
colonna mancante e non per il CHECK: li ho corretti, altrimenti il test passava per il motivo sbagliato.

**Sprint 3 (#167).** Ho esteso `SchemaConstraintsTest` con INSERT scritti in SQL, così è il database a
rifiutare e non il codice Java. Per ogni caso rifiutato ho messo accanto un caso valido (annuncio `DELETED`,
messaggio normale), altrimenti un test che fallisce per un errore nell'INSERT sembrerebbe un vincolo che
funziona. Ho chiesto se i casi su H2 e su MySQL si comportano allo stesso modo: quasi, ma MySQL confronta lo
stato senza distinguere maiuscole e minuscole (`'deleted'` passa), quindi ho tolto quel caso dal test H2 per
tenere i due elenchi uguali e l'ho scritto nella nota dello script. Lo script l'ho provato su MySQL 8.4 dopo
`docker compose down -v`; poi ho rimesso a mano il vecchio CHECK senza `DELETED` e il caso 7j è fallito:
è la prova che dopo la #166 il `down -v` serve davvero.

**Sprint 3 (#168).** Ho chiesto prima come rappresentare una prenotazione «già iniziata»: le date relative
`+N` non bastavano, quindi il caricatore ora accetta anche `-N`, ma solo dove ha senso (una richiesta in
attesa non può iniziare nel passato, come nell'app). Una prenotazione nel passato deve comunque stare in un
periodo di disponibilità, quindi sei periodi ora iniziano qualche giorno prima di oggi. Per «Conclusa» su
`main` non c'era nessun metodo: ho aggiunto `Booking.complete()`, che controlla solo lo stato come
`confirm()`; le «due conferme» della riconsegna restano alla storia che le farà. Il «letto sì/no» non è
fra le colonne chieste dalla task, quindi ho chiesto una regola invece di una colonna in più: un messaggio è
letto se il destinatario ha risposto dopo. Lanciando la suite ho visto che i test che svuotano la tabella
`users` fallivano per la chiave esterna dei messaggi demo: li ho corretti cancellando prima i messaggi.

**Sprint 4 (#200).** La task diceva già quasi tutto, quindi ho chiesto di seguirla alla lettera e di
controllare prima due cose: che nessuno avesse già cominciato e che la #203 di Andrea, aperta sugli stessi
file (`Booking` e `BookingService`), si unisse senza conflitti. Ho chiesto perché i controlli dei criteri 3 e 4
vadano fuori dalla transazione: con un prezzo sbagliato non serve neanche leggere il database. Il confronto
però si rifà anche dentro, sulla prenotazione riletta, e l'entità controlla di nuovo: se un controllo
saltasse, si vede subito con un'eccezione invece di salvare un prezzo più alto. Ho aggiunto io il limite dei
due decimali: senza, il database arrotonda il prezzo ma non il totale calcolato in Java, e i due non
tornano; per quel caso uso il testo del criterio 5 («Inserisci un importo in euro, per esempio 12,50»).
Il riepilogo della finestra (`acceptSummary`) non legge il database, perché la finestra lo chiama a ogni
tasto. Per il criterio 9 un test con il mock fa fallire il salvataggio e controlla che la richiesta sullo
schermo resti com'era.

**Sprint 4 (#206).** Prima ho chiesto se qualcuno avesse già cominciato le recensioni: su `main` e sui branch
niente. Ho seguito le colonne della task e ho chiesto perché salvare il destinatario, visto che si ricava dalla
prenotazione: serve al profilo pubblico, che cerca «le recensioni ricevute da questo utente» con una query
semplice e un indice; perché i due non possano mai essere diversi, il costruttore accetta solo noleggiatore e
proprietario della prenotazione, in un verso o nell'altro. Ho chiesto se il vincolo unico `(booking_id, author_id)`
basti per il criterio 6: sì, perché noleggiatore e proprietario sono due autori diversi, quindi al massimo due
recensioni per noleggio. La regola «solo noleggio concluso» e i testi del criterio li ho lasciati alla #207,
perché dipendono dallo stato della prenotazione al momento della recensione. Come nella #167 ho controllato i
vincoli con INSERT in SQL, mettendo accanto a ogni rifiuto un caso valido. Nel diagramma ho aggiunto anche le
colonne della fine del noleggio della #203, che mancavano.

**Sprint 4 (#207).** Ho seguito il «Cosa fare» della task e ho chiesto da quale servizio copiare lo schema:
`BookingService.confirmEnd`, che rilegge la prenotazione dal database dentro la `TransactionTemplate` e
traduce gli errori in `DatabaseUnavailableException`. Voto e commento li controllo prima della transazione,
così un modulo sbagliato non tocca il database; stato «Conclusa» e «Hai già recensito» dentro, sullo stato
salvato. Ho chiesto se `canReview` dovesse spegnere il pulsante dopo la recensione: no, perché il criterio 6
chiede proprio di mostrare «Hai già recensito questo noleggio», e così resta senza query come `canPay`. Per
due salvataggi nello stesso momento il vincolo unico della #206 dà lo stesso messaggio. Ho chiesto di aggiungere
`ratingLineOf` per il profilo della #209, con «1 recensione» al singolare. Come nella #200 ho rotto il codice in
tre punti per vedere diventare rossi i test giusti.

**Sprint 4 (#208).** Prima di scrivere ho chiesto quali casi della task fossero già coperti dai test della #207:
quasi tutti, ma con i mock. Ho quindi fatto una classe sola su H2 con i casi nell'ordine della task, così chi
controlla la Definition of Done li ritrova uno per uno. Ho chiesto di concludere i noleggi come fa l'app
(conferma, pagamento, fine confermata da tutte e due le parti) invece di scrivere lo stato a mano, e di provare
anche la fine confermata da una sola parte, che non basta. Per la media ho voluto 4,25, che con HALF_EVEN
darebbe 4,2: rompendo il codice è diventato rosso proprio quel test.

**Sprint 4 (#209).** Ho seguito il «Cosa fare» della task e ho chiesto di copiare lo schema di «Paga» e
«Noleggio senza problemi»: pulsante sulla riga selezionata, acceso solo se il servizio dice sì, e nessuna regola
nell'interfaccia. Per le stelle ho voluto i ToggleButton in un ToggleGroup, come chiede la task, e ho chiesto cosa
succede ripremendo la stella scelta: resta senza voto e il messaggio «Scegli un voto da 1 a 5» arriva dal
servizio, come gli altri. «Recensione pubblicata» compare solo dopo il salvataggio e poi il modulo si blocca.
Per il «finito quando» ho chiesto un test con i dati demo veri: sul noleggio concluso del Kindle le due parti si
recensiscono dalla finestra e il voto compare nei due profili. Ho rotto il codice in due punti per vedere i test
diventare rossi, e ho guardato finestra e profilo in due screenshot.

---

## Dal codice dell'AI al codice consegnato

In diversi casi l'AI ci ha dato un punto di partenza e il lavoro è poi continuato a mano:

- **Ambiente (#84, #86).** Il docker-compose generato da Gemini è stato modificato da Tommaso
  prima del primo commit (credenziali, healthcheck, commenti del `.env.example`); due giorni
  dopo Andrea ha sistemato la porta, che l'app leggeva fissa, facendo leggere porta, utente e
  password da `.env`.
- **Interfaccia (#85 → #76, #62, #70, #79, #71).** Lo scheletro JavaFX iniziale è stato esteso
  schermata per schermata da Pier Paolo e Andrea, ognuno sul proprio task e con PR separate.
- **Modello dei dati (#63, #67, #77 → #72, #78).** Entità e servizio di accesso sono stati la
  base per la query di filtro e per i test dell'accesso scritti in seguito.
- **Registrazione e pubblicazione (#64 → #63, #65, #66, #62; #67 → #68 → #69, #70).** Il servizio
  di registrazione di Valdis è stato esteso da Giulia e Andrea e usato dalla schermata di Pier Paolo;
  il servizio di pubblicazione riusa le regole dell'entità Item di Giulia e i suoi test sono stati
  riorganizzati per regola nel #69.
- **Codice proposto dall'AI non accettato così com'era.** Le patch generate non sono state
  applicate: i file sono stati letti, corretti dove serviva e committati a mano. Per il #65 si è
  aggiunto un solo test invece di riscrivere quelli esistenti; per il #74 la misura dei tempi
  ha mostrato che gli indici del database sulle colonne di categoria e città non servivano.

## In sintesi: come abbiamo usato l'AI

- L'AI ci ha aiutato a scrivere codice, test e documentazione, ma ogni consegna è passata
  da `./mvnw test`, dal confronto con i criteri di accettazione di Taiga e dalla revisione
  della PR da parte di un altro membro del team.
- I messaggi mostrati all'utente sono quelli esatti dei criteri, così alla Review si
  verificano subito.
- Abbiamo usato l'AI anche per capire (architettura a strati, sintassi di Docker Compose,
  passaggi Git), così ognuno sa spiegare il codice consegnato.
