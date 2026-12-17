package kg.tickets.service;

import kg.tickets.dto.LoginRequest;
import kg.tickets.dto.RegisterRequest;
import kg.tickets.dto.TokenResponse;
import kg.tickets.dto.UserResponse;
import kg.tickets.exception.ApiException;
import kg.tickets.model.User;
import kg.tickets.repository.SessionRepository;
import kg.tickets.repository.UserRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Locale;

/** Регистрация, вход, выход и проверка токена. */
@Service
public class AuthService {
    private final UserRepository users;
    private final SessionRepository sessions;

    public AuthService(UserRepository users, SessionRepository sessions) {
        this.users = users;
        this.sessions = sessions;
    }

    public UserResponse register(RegisterRequest r) {
        String email = Check.text(r.email(), "email", 200).toLowerCase(Locale.ROOT);
        String name = Check.text(r.name(), "name", 100);
        String password = Check.text(r.password(), "password", 100);
        if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) throw new ApiException(400, "Неверный email");
        if (password.length() < 8) throw new ApiException(400, "Пароль должен быть не короче 8 символов");
        try {
            long id = users.create(email, name, PasswordHasher.hash(password));
            return new UserResponse(id, email, name);
        } catch (DuplicateKeyException e) {
            throw new ApiException(409, "Такой email уже зарегистрирован");
        }
    }

    public TokenResponse login(LoginRequest r) {
        String email = Check.text(r.email(), "email", 200).toLowerCase(Locale.ROOT);
        String password = Check.text(r.password(), "password", 100);

        User user = users.findByEmail(email)
                .filter(u -> PasswordHasher.matches(password, u.passwordHash()))
                .orElseThrow(() -> new ApiException(401, "Неверный email или пароль"));

        String token = PasswordHasher.newToken();
        sessions.create(hashToken(token), user.id(), LocalDateTime.now().plusDays(7));
        return new TokenResponse(token);
    }

    public void logout(String header) {
        requireUser(header);
        sessions.delete(hashToken(token(header)));
    }

    /** Возвращает id вошедшего пользователя или ошибку 401. */
    public long requireUser(String header) {
        String token = token(header);
        if (token != null) {
            var userId = sessions.findUserId(hashToken(token));
            if (userId.isPresent()) return userId.get();
        }
        throw new ApiException(401, "Сначала войдите в аккаунт");
    }

    private static String token(String header) {
        return header != null && header.startsWith("Bearer ") ? header.substring(7).trim() : null;
    }

    private static String hashToken(String token) {
        return PasswordHasher.sha256(token.getBytes(StandardCharsets.UTF_8));
    }
}
