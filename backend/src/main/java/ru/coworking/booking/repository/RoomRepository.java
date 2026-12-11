package ru.coworking.booking.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import ru.coworking.booking.domain.Room;

public interface RoomRepository extends JpaRepository<Room, Long> {

    List<Room> findByArchivedFalseOrderByNameAsc();

    List<Room> findAllByOrderByNameAsc();
}
