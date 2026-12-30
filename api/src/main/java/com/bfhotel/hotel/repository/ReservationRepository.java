package com.bfhotel.hotel.repository;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.Reservation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
    Optional<Reservation> findByConfirmationCodeIgnoreCase(String code);
    List<Reservation> findAllByOrderByCreatedAtDesc();
    List<Reservation> findByStatusOrderByCheckInDateAsc(Enums.ReservationStatus status);

    @Query("""
        SELECT r FROM Reservation r
        WHERE r.status IN ('PENDING', 'CONFIRMED', 'CHECKED_IN')
          AND r.checkInDate < :checkOut
          AND r.checkOutDate > :checkIn
    """)
    List<Reservation> findOverlappingActive(@Param("checkIn") LocalDate checkIn,
                                            @Param("checkOut") LocalDate checkOut);

    long countByCheckInDateAndStatusIn(LocalDate date, List<Enums.ReservationStatus> statuses);
    long countByCheckOutDateAndStatusIn(LocalDate date, List<Enums.ReservationStatus> statuses);
}
