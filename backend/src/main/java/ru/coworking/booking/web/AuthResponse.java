package ru.coworking.booking.web;

/** Ответ регистрации и входа: JWT и публичные данные пользователя. */
public record AuthResponse(String token, UserResponse user) {
}
