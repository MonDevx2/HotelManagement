package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.InventoryItem;
import com.bfhotel.hotel.domain.ReservationCharge;
import com.bfhotel.hotel.domain.StockMovement;
import com.bfhotel.hotel.repository.InventoryItemRepository;
import com.bfhotel.hotel.repository.StockMovementRepository;
import com.bfhotel.hotel.service.AuditLogService;
import com.bfhotel.hotel.service.ReservationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/v1/inventory")
public class InventoryController {
    private final InventoryItemRepository itemRepo;
    private final StockMovementRepository movementRepo;
    private final ReservationService reservationService;
    private final AuditLogService auditLogService;

    public InventoryController(InventoryItemRepository itemRepo,
                               StockMovementRepository movementRepo,
                               ReservationService reservationService,
                               AuditLogService auditLogService) {
        this.itemRepo = itemRepo;
        this.movementRepo = movementRepo;
        this.reservationService = reservationService;
        this.auditLogService = auditLogService;
    }

    public record CreateItemRequest(
            @NotBlank String sku,
            @NotBlank String name,
            @NotNull Enums.InventoryCategory category,
            @NotNull BigDecimal unitPrice,
            int stockQty,
            int reorderLevel
    ) {}

    public record AdjustStockRequest(int deltaQty, @NotBlank String reason) {}
    public record ChargeFolioRequest(@NotNull Long reservationId, @NotNull Long itemId, int quantity) {}

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST','HOUSEKEEPING')")
    public List<InventoryItem> list() {
        return itemRepo.findByActiveTrueOrderByCategoryAscNameAsc();
    }

    @GetMapping("/movements")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST','HOUSEKEEPING')")
    public List<StockMovement> movements() {
        return movementRepo.findTop100ByOrderByCreatedAtDesc();
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public InventoryItem create(@Valid @RequestBody CreateItemRequest req) {
        InventoryItem item = new InventoryItem();
        item.setSku(req.sku().trim().toUpperCase());
        item.setName(req.name().trim());
        item.setCategory(req.category());
        item.setUnitPrice(req.unitPrice());
        item.setStockQty(Math.max(0, req.stockQty()));
        item.setReorderLevel(Math.max(0, req.reorderLevel()));
        item = itemRepo.save(item);
        if (item.getStockQty() > 0) {
            movementRepo.save(new StockMovement(item, item.getStockQty(), "ยอดตั้งต้นคลังสินค้า", null, auditLogService.currentUserId()));
        }
        auditLogService.log("CREATE_INVENTORY", "INVENTORY", item.getSku(), "เพิ่มสินค้า " + item.getName());
        return item;
    }

    @PostMapping("/{id}/adjust")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST','HOUSEKEEPING')")
    @Transactional
    public InventoryItem adjust(@PathVariable Long id, @Valid @RequestBody AdjustStockRequest req) {
        InventoryItem item = itemRepo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบสินค้า"));
        int nextQty = item.getStockQty() + req.deltaQty();
        if (nextQty < 0) {
            throw new IllegalStateException("สต็อกคงเหลือไม่เพียงพอ (คงเหลือ " + item.getStockQty() + ")");
        }
        item.setStockQty(nextQty);
        item = itemRepo.save(item);
        movementRepo.save(new StockMovement(item, req.deltaQty(), req.reason(), null, auditLogService.currentUserId()));
        auditLogService.log("ADJUST_STOCK", "INVENTORY", item.getSku(),
                "ปรับสต็อก " + req.deltaQty() + " (" + req.reason() + ") คงเหลือ " + nextQty);
        return item;
    }

    @PostMapping("/charge-folio")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    @Transactional
    public Map<String, Object> chargeToFolio(@Valid @RequestBody ChargeFolioRequest req) {
        int qty = Math.max(1, req.quantity());
        InventoryItem item = itemRepo.findById(req.itemId())
                .orElseThrow(() -> new NoSuchElementException("ไม่พบสินค้า"));
        if (item.getStockQty() < qty) {
            throw new IllegalStateException("สต็อก " + item.getName() + " ไม่เพียงพอ (คงเหลือ " + item.getStockQty() + ")");
        }
        item.setStockQty(item.getStockQty() - qty);
        itemRepo.save(item);
        movementRepo.save(new StockMovement(item, -qty, "เบิกเข้าบิลห้องพัก (Folio)", req.reservationId(), auditLogService.currentUserId()));

        Enums.ChargeCategory cat = item.getCategory() == Enums.InventoryCategory.MINIBAR
                ? Enums.ChargeCategory.MINIBAR
                : Enums.ChargeCategory.OTHER;
        ReservationCharge charge = reservationService.addCharge(
                req.reservationId(), cat, item.getName(), qty, item.getUnitPrice(), auditLogService.currentUserId());

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("charge", charge);
        res.put("item", item);
        return res;
    }
}
