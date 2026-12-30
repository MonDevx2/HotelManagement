package com.bfhotel.hotel.repository;

import com.bfhotel.hotel.domain.InventoryItem;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface InventoryItemRepository extends JpaRepository<InventoryItem, Long> {
    List<InventoryItem> findByActiveTrueOrderByCategoryAscNameAsc();
    Optional<InventoryItem> findBySkuIgnoreCase(String sku);
}
