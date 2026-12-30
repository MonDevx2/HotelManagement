package com.grandaurora.hotel.repository;

import com.grandaurora.hotel.domain.Enums;
import com.grandaurora.hotel.domain.MaintenanceTicket;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MaintenanceTicketRepository extends JpaRepository<MaintenanceTicket, Long> {
    List<MaintenanceTicket> findAllByOrderByCreatedAtDesc();
    long countByStatusIn(List<Enums.MaintenanceStatus> statuses);
}
