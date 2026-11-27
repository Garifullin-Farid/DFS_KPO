package ru.dfs.coordinator.auth;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import ru.dfs.coordinator.common.ApiException;
import ru.dfs.coordinator.config.AppProperties;
import ru.dfs.coordinator.security.JwtService;
import ru.dfs.coordinator.user.User;
import ru.dfs.coordinator.user.UserRepository;

import java.util.Locale;

@Service
public class AuthService {

    private static final String BAD_CREDENTIALS = "Неверная почта или пароль";

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwtService;
    private final AppProperties props;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwtService, AppProperties props) {
        this.users = users;
        this.encoder = encoder;
        this.jwtService = jwtService;
        this.props = props;
    }

    public AuthResponse register(RegisterRequest request) {
        String email = normalize(request.email());
        if (users.existsByEmail(email)) {
            throw emailTaken();
        }
        User user = new User(email, encoder.encode(request.password()), props.defaultQuotaBytes());
        try {
            user = users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw emailTaken();
        }
        return issue(user);
    }

    public AuthResponse login(LoginRequest request) {
        User user = users.findByEmail(normalize(request.email()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, BAD_CREDENTIALS));
        if (!encoder.matches(request.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, BAD_CREDENTIALS);
        }
        return issue(user);
    }

    private AuthResponse issue(User user) {
        String token = jwtService.generate(user.getId(), user.getEmail());
        return new AuthResponse(token, jwtService.ttlSeconds(), user.getEmail());
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static ApiException emailTaken() {
        return new ApiException(HttpStatus.CONFLICT, "Пользователь с такой почтой уже зарегистрирован");
    }
}
