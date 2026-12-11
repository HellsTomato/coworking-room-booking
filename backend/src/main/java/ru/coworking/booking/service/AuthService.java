package ru.coworking.booking.service;

import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import ru.coworking.booking.domain.Role;
import ru.coworking.booking.domain.User;
import ru.coworking.booking.repository.UserRepository;
import ru.coworking.booking.security.JwtService;
import ru.coworking.booking.web.AuthResponse;
import ru.coworking.booking.web.LoginRequest;
import ru.coworking.booking.web.RegisterRequest;
import ru.coworking.booking.web.UserResponse;

/**
 * Регистрация и вход пользователя: реализует FR-1 и сценарий US-1.
 *
 * <p>Пароль хранится только как bcrypt-хэш (NFR-3), исходное значение в базу не попадает.
 * И email, и пароль проверяются одинаково: неверная пара даёт {@code 401 UNAUTHORIZED}
 * без подсказки, какое поле не совпало.</p>
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.findByEmail(email).isPresent()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Email is already registered");
        }

        User user = userRepository.save(new User(email,
                passwordEncoder.encode(request.password()),
                request.fullName().trim(),
                Role.EMPLOYEE));
        return new AuthResponse(jwtService.issue(user), UserResponse.from(user));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(normalizeEmail(request.email()))
                .orElseThrow(AuthService::invalidCredentials);
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw invalidCredentials();
        }
        return new AuthResponse(jwtService.issue(user), UserResponse.from(user));
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static ResponseStatusException invalidCredentials() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
    }
}
