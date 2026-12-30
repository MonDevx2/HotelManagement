package com.grandaurora.hotel.repository;

import com.grandaurora.hotel.domain.ReservationCharge;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ReservationChargeRepository extends JpaRepository<ReservationCharge, Long> {
    List<ReservationCharge> findByReservationIdOrderByChargedAtDesc(Long reservationId);
}
