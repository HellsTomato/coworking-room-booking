package ru.coworking.booking.service;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ru.coworking.booking.domain.Booking;
import ru.coworking.booking.domain.BookingStatus;
import ru.coworking.booking.domain.Room;
import ru.coworking.booking.repository.BookingRepository;
import ru.coworking.booking.repository.RoomRepository;
import ru.coworking.booking.web.ApiRequestException;

/**
 * Поиск комнат для каталога: реализует FR-2 и сценарий US-2.
 *
 * <p>Комната попадает в выдачу, если она не архивная, её вместимость не меньше
 * запрошенной, оборудование содержит искомую подстроку и на запрошенный интервал
 * нет пересекающихся {@code PENDING} или {@code CONFIRMED} броней.</p>
 */
@Service
public class RoomService {

    private final RoomRepository roomRepository;
    private final BookingRepository bookingRepository;

    public RoomService(RoomRepository roomRepository, BookingRepository bookingRepository) {
        this.roomRepository = roomRepository;
        this.bookingRepository = bookingRepository;
    }

    @Transactional(readOnly = true)
    public java.util.List<Room> search(Integer capacity, String equipment,
                                       OffsetDateTime from, OffsetDateTime to,
                                       boolean includeArchived) {
        if ((from == null) != (to == null)) {
            throw new ApiRequestException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Both interval bounds from and to are required");
        }
        if (from != null && !from.isBefore(to)) {
            throw new ApiRequestException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Interval start must be before interval end");
        }

        java.util.List<Room> rooms = includeArchived
                ? roomRepository.findAllByOrderByNameAsc()
                : roomRepository.findByArchivedFalseOrderByNameAsc();

        Set<Long> busyRoomIds = intervalRoomIds(from, to);
        int minCapacity = capacity == null ? 0 : capacity;
        String needle = equipment == null ? "" : equipment.trim().toLowerCase(Locale.ROOT);

        return rooms.stream()
                .filter(room -> minCapacity <= 0 || room.getCapacity() >= minCapacity)
                .filter(room -> needle.isEmpty()
                        || room.getEquipment().toLowerCase(Locale.ROOT).contains(needle))
                .filter(room -> !busyRoomIds.contains(room.getId()))
                .sorted(Comparator.comparing(Room::getName))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Room get(Long roomId) {
        return roomRepository.findById(roomId)
                .orElseThrow(() -> new ApiRequestException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Room not found"));
    }

    private Set<Long> intervalRoomIds(OffsetDateTime from, OffsetDateTime to) {
        if (from == null || to == null) {
            return Set.of();
        }
        java.util.List<Booking> overlapping = bookingRepository
                .findByStatusInAndStartsAtLessThanAndEndsAtGreaterThan(
                        Set.of(BookingStatus.PENDING, BookingStatus.CONFIRMED), to, from);
        return overlapping.stream()
                .map(booking -> booking.getRoom().getId())
                .collect(Collectors.toSet());
    }
}
