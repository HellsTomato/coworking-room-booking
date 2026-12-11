package ru.coworking.booking.service;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ru.coworking.booking.domain.Booking;
import ru.coworking.booking.domain.BookingStatus;
import ru.coworking.booking.domain.Room;
import ru.coworking.booking.domain.User;
import ru.coworking.booking.repository.BookingRepository;
import ru.coworking.booking.repository.RoomRepository;
import ru.coworking.booking.repository.UserRepository;
import ru.coworking.booking.web.ApiRequestException;
import ru.coworking.booking.web.CreateBookingRequest;

/**
 * Правила работы с бронями: FR-3 (создание), FR-4 (отмена), FR-6 (список пользователя).
 */
@Service
public class BookingService {

    private final BookingRepository bookingRepository;
    private final RoomRepository roomRepository;
    private final UserRepository userRepository;

    public BookingService(BookingRepository bookingRepository, RoomRepository roomRepository,
                          UserRepository userRepository) {
        this.bookingRepository = bookingRepository;
        this.roomRepository = roomRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public Booking create(CreateBookingRequest request, String email) {
        if (!request.timeFrom().isBefore(request.timeTo())) {
            throw new ApiRequestException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "timeFrom must be before timeTo");
        }
        if (request.date().isBefore(LocalDate.now())) {
            throw new ApiRequestException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Date cannot be in the past");
        }

        Room room = roomRepository.findById(request.roomId())
                .orElseThrow(() -> new ApiRequestException(HttpStatus.BAD_REQUEST,
                        "VALIDATION_ERROR", "Room does not exist"));
        if (room.isArchived()) {
            throw new ApiRequestException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Room is archived");
        }

        User user = currentUser(email);
        OffsetDateTime startsAt = request.date().atTime(request.timeFrom());
        OffsetDateTime endsAt = request.date().atTime(request.timeTo());
        if (bookingRepository.existsByRoomIdAndStatusInAndStartsAtLessThanAndEndsAtGreaterThan(
                room.getId(), EnumSet.of(BookingStatus.PENDING, BookingStatus.CONFIRMED),
                endsAt, startsAt)) {
            throw new ApiRequestException(HttpStatus.CONFLICT, "BOOKING_TIME_CONFLICT",
                    "Room is already booked for the requested time slot");
        }

        return bookingRepository.save(new Booking(user, room, startsAt, endsAt,
                BookingStatus.PENDING));
    }

    /**
     * Отмена собственной брони: FR-4, US-4.
     *
     * <p>Бронь другого пользователя отклоняется с {@code 403}, уже отменённая или
     * отклонённая — с {@code 409 BOOKING_NOT_CANCELLABLE}, начавшаяся — с
     * {@code 409 BOOKING_ALREADY_STARTED}.</p>
     */
    @Transactional
    public Booking cancel(Long bookingId, String email) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ApiRequestException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Booking not found"));
        if (!booking.getUser().getEmail().equalsIgnoreCase(email)) {
            throw new ApiRequestException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Booking belongs to another user");
        }
        if (booking.getStatus() != BookingStatus.PENDING
                && booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new ApiRequestException(HttpStatus.CONFLICT, "BOOKING_NOT_CANCELLABLE",
                    "Only pending or confirmed booking can be cancelled");
        }
        if (!booking.getStartsAt().isAfter(OffsetDateTime.now())) {
            throw new ApiRequestException(HttpStatus.CONFLICT, "BOOKING_ALREADY_STARTED",
                    "Booking has already started");
        }
        booking.cancel();
        return booking;
    }

    /** Список броней текущего пользователя: FR-6, US-6. */
    @Transactional(readOnly = true)
    public List<Booking> myBookings(String email, String scope) {
        Collection<BookingStatus> statuses = statusesForScope(scope);
        List<Booking> bookings = new ArrayList<>(
                bookingRepository.findByUserEmailAndStatusIn(email, statuses));
        bookings.sort(Comparator.comparing(Booking::getStartsAt).reversed());
        return bookings;
    }

    private static Collection<BookingStatus> statusesForScope(String scope) {
        String normalized = scope == null ? "active" : scope.trim().toLowerCase();
        return switch (normalized) {
            case "active" -> EnumSet.of(BookingStatus.PENDING, BookingStatus.CONFIRMED);
            case "history" -> EnumSet.of(BookingStatus.CANCELLED, BookingStatus.REJECTED,
                    BookingStatus.COMPLETED);
            default -> throw new ApiRequestException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Unknown scope: " + scope);
        };
    }

    private User currentUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ApiRequestException(HttpStatus.UNAUTHORIZED,
                        "UNAUTHORIZED", "User does not exist"));
    }
}
