package com.bfhotel.hotel.repository;

import com.bfhotel.hotel.domain.HousekeepingLog;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface HousekeepingLogRepository extends JpaRepository<HousekeepingLog, Long> {
    List<HousekeepingLog> findByRoomIdOrderByCreatedAtDesc(Long roomId);
}
