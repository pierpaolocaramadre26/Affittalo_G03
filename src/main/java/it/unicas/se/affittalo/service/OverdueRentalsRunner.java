package it.unicas.se.affittalo.service;

import java.time.LocalDate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Concludes, when the app starts, the rentals left without confirmations for
 * more than 14 days (task #203, criteria 9 and 10 of user story #155).
 *
 * <h2>Why an ApplicationRunner</h2>
 * <p>Spring calls the {@code run} method of every {@link ApplicationRunner}
 * once, right after the application has started: the same mechanism used by
 * {@link CaricatoreDatiDemo}. There is no timer that checks the bookings
 * while the app is open: the check is done here at startup, and again every
 * time «Richieste inviate» or «Richieste ricevute» is opened (see
 * {@link BookingService#myBookings()} and
 * {@link BookingService#receivedRequests()}).
 *
 * <h2>Why {@code @Order(2)}</h2>
 * <p>When there are several runners Spring calls them by their
 * {@code @Order}, lowest first. CaricatoreDatiDemo has {@code @Order(1)}, so
 * on the first launch the demo bookings are already in the database when
 * this runner looks for the overdue ones.
 */
@Component
@Order(2)
public class OverdueRentalsRunner implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(OverdueRentalsRunner.class);

    private final BookingService bookingService;

    public OverdueRentalsRunner(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    /** Called by Spring at startup, after CaricatoreDatiDemo. */
    @Override
    public void run(ApplicationArguments args) {
        int completed = bookingService.completeOverdue(LocalDate.now());
        LOG.info("Noleggi conclusi in automatico all'avvio: {}", completed);
    }
}
