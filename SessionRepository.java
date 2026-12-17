package kg.tickets.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

/** SQL для входов (токенов). */
@Repository
public class SessionRepository {
    private final JdbcClient jdbc;

    public SessionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void create(String tokenHash, long userId, LocalDateTime expiresAt) {
        jdbc.sql("INSERT INTO sessions(token_hash, user_id, expires_at) VALUES (?, ?, ?)")
                .params(tokenHash, userId, expiresAt)
                .update();
    }

    public Optional<Long> findUserId(String tokenHash) {
        return jdbc.sql("SELECT user_id FROM sessions WHERE token_hash = ? AND expires_at > ?")
                .params(tokenHash, LocalDateTime.now())
                .query((rs, n) -> rs.getLong("user_id"))
                .optional();
    }

    public void delete(String tokenHash) {
        jdbc.sql("DELETE FROM sessions WHERE token_hash = ?").params(tokenHash).update();
    }
}
