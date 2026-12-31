package com.bfhotel.hotel.repository;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.Reservation;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
    Optional<Reservation> findByConfirmationCodeIgnoreCase(String code);

    Optional<Reservation> findByPartnerReference(String partnerReference);
    List<Reservation> findByPartnerReferenceIsNotNullAndUpdatedAtGreaterThanEqualOrderByUpdatedAtAsc(Instant since, Limit limit);

    /** Locks the booking, so concurrent payments and charges cannot overwrite each other's totals. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Reservation r WHERE r.id = :id")
    Optional<Reservation> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Reservation r WHERE UPPER(r.confirmationCode) = UPPER(:code)")
    Optional<Reservation> findByCodeForUpdate(@Param("code") String code);

    @Query("SELECT r.id FROM Reservation r WHERE r.status = 'PENDING' AND r.paidAmount = 0 AND r.depositDueAt < :now")
    List<Long> findIdsWithOverdueDeposit(@Param("now") Instant now);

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

    List<Reservation> findByActualCheckInGreaterThanEqualAndActualCheckInLessThanOrderByActualCheckIn(Instant from, Instant to);

    long countByCheckInDateAndStatusIn(LocalDate date, List<Enums.ReservationStatus> statuses);
    long countByCheckOutDateAndStatusIn(LocalDate date, List<Enums.ReservationStatus> statuses);
}
