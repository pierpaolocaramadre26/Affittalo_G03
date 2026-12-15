package it.unicas.se.affittalo.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

import it.unicas.se.affittalo.error.AvailabilityException;
import it.unicas.se.affittalo.error.AvailabilityException.Field;
import it.unicas.se.affittalo.error.DatabaseUnavailableException;
import it.unicas.se.affittalo.model.Availability;
import it.unicas.se.affittalo.model.Item;
import it.unicas.se.affittalo.model.User;
import it.unicas.se.affittalo.repository.AvailabilityRepository;

@Service
public class AvailabilityService {

    // The four texts below are the exact messages of the acceptance criteria of
    // user story #4 (criteria 3, 4, 5 and 7), as the Definition of Done requires.
    // The availability screen (#108) shows them as they are.

    /** Criterion 7: shown only after the period is saved in the database. */
    public static final String ADDED = "Periodo salvato";
    public static final String REMOVED = "Periodo di disponibilità rimosso";

    static final String NOT_LOGGED_IN = "Accedi per gestire la disponibilità";
    static final String NOT_OWNER = "Puoi gestire la disponibilità solo dei tuoi oggetti";
    static final String REQUIRED = "Campo obbligatorio";
    /** Criterion 3: end date before the start date. */
    static final String END_BEFORE_START = "La data di fine deve essere uguale o successiva a quella di inizio";
    /** Criterion 4: start date before today. */
    static final String START_IN_PAST = "Il periodo non può iniziare nel passato";
    /** Criterion 5: the period shares at least one day with another period of the same item. */
    static final String OVERLAPPING = "Il periodo si sovrappone a uno già inserito";

    private final AvailabilityRepository availabilities;
    private final AuthService auth;
    private final TransactionTemplate transaction;
    private final Clock clock;

    @Autowired
    public AvailabilityService(AvailabilityRepository availabilities, AuthService auth,
                               PlatformTransactionManager transactionManager) {
        this(availabilities, auth, transactionManager, Clock.systemDefaultZone());
    }

    AvailabilityService(AvailabilityRepository availabilities, AuthService auth,
                        PlatformTransactionManager transactionManager, Clock clock) {
        this.availabilities = availabilities;
        this.auth = auth;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    public List<Availability> periodsOf(Item item) {
        if (item == null || item.getId() == null) {
            return List.of();
        }
        try {
            return availabilities.findByItemIdOrderByStartDateAsc(item.getId());
        } catch (DataAccessException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    public Availability add(Item item, LocalDate startDate, LocalDate endDate) throws AvailabilityException {
        checkOwner(item);
        checkPeriod(startDate, endDate, LocalDate.now(clock));

        try {
            return transaction.execute(status -> {
                if (availabilities.existsOverlapping(item.getId(), startDate, endDate)) {
                    throw new Refused(Field.START_DATE, OVERLAPPING);
                }
                return availabilities.saveAndFlush(new Availability(item, startDate, endDate));
            });
        } catch (Refused refused) {
            throw refused.reason;
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    public void remove(Availability period) throws AvailabilityException {
        if (period == null) {
            throw new AvailabilityException(null, REQUIRED);
        }
        checkOwner(period.getItem());
        try {
            transaction.executeWithoutResult(status -> availabilities.delete(period));
        } catch (DataAccessException | TransactionException unreachable) {
            throw new DatabaseUnavailableException(unreachable);
        }
    }

    public boolean isAvailable(Item item, LocalDate startDate, LocalDate endDate) {
        if (!Availability.isValidPeriod(startDate, endDate)) {
            return false;
        }
        return covers(periodsOf(item), startDate, endDate);
    }

    static boolean covers(List<Availability> sortedPeriods, LocalDate startDate, LocalDate endDate) {
        LocalDate next = startDate;
        for (Availability period : sortedPeriods) {
            if (period.getEndDate().isBefore(next)) {
                continue;
            }
            if (period.getStartDate().isAfter(next)) {
                return false;
            }
            if (!period.getEndDate().isBefore(endDate)) {
                return true;
            }
            next = period.getEndDate().plusDays(1);
        }
        return false;
    }

    private void checkOwner(Item item) throws AvailabilityException {
        User current = auth.currentUser().orElse(null);
        if (current == null) {
            throw new AvailabilityException(null, NOT_LOGGED_IN);
        }
        if (item == null || item.getOwner() == null || current.getId() == null
                || !current.getId().equals(item.getOwner().getId())) {
            throw new AvailabilityException(null, NOT_OWNER);
        }
    }

    private static void checkPeriod(LocalDate startDate, LocalDate endDate, LocalDate today)
            throws AvailabilityException {
        if (startDate == null) {
            throw new AvailabilityException(Field.START_DATE, REQUIRED);
        }
        if (endDate == null) {
            throw new AvailabilityException(Field.END_DATE, REQUIRED);
        }
        if (startDate.isBefore(today)) {
            throw new AvailabilityException(Field.START_DATE, START_IN_PAST);
        }
        if (endDate.isBefore(startDate)) {
            throw new AvailabilityException(Field.END_DATE, END_BEFORE_START);
        }
    }

    private static final class Refused extends RuntimeException {
        private final AvailabilityException reason;

        Refused(Field field, String message) {
            super(message, null, false, false);
            this.reason = new AvailabilityException(field, message);
        }
    }
}
