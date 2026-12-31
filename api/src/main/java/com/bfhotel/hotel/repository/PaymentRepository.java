package com.bfhotel.hotel.repository;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.Payment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.id = :id")
    Optional<Payment> findByIdForUpdate(@Param("id") Long id);

    long countByReservationIdAndStatus(Long reservationId, Enums.PaymentStatus status);
    List<Payment> findByReservationIdOrderByPaidAtDesc(Long reservationId);
    List<Payment> findAllByOrderByPaidAtDesc();

    /** Completed payments that one member of staff received or approved within a period. */
    @Query("""
        SELECT p FROM Payment p
        WHERE p.status = 'COMPLETED' AND p.receivedBy = :userId
          AND p.verifiedAt >= :from AND p.verifiedAt < :to
        ORDER BY p.verifiedAt
    """)
    List<Payment> findShift(@Param("userId") Long userId, @Param("from") Instant from, @Param("to") Instant to);
}
