package ru.coworking.booking.web;

import ru.coworking.booking.domain.User;

/** Публичные данные пользователя: без хэша пароля. */
public record UserResponse(Long userId, String email, String fullName, String role) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getDisplayName(),
                user.getRole().name());
    }
}
