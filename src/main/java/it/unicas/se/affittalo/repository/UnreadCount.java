package it.unicas.se.affittalo.repository;

/**
 * How many messages of one sender the recipient has not read yet, read by
 * {@link MessageRepository#countUnreadBySender} (task #190).
 *
 * @param senderId id of the user who wrote the messages
 * @param unread   how many of them are unread, at least 1
 */
public record UnreadCount(Long senderId, long unread) {
}
