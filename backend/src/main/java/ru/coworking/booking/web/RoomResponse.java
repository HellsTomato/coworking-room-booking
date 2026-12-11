package ru.coworking.booking.web;

import ru.coworking.booking.domain.Room;

/** Публичное представление комнаты для каталога и администрирования. */
public record RoomResponse(Long id, String name, int capacity, String equipment, boolean archived) {

    public static RoomResponse from(Room room) {
        return new RoomResponse(room.getId(), room.getName(), room.getCapacity(),
                room.getEquipment(), room.isArchived());
    }
}
