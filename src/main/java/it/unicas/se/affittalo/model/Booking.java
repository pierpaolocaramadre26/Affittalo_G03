package it.unicas.se.affittalo.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import org.hibernate.annotations.Check;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A renter's request to rent an item for some days (user story #96).
 *
 * <h2>Why price and deposit are copied here</h2>
 * <p>The booking keeps its own copy of the price per day and of the deposit,
 * taken from the item when the booking is created. If the owner later changes
 * the price of the item, the bookings already made keep the price the renter
 * accepted. Reading {@code item.getPricePerDay()} instead would silently change
 * the amount of every old booking.
 *
 * <h2>The total</h2>
 * <p>{@code total = pricePerDay × days}, where both dates count: from 5 to 7
 * is three days. The deposit is not part of the total, because it is given
 * back when the item is returned; it stays a separate amount, as in {@link Item}.
 *
 * <h2>The rules, checked twice</h2>
 * <p>As in {@link Item}: the constructor refuses wrong values, and the CHECK
 * constraints below refuse them again in the database, in case anything
 * bypasses the Java code. The CHECK on the six statuses is not written here:
 * Hibernate generates it by itself from the enum.
 *
 * <h2>The simulated payment (task #193, user story #164)</h2>
 * <p>{@code paidAt} is empty when the booking is created and gets the date
 * and time of the payment when the renter pays. There is no separate
 * "paid" flag: a booking is paid exactly when {@code paidAt} is not null, so
 * the two can never disagree. The payment is simulated: no card or bank
 * data is asked or saved, only the moment of the payment.
 *
 * <h2>The end of the rental (task #203, user story #155)</h2>
 * <p>A rental is concluded when both sides say so: the owner confirms that
 * the item came back ({@link #confirmEndByOwner}) and the renter confirms
 * that everything went well ({@link #confirmEndByRenter}). Each confirmation
 * is a boolean column, false when the booking is created; when the second
 * one arrives the booking goes to COMPLETED («Conclusa»). If one side never
 * confirms, BookingService concludes the booking by itself 14 days after the
 * end date (see {@code BookingService.completeOverdue}).
 *
 * <p>At the conclusion of a paid booking the platform pays the amount it
 * was holding to the owner and gives the deposit back to the renter: both
 * happen at the same moment, saved once in {@code depositReturnedAt}.
 */
@Entity
@Table(name = "bookings",
        indexes = @Index(name = "idx_bookings_item_dates", columnList = "item_id, start_date, end_date"))
@Check(name = "ck_bookings_dates", constraints = "end_date >= start_date")
@Check(name = "ck_bookings_price_positive", constraints = "price_per_day > 0")
@Check(name = "ck_bookings_deposit_not_negative", constraints = "deposit >= 0")
@Check(name = "ck_bookings_total_positive", constraints = "total > 0")
public class Booking {

    /** Largest value that fits in DECIMAL(8,2). */
    static final BigDecimal MAX_AMOUNT = new BigDecimal("999999.99");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "item_id", nullable = false, foreignKey = @ForeignKey(name = "fk_bookings_item"))
    private Item item;

    @ManyToOne(optional = false)
    @JoinColumn(name = "renter_id", nullable = false, foreignKey = @ForeignKey(name = "fk_bookings_renter"))
    private User renter;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "requested_at", nullable = false)
    private LocalDateTime requestedAt;

    /** As text, never as a number: see {@link Item}. IN_PROGRESS is the longest, 11 characters. */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", length = 11, nullable = false)
    private BookingStatus status;

    /** Copied from the item when the booking is created. DECIMAL(8,2). */
    @Column(name = "price_per_day", precision = 8, scale = 2, nullable = false)
    private BigDecimal pricePerDay;

    /** Copied from the item when the booking is created. DECIMAL(8,2). */
    @Column(name = "deposit", precision = 8, scale = 2, nullable = false)
    private BigDecimal deposit;

    /** pricePerDay × days, deposit excluded. DECIMAL(8,2). */
    @Column(name = "total", precision = 8, scale = 2, nullable = false)
    private BigDecimal total;

    /**
     * When the renter paid (task #193). Null until the booking is paid, so
     * the column is nullable; Hibernate adds it with ddl-auto=update.
     */
    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    /**
     * True once the owner has confirmed that the item came back (task #203).
     *
     * <p>{@code @ColumnDefault("false")} gives the column the default value
     * false in the database too. Without it a row inserted without this
     * column (the bookings already in MySQL when Hibernate adds the column,
     * or an INSERT written by hand in the schema tests) would be refused,
     * because the column is NOT NULL.
     */
    @ColumnDefault("false")
    @Column(name = "owner_confirmed_end", nullable = false)
    private boolean ownerConfirmedEnd;

    /** True once the renter has confirmed that the rental went well (task #203). Same default as above. */
    @ColumnDefault("false")
    @Column(name = "renter_confirmed_end", nullable = false)
    private boolean renterConfirmedEnd;

    /**
     * When a paid booking was concluded (task #203, criterion 12 of user
     * story #155): the deposit went back to the renter and, at the same
     * moment, the amount held by the platform went to the owner. Null while
     * the booking is not concluded, and also for a booking concluded without
     * being paid, because then there was no money to give back.
     */
    @Column(name = "deposit_returned_at")
    private LocalDateTime depositReturnedAt;

    /** Required by JPA. */
    protected Booking() {
    }

    /**
     * Creates a new PENDING booking, requested now, with price and deposit
     * copied from the item.
     *
     * @throws IllegalArgumentException if a value is null, the end comes before
     *         the start, or the total does not fit in DECIMAL(8,2)
     */
    //Definisco costruttore Booking (che servirà altrove) e a priori ci inserisco vincoli controllo cosi non ci sono problemi a monte
    public Booking(Item item, User renter, LocalDate startDate, LocalDate endDate) {
        if (item == null || renter == null) {
            throw new IllegalArgumentException("item and renter must not be null");
        }
        if (!Availability.isValidPeriod(startDate, endDate)) {
            throw new IllegalArgumentException("start and end date must not be null, and end must not be before start");
        }
        BigDecimal computedTotal = item.getPricePerDay().multiply(BigDecimal.valueOf(days(startDate, endDate)));
        if (computedTotal.compareTo(MAX_AMOUNT) > 0) {
            throw new IllegalArgumentException("total must not exceed " + MAX_AMOUNT);
        }
        this.item = item;
        this.renter = renter;
        this.startDate = startDate;
        this.endDate = endDate;
        this.pricePerDay = item.getPricePerDay();
        this.deposit = item.getDeposit();
        this.total = computedTotal;
        this.status = BookingStatus.PENDING;
        this.requestedAt = LocalDateTime.now();
        // Nobody has confirmed the end of a rental that has just been requested.
        this.ownerConfirmedEnd = false;
        this.renterConfirmedEnd = false;
    }

    /**
     * The owner accepts the request: the booking goes from PENDING
     * («In attesa») to CONFIRMED («Confermata»).
     *
     * <p>Only a request still waiting can be confirmed: a booking already
     * rejected, cancelled or confirmed cannot go back to CONFIRMED. The demo
     * data (task #101) uses this method to create its confirmed bookings, so
     * they follow the same path as a real one: created PENDING, then confirmed.
     *
     * @throws IllegalStateException if the booking is not PENDING
     */
    public void confirm() {
        if (status != BookingStatus.PENDING) {
            throw new IllegalStateException("only a PENDING booking can be confirmed, this one is " + status);
        }
        this.status = BookingStatus.CONFIRMED;
    }

    /**
     * The owner accepts the request with an agreed price per day (task #200,
     * user story #154): the booking goes from PENDING to CONFIRMED, as in
     * {@link #confirm()}, and the agreed price replaces the price per day
     * of the request.
     *
     * <p>The owner can only lower the price, never raise it: the agreed price
     * must be greater than zero and not greater than the price of the
     * request. The total is computed again as agreed price × days, with
     * {@link #getDays()}; the deposit does not change, because it is not
     * part of the rental price.
     *
     * <p>Like {@link #confirm()}, a wrong value is a programming error:
     * the service checks the price first and shows the messages of the
     * criteria, so here an exception means that the check was skipped.
     *
     * @throws IllegalStateException if the booking is not PENDING
     * @throws IllegalArgumentException if the agreed price is null, not greater
     *         than zero, greater than the price of the request, or has more
     *         than two decimals
     */
    public void confirm(BigDecimal agreedPricePerDay) {
        if (status != BookingStatus.PENDING) {
            throw new IllegalStateException("only a PENDING booking can be confirmed, this one is " + status);
        }
        if (!isValidAgreedPrice(agreedPricePerDay, pricePerDay)) {
            throw new IllegalArgumentException("the agreed price must be greater than 0 and not greater than "
                    + pricePerDay + ", with at most two decimals: " + agreedPricePerDay);
        }
        // Both checks passed: first the new values, then the status.
        this.pricePerDay = agreedPricePerDay;
        this.total = agreedPricePerDay.multiply(BigDecimal.valueOf(getDays()));
        this.status = BookingStatus.CONFIRMED;
    }

    /**
     * Rule of the agreed price (user story #154): greater than zero, not
     * greater than the price of the request, and with at most two decimals,
     * the cents of DECIMAL(8,2). Without the last rule the database would
     * round the price but not the total computed in Java (7.555 × 2 = 15.11,
     * while 7.56 × 2 = 15.12), and the two would disagree.
     */
    public static boolean isValidAgreedPrice(BigDecimal agreedPricePerDay, BigDecimal requestedPricePerDay) {
        if (agreedPricePerDay == null || requestedPricePerDay == null) {
            return false;
        }
        if (agreedPricePerDay.signum() <= 0) {
            return false;
        }
        if (agreedPricePerDay.compareTo(requestedPricePerDay) > 0) {
            return false;
        }
        // 8.50, 8.5 and 8.5000 are all fine: only the digits that are not zero count.
        return agreedPricePerDay.stripTrailingZeros().scale() <= 2;
    }

    public void reject() {
        if (status != BookingStatus.PENDING) {
            throw new IllegalStateException("only a PENDING booking can be rejected, this one is " + status);
        }
        this.status = BookingStatus.REJECTED;
    }

    /**
     * The booking is cancelled («Annullata») because an administrator deleted
     * its listing (task #211, user story #161, criterion 8).
     *
     * <p>Only a request still waiting or a rental confirmed can be cancelled.
     * Whether the confirmed rental has already started is up to the caller,
     * because the entity does not read the clock: the service cancels only
     * the ones that start after today, and leaves the others as they are.
     *
     * @throws IllegalStateException if the booking is not PENDING or CONFIRMED
     */
    public void cancel() {
        if (status != BookingStatus.PENDING && status != BookingStatus.CONFIRMED) {
            throw new IllegalStateException("only a PENDING or CONFIRMED booking can be cancelled, this one is "
                    + status);
        }
        this.status = BookingStatus.CANCELLED;
    }

    /**
     * The rental is concluded: the booking goes to COMPLETED («Conclusa»).
     *
     * <p>Only a rental that was confirmed (CONFIRMED, or IN_PROGRESS when a
     * later story uses it) can be concluded: a request still waiting, rejected
     * or cancelled never became a rental. The demo data (task #168) calls this
     * method too, so its concluded bookings follow the same path as a real
     * one: created PENDING, confirmed, paid, then concluded.
     *
     * <p>Like {@link #confirm()} it checks only the status: whether the
     * dates are over and the booking is paid is up to the caller, because
     * the entity does not read the clock.
     *
     * <p>Since task #203 the two confirmations ({@link #confirmEndByOwner},
     * {@link #confirmEndByRenter}) and the automatic conclusion after 14 days
     * ({@code BookingService.completeOverdue}) all end here, so the money of
     * a paid booking is settled in one place only: {@code depositReturnedAt}
     * gets the current date and time (criterion 12 of user story #155).
     *
     * @throws IllegalStateException if the booking is not CONFIRMED or IN_PROGRESS
     */
    public void complete() {
        if (status != BookingStatus.CONFIRMED && status != BookingStatus.IN_PROGRESS) {
            throw new IllegalStateException("only a CONFIRMED or IN_PROGRESS booking can be completed, this one is "
                    + status);
        }
        this.status = BookingStatus.COMPLETED;
        // Only a paid booking has money held by the platform: the deposit
        // goes back to the renter and the amount to the owner, now.
        if (isPaid()) {
            this.depositReturnedAt = LocalDateTime.now();
        }
    }

    /**
     * The owner confirms that the item came back («Oggetto restituito»,
     * task #203). If the renter has already confirmed too, the rental is
     * concluded.
     *
     * <p>The entity does not read the clock (see {@link #complete()}), so
     * the caller passes today's date: in the app it is BookingService, in
     * the tests a fixed day.
     *
     * @param today the current day, to check that the rental has started
     * @throws IllegalStateException if the end cannot be confirmed now (see
     *         {@link #checkEndCanBeConfirmed}) or the owner has already confirmed
     */
    public void confirmEndByOwner(LocalDate today) {
        checkEndCanBeConfirmed(today);
        if (ownerConfirmedEnd) {
            throw new IllegalStateException("the owner has already confirmed the end of this rental");
        }
        this.ownerConfirmedEnd = true;
        completeIfBothConfirmed();
    }

    /**
     * The renter confirms that the rental went well («Noleggio senza
     * problemi», task #203). If the owner has already confirmed too, the
     * rental is concluded. Same rules as {@link #confirmEndByOwner}.
     *
     * @param today the current day, to check that the rental has started
     * @throws IllegalStateException if the end cannot be confirmed now or the
     *         renter has already confirmed
     */
    public void confirmEndByRenter(LocalDate today) {
        checkEndCanBeConfirmed(today);
        if (renterConfirmedEnd) {
            throw new IllegalStateException("the renter has already confirmed the end of this rental");
        }
        this.renterConfirmedEnd = true;
        completeIfBothConfirmed();
    }

    /**
     * The rules shared by the two confirmations (task #203): the booking is
     * CONFIRMED («Confermata»), it is paid, and the rental has started, that
     * is its start date is today or earlier. As in {@link #confirm()} and
     * {@link #pay()}, a wrong call is a programming error: the buttons are
     * enabled only when the confirmation is allowed (see
     * {@code BookingService.canConfirmEnd}).
     */
    private void checkEndCanBeConfirmed(LocalDate today) {
        if (status != BookingStatus.CONFIRMED) {
            throw new IllegalStateException("only the end of a CONFIRMED booking can be confirmed, this one is "
                    + status);
        }
        if (!isPaid()) {
            throw new IllegalStateException("the booking is not paid yet");
        }
        if (startDate.isAfter(today)) {
            throw new IllegalStateException("the rental has not started yet, it starts on " + startDate);
        }
    }

    /** After a confirmation: when both sides have confirmed, the rental is concluded. */
    private void completeIfBothConfirmed() {
        if (ownerConfirmedEnd && renterConfirmedEnd) {
            complete();
        }
    }

    /**
     * The renter pays the booking (simulated payment, task #193): the
     * payment date and time is saved in {@code paidAt}.
     *
     * <p>Only a CONFIRMED booking not yet paid can be paid: a request still
     * waiting, rejected or cancelled has nothing to pay, and a booking
     * already paid must not be paid twice. As in {@link #confirm()}, a wrong
     * call is a programming error, because the «Paga» button is enabled only
     * when the payment is allowed (see {@code BookingService.canPay}).
     *
     * @throws IllegalStateException if the booking is not CONFIRMED or is already paid
     */
    public void pay() {
        if (status != BookingStatus.CONFIRMED) {
            throw new IllegalStateException("only a CONFIRMED booking can be paid, this one is " + status);
        }
        if (isPaid()) {
            throw new IllegalStateException("the booking is already paid, on " + paidAt);
        }
        this.paidAt = LocalDateTime.now();
    }

    /** True once the renter has paid, that is when the payment date is set. */
    public boolean isPaid() {
        return paidAt != null;
    }

    /** Number of days, both ends included: from 5 to 5 is 1, from 5 to 7 is 3. */
    public static long days(LocalDate startDate, LocalDate endDate) {
        return ChronoUnit.DAYS.between(startDate, endDate) + 1;
    }

    /** Number of days of this booking, both ends included. */
    public long getDays() {
        return days(startDate, endDate);
    }

    public Long getId() {
        return id;
    }

    public Item getItem() {
        return item;
    }

    public User getRenter() {
        return renter;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public LocalDateTime getRequestedAt() {
        return requestedAt;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public BigDecimal getPricePerDay() {
        return pricePerDay;
    }

    public BigDecimal getDeposit() {
        return deposit;
    }

    public BigDecimal getTotal() {
        return total;
    }

    /** Date and time of the payment, or null if the booking is not paid yet. */
    public LocalDateTime getPaidAt() {
        return paidAt;
    }

    /** True once the owner has confirmed the end of the rental. */
    public boolean isOwnerConfirmedEnd() {
        return ownerConfirmedEnd;
    }

    /** True once the renter has confirmed the end of the rental. */
    public boolean isRenterConfirmedEnd() {
        return renterConfirmedEnd;
    }

    /**
     * When the deposit went back to the renter and the payment to the owner,
     * or null if the booking is not concluded or was never paid.
     */
    public LocalDateTime getDepositReturnedAt() {
        return depositReturnedAt;
    }

    /** Same id, same row. See {@link City#equals(Object)}. */
    @Override
    public boolean equals(Object other) {
        //Vede se ogg è lo stesso (da indirizzo di memoria)
        if (this == other) {
            return true;
        }
        return other instanceof Booking booking && id != null && id.equals(booking.id);
    }

    /** Constant, see {@link City#hashCode()}. */
    @Override
    public int hashCode() {
        return Booking.class.hashCode();
    }

    @Override
    public String toString() {
        return "Booking[" + id + ", " + startDate + " - " + endDate + ", " + total + " EUR, " + status + "]";
    }
}
