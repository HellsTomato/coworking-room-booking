package ru.coworking.booking.web;

import org.springframework.http.HttpStatus;

/**
 * Ошибка прикладного уровня с собственным кодом ответа.
 *
 * <p>Используется там, где стандартного {@link org.springframework.web.server.ResponseStatusException}
 * недостаточно: клиенту нужен конкретный код ошибки, например
 * {@code BOOKING_NOT_CANCELLABLE}, а не общий {@code CONFLICT}.</p>
 */
public class ApiRequestException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public ApiRequestException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
