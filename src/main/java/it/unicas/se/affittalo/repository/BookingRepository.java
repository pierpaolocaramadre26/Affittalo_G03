package it.unicas.se.affittalo.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import it.unicas.se.affittalo.model.Booking;
import it.unicas.se.affittalo.model.BookingStatus;

//Repository delle prenotazioni (richieste di noleggio): le query sono generate dal nome dei metodi o scritte con @Query
public interface BookingRepository extends JpaRepository<Booking, Long> {

    //Conta le prenotazioni che hanno lo stato passato (es. quante PENDING)
    long countByStatus(BookingStatus status);

    /**
     * The bookings in a status whose end date comes before the given day
     * (task #203). Spring Data writes the query from the name of the method:
     * {@code where status = ? and end_date < ?}. BookingService uses it to
     * find the CONFIRMED rentals ended more than 14 days ago.
     */
    //Prenotazioni in uno stato con data di fine prima del giorno dato: serve per concludere in automatico i noleggi scaduti da 14 giorni
    List<Booking> findByStatusAndEndDateBefore(BookingStatus status, LocalDate day);

    //Le richieste fatte da un utente (renter), dalla più recente; @EntityGraph carica insieme oggetto, città, categoria e proprietario in una sola query
    //Categoria e città del proprietario servono alla scheda dell'oggetto aperta con il doppio clic: fuori dal grafo resterebbero non caricate
    @EntityGraph(attributePaths = {"item", "item.city", "item.category", "item.owner", "item.owner.city"})
    List<Booking> findByRenterIdOrderByRequestedAtDesc(Long renterId);

    /**
     * True if the item has at least one booking in one of the statuses given
     * (task #180): the deletion of a listing is refused while a rental is
     * confirmed and not yet concluded.
     */
    //True se l'oggetto ha almeno una prenotazione in uno degli stati dati: usato per vietare l'eliminazione di un annuncio con noleggi in corso
    boolean existsByItemIdAndStatusIn(Long itemId, Collection<BookingStatus> statuses);

    /** The bookings of an item in one status, e.g. the PENDING requests to reject when the item is deleted (task #180). */
    //Le prenotazioni di un oggetto in un solo stato (es. le PENDING da rifiutare quando l'annuncio viene eliminato)
    List<Booking> findByItemIdAndStatus(Long itemId, BookingStatus status);

    /**
     * The bookings of an item in one status that start after the given day
     * (task #211): {@code where item_id = ? and status = ? and start_date > ?}.
     * When an administrator deletes a listing, the CONFIRMED rentals not yet
     * started are cancelled; the ones already started are left alone.
     */
    List<Booking> findByItemIdAndStatusAndStartDateAfter(Long itemId, BookingStatus status, LocalDate day);
    //True se l'utente ha già una richiesta per quell'oggetto con le stesse date e nello stato dato (es. PENDING):
    //Spring scrive la query da solo leggendo il nome del metodo
    boolean existsByItemIdAndRenterIdAndStartDateAndEndDateAndStatus(Long itemId, Long renterId,
                                                                      LocalDate startDate, LocalDate endDate,
                                                                      BookingStatus status);

    //Le richieste ricevute da un proprietario (item.owner.id), dalla più recente, con oggetto, città, categoria e richiedente già caricati
    @EntityGraph(attributePaths = {"item", "item.city", "item.category", "item.owner", "item.owner.city", "renter"})
    List<Booking> findByItemOwnerIdOrderByRequestedAtDesc(Long ownerId);

    //Le altre richieste PENDING dello stesso oggetto che si sovrappongono al periodo (esclusa quella con excludedId): da rifiutare quando se ne accetta una
    @Query("""
            select b
            from Booking b
            where b.item.id = :itemId
              and b.status = it.unicas.se.affittalo.model.BookingStatus.PENDING
              and b.id <> :excludedId
              and b.startDate <= :endDate
              and b.endDate >= :startDate
            order by b.requestedAt asc
            """)
    List<Booking> findPendingOverlapping(@Param("itemId") Long itemId,
                                         @Param("startDate") LocalDate startDate,
                                         @Param("endDate") LocalDate endDate,
                                         @Param("excludedId") Long excludedId);

    //True se esiste una prenotazione dell'oggetto, in uno degli stati dati, che si sovrappone al periodo [startDate, endDate]
    @Query("""
            select case when count(b) > 0 then true else false end
            from Booking b
            where b.item.id = :itemId
              and b.status in :statuses
              and b.startDate <= :endDate
              and b.endDate >= :startDate
            """)
    boolean existsOverlapping(@Param("itemId") Long itemId,
                              @Param("startDate") LocalDate startDate,
                              @Param("endDate") LocalDate endDate,
                              @Param("statuses") Collection<BookingStatus> statuses);

    //Fra gli oggetti passati, gli id di quelli già prenotati nel periodo: serve alla ricerca per escludere gli oggetti non liberi
    @Query("""
            select distinct b.item.id
            from Booking b
            where b.item.id in :itemIds
              and b.status in :statuses
              and b.startDate <= :endDate
              and b.endDate >= :startDate
            """)
    List<Long> findItemIdsBookedBetween(@Param("itemIds") Collection<Long> itemIds,
                                        @Param("startDate") LocalDate startDate,
                                        @Param("endDate") LocalDate endDate,
                                        @Param("statuses") Collection<BookingStatus> statuses);
}
