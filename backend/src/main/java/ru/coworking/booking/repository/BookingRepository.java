package ru.coworking.booking.repository;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import ru.coworking.booking.domain.Booking;
import ru.coworking.booking.domain.BookingStatus;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    boolean existsByRoomIdAndStatusInAndStartsAtLessThanAndEndsAtGreaterThan(
            Long roomId,
            Collection<BookingStatus> statuses,
            OffsetDateTime endsAt,
            OffsetDateTime startsAt);

    /** Брони с указанными статусами, пересекающиеся с интервалом: нужны для FR-2. */
    List<Booking> findByStatusInAndStartsAtLessThanAndEndsAtGreaterThan(
            Collection<BookingStatus> statuses,
            OffsetDateTime endsAt,
            OffsetDateTime startsAt);

    /** Брони пользователя по email с нужными статусами: нужны для FR-4 и FR-6. */
    List<Booking> findByUserEmailAndStatusIn(String email, Collection<BookingStatus> statuses);
}
