package ru.coworking.booking.security;

/**
 * Проверенные данные JWT-токена: email пользователя, его идентификатор, роль и срок действия.
 */
public record JwtClaims(String email, Long userId, String role, long expiresAt) {
}
