package it.unicas.se.affittalo.service;

import java.time.LocalDateTime;

import it.unicas.se.affittalo.model.User;

/**
 * One row of the list of chats of the logged-in user (task #190, user story #153).
 *
 * @param other       the user the chat is with
 * @param lastMessage text of the most recent message, whoever of the two wrote it
 * @param lastSentAt  when that message was sent
 * @param unread      how many messages received from {@code other} are still unread;
 *                    the messages sent by the logged-in user never count
 */
public record ChatSummary(User other, String lastMessage, LocalDateTime lastSentAt, long unread) {
}
