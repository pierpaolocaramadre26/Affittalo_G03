package it.unicas.se.affittalo.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import it.unicas.se.affittalo.model.Message;

public interface MessageRepository extends JpaRepository<Message, Long> {

    /**
     * The chat between two users: the messages in both directions, from the
     * oldest to the most recent (user story #152, criteria 4 and 6). The two
     * users can be passed in either order: A-B and B-A are the same chat.
     *
     * <p>Two messages with the same date and time keep the order in which
     * they were saved ({@code id}).
     */
    @EntityGraph(attributePaths = {"sender", "recipient"})
    @Query("""
            select m
            from Message m
            where (m.sender.id = :userId and m.recipient.id = :otherId)
               or (m.sender.id = :otherId and m.recipient.id = :userId)
            order by m.sentAt asc, m.id asc
            """)
    List<Message> findChat(@Param("userId") Long userId, @Param("otherId") Long otherId);

    /**
     * The messages of the same chat sent after {@code after}, from the oldest:
     * the chat window (task #188) asks every 5 seconds for the messages newer
     * than the last one it shows (criterion 10).
     */
    @EntityGraph(attributePaths = {"sender", "recipient"})
    @Query("""
            select m
            from Message m
            where ((m.sender.id = :userId and m.recipient.id = :otherId)
                or (m.sender.id = :otherId and m.recipient.id = :userId))
              and m.sentAt > :after
            order by m.sentAt asc, m.id asc
            """)
    List<Message> findChatAfter(@Param("userId") Long userId, @Param("otherId") Long otherId,
                                @Param("after") LocalDateTime after);

    /**
     * The last message of each chat of a user, from the most recent (task #190,
     * user story #153): one message for every other user they wrote to or
     * received from.
     *
     * <p>A message is the last of its chat if no other message between the
     * same two users, in either direction, comes after it. As in
     * {@link #findChat}, with the same date and time the last one saved
     * ({@code id}) comes after.
     */
    @EntityGraph(attributePaths = {"sender", "recipient"})
    @Query("""
            select m
            from Message m
            where (m.sender.id = :userId or m.recipient.id = :userId)
              and not exists (
                  select n.id
                  from Message n
                  where ((n.sender.id = m.sender.id and n.recipient.id = m.recipient.id)
                      or (n.sender.id = m.recipient.id and n.recipient.id = m.sender.id))
                    and (n.sentAt > m.sentAt or (n.sentAt = m.sentAt and n.id > m.id)))
            order by m.sentAt desc, m.id desc
            """)
    List<Message> findLastOfEachChat(@Param("userId") Long userId);

    /**
     * How many unread messages a user has received, one row for each sender
     * (task #190). A sender whose messages are all read is missing from the result.
     */
    @Query("""
            select new it.unicas.se.affittalo.repository.UnreadCount(m.sender.id, count(m))
            from Message m
            where m.recipient.id = :userId
              and m.read = false
            group by m.sender.id
            """)
    List<UnreadCount> countUnreadBySender(@Param("userId") Long userId);

    /**
     * Marks as read the messages {@code recipientId} has received from
     * {@code senderId}, with a single UPDATE (task #190). The messages in the
     * other direction do not change: only their recipient can read them.
     *
     * <p>{@code @Transactional} because Spring Data opens a read-write
     * transaction by itself only for its own methods, such as {@code save}, and
     * not for a {@code @Query}.
     *
     * @return how many messages were unread
     */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Message m
            set m.read = true
            where m.sender.id = :senderId
              and m.recipient.id = :recipientId
              and m.read = false
            """)
    int markAsRead(@Param("senderId") Long senderId, @Param("recipientId") Long recipientId);
}
