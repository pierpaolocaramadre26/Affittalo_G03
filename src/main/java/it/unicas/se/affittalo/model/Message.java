package it.unicas.se.affittalo.model;

import java.time.LocalDateTime;

import org.hibernate.annotations.Check;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A message written by one user to another (user story #152, task #186).
 *
 * <h2>One chat for each pair of users</h2>
 * <p>The message does not point to an item: a chat is simply all the messages
 * between two users, in both directions (criterion 4: contacting the same owner
 * from another of their listings reopens the same chat). The listing the chat
 * was opened from only fills the first text in the field (criterion 5), see
 * {@code MessageService.firstTextFor}.
 *
 * <h2>The rules, checked twice</h2>
 * <p>As in {@link Item} and {@link Booking}: the constructor refuses wrong
 * values, and the database refuses them again (VARCHAR(1000) for the length,
 * a CHECK for the message to oneself). The texts the user reads are in
 * {@code MessageService}: here a wrong value is a programming error.
 */
@Entity
@Table(name = "messages",
        indexes = @Index(name = "idx_messages_users_date", columnList = "sender_id, recipient_id, sent_at"))
@Check(name = "ck_messages_not_to_self", constraints = "sender_id <> recipient_id")
public class Message {

    /** Criterion 8: up to 1000 characters, the 1001st is refused. */
    public static final int MAX_LENGTH = 1000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "sender_id", nullable = false, foreignKey = @ForeignKey(name = "fk_messages_sender"))
    private User sender;

    @ManyToOne(optional = false)
    @JoinColumn(name = "recipient_id", nullable = false, foreignKey = @ForeignKey(name = "fk_messages_recipient"))
    private User recipient;

    /** VARCHAR(1000): on MySQL with utf8mb4 the length counts characters, not bytes. */
    @Column(name = "body", length = MAX_LENGTH, nullable = false)
    private String body;

    @Column(name = "sent_at", nullable = false)
    private LocalDateTime sentAt;

    /** Required by JPA. */
    protected Message() {
    }

    /**
     * @param sentAt when the message was sent; the service passes the current
     *               time, the tests can pass any date to check the order
     * @throws IllegalArgumentException if a value is null, the text is blank or
     *         longer than {@link #MAX_LENGTH}, or sender and recipient are the same user
     */
    public Message(User sender, User recipient, String body, LocalDateTime sentAt) {
        if (sender == null || recipient == null || sentAt == null) {
            throw new IllegalArgumentException("sender, recipient and sentAt must not be null");
        }
        if (isSameUser(sender, recipient)) {
            throw new IllegalArgumentException("a user cannot write to themselves");
        }
        if (body == null || body.isBlank()) {
            throw new IllegalArgumentException("the text must not be blank");
        }
        if (length(body) > MAX_LENGTH) {
            throw new IllegalArgumentException("the text must not exceed " + MAX_LENGTH + " characters");
        }
        this.sender = sender;
        this.recipient = recipient;
        this.body = body;
        this.sentAt = sentAt;
    }

    /**
     * Length in characters as a person counts them, and as MySQL counts them in a
     * utf8mb4 VARCHAR. {@code String.length()} would count an emoji as 2.
     */
    public static int length(String text) {
        return text.codePointCount(0, text.length());
    }

    /** Same id: the same row of {@code users}. Two users not yet saved are never the same. */
    public static boolean isSameUser(User one, User other) {
        return one.getId() != null && one.getId().equals(other.getId());
    }

    public Long getId() {
        return id;
    }

    public User getSender() {
        return sender;
    }

    public User getRecipient() {
        return recipient;
    }

    public String getBody() {
        return body;
    }

    public LocalDateTime getSentAt() {
        return sentAt;
    }

    /** Same id, same row. See {@link City#equals(Object)}. */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        return other instanceof Message message && id != null && id.equals(message.id);
    }

    /** Constant, see {@link City#hashCode()}. */
    @Override
    public int hashCode() {
        return Message.class.hashCode();
    }

    @Override
    public String toString() {
        return "Message[" + id + ", " + sentAt + ", " + length(body) + " characters]";
    }
}
