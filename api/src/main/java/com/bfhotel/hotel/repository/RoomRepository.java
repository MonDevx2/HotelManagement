package com.bfhotel.hotel.repository;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.Room;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface RoomRepository extends JpaRepository<Room, Long> {
    Optional<Room> findByRoomNumber(String roomNumber);
    List<Room> findByActiveTrueOrderByFloorAscRoomNumberAsc();
    List<Room> findByRoomTypeIdAndActiveTrueOrderByRoomNumberAsc(Long roomTypeId);
    long countByActiveTrueAndStatus(Enums.RoomStatus status);
    long countByActiveTrueAndHousekeepingStatus(Enums.HousekeepingStatus status);
    long countByActiveTrue();
}
