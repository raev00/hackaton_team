package kg.tickets.repository;

import kg.tickets.model.User;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

/** SQL для пользователей. Значения передаются через ?, это защита от SQL-инъекций. */
@Repository
public class UserRepository {
    private final JdbcClient jdbc;

    public UserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long create(String email, String name, String passwordHash) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO users(email, name, password_hash, created_at) VALUES (?, ?, ?, ?)")
                .params(email, name, passwordHash, LocalDateTime.now())
                .update(keys, "id");
        return keys.getKey().longValue();
    }

    public Optional<User> findByEmail(String email) {
        return jdbc.sql("SELECT id, email, name, password_hash FROM users WHERE email = ?")
                .params(email)
                .query((rs, n) -> new User(rs.getLong("id"), rs.getString("email"),
                        rs.getString("name"), rs.getString("password_hash")))
                .optional();
    }
}
