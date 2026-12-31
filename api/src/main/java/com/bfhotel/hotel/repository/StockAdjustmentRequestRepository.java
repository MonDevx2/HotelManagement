package com.bfhotel.hotel.repository;

import com.bfhotel.hotel.domain.StockAdjustmentRequest;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StockAdjustmentRequestRepository extends JpaRepository<StockAdjustmentRequest, Long> {
    List<StockAdjustmentRequest> findTop100ByOrderByRequestedAtDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM StockAdjustmentRequest r WHERE r.id = :id")
    Optional<StockAdjustmentRequest> findByIdForUpdate(@Param("id") Long id);
}
