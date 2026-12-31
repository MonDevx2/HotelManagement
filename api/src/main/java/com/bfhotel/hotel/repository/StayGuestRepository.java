package com.bfhotel.hotel.repository;

import com.bfhotel.hotel.domain.StayGuest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface StayGuestRepository extends JpaRepository<StayGuest, Long> {
    List<StayGuest> findByReservationIdOrderById(Long reservationId);
    int countByReservationId(Long reservationId);

    /** Everyone in the bookings that checked in during this time. */
    @Query("""
        SELECT g FROM StayGuest g JOIN FETCH g.reservation r
        WHERE r.actualCheckIn >= :from AND r.actualCheckIn < :to
        ORDER BY r.actualCheckIn, g.id
    """)
    List<StayGuest> findArrivedBetween(@Param("from") Instant from, @Param("to") Instant to);

    /** Bookings that were cancelled or never used, and stays that ended before this day. */
    @Modifying
    @Query("""
        DELETE FROM StayGuest g WHERE g.reservation.id IN (
            SELECT r.id FROM Reservation r
            WHERE r.status IN ('CANCELLED', 'NO_SHOW') OR (r.status = 'CHECKED_OUT' AND r.checkOutDate < :endedBefore))
    """)
    int deleteNoLongerNeeded(@Param("endedBefore") LocalDate endedBefore);
}
