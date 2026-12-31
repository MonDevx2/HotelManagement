package com.bfhotel.hotel.repository;

import com.bfhotel.hotel.domain.InventoryItem;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface InventoryItemRepository extends JpaRepository<InventoryItem, Long> {
    List<InventoryItem> findByActiveTrueOrderByCategoryAscNameAsc();
    Optional<InventoryItem> findBySkuIgnoreCase(String sku);

    /** Locks the item, so two changes at once cannot overwrite each other's stock. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT i FROM InventoryItem i WHERE i.id = :id")
    java.util.Optional<InventoryItem> findByIdForUpdate(@org.springframework.data.repository.query.Param("id") Long id);
}
