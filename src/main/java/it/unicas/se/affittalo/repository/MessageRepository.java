package it.unicas.se.affittalo.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
}
