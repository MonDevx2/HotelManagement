package com.bfhotel.hotel.repository;

import com.bfhotel.hotel.domain.NotificationLog;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface NotificationLogRepository extends JpaRepository<NotificationLog, Long> {
    List<NotificationLog> findTop100ByOrderByCreatedAtDesc();
    List<NotificationLog> findByReservationIdOrderByCreatedAtDesc(Long reservationId);
}
