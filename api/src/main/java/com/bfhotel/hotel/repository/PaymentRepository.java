package com.bfhotel.hotel.repository;

import com.bfhotel.hotel.domain.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    List<Payment> findByReservationIdOrderByPaidAtDesc(Long reservationId);
    List<Payment> findAllByOrderByPaidAtDesc();
}
