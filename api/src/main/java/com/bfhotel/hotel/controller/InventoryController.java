package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.InventoryItem;
import com.bfhotel.hotel.domain.ReservationCharge;
import com.bfhotel.hotel.domain.StockAdjustmentRequest;
import com.bfhotel.hotel.domain.StockMovement;
import com.bfhotel.hotel.repository.InventoryItemRepository;
import com.bfhotel.hotel.repository.StockAdjustmentRequestRepository;
import com.bfhotel.hotel.repository.StockMovementRepository;
import com.bfhotel.hotel.service.AuditLogService;
import com.bfhotel.hotel.service.ReservationService;
import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
    private final StockAdjustmentRequestRepository requestRepo;
    private final EntityManager entityManager;
    private final ReservationService reservationService;
    private final AuditLogService auditLogService;

    public InventoryController(InventoryItemRepository itemRepo,
                               StockMovementRepository movementRepo,
                               StockAdjustmentRequestRepository requestRepo,
                               EntityManager entityManager,
                               ReservationService reservationService,
                               AuditLogService auditLogService) {
        this.itemRepo = itemRepo;
        this.movementRepo = movementRepo;
        this.requestRepo = requestRepo;
        this.entityManager = entityManager;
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

    public record AdjustStockRequest(int deltaQty, @NotBlank @Size(max = 200) String reason) {}
    public record WithdrawRequest(@Min(1) int quantity, @NotBlank @Size(max = 200) String reason) {}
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

    /** Corrects or refills the stock. Housekeeping asks for this through /adjustments instead. */
    @PostMapping("/{id}/adjust")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    @Transactional
    public InventoryItem adjust(@PathVariable Long id, @Valid @RequestBody AdjustStockRequest req) {
        return changeStock(id, req.deltaQty(), req.reason(), "ADJUST_STOCK");
    }

    /** Takes items out for use. */
    @PostMapping("/{id}/withdraw")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST','HOUSEKEEPING')")
    @Transactional
    public InventoryItem withdraw(@PathVariable Long id, @Valid @RequestBody WithdrawRequest req) {
        return changeStock(id, -req.quantity(), "เบิกใช้: " + req.reason().trim(), "WITHDRAW_STOCK");
    }

    @GetMapping("/adjustments")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST','HOUSEKEEPING')")
    public List<StockAdjustmentRequest> adjustmentRequests() {
        return requestRepo.findTop100ByOrderByRequestedAtDesc();
    }

    @PostMapping("/{id}/adjustments")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST','HOUSEKEEPING')")
    public StockAdjustmentRequest requestAdjustment(@PathVariable Long id, @Valid @RequestBody AdjustStockRequest req) {
        if (req.deltaQty() == 0) {
            throw new IllegalArgumentException("กรุณาใส่จำนวนที่ต้องการปรับ");
        }
        InventoryItem item = itemRepo.findById(id).orElseThrow(() -> new NoSuchElementException("ไม่พบสินค้า"));
        StockAdjustmentRequest request = requestRepo.save(new StockAdjustmentRequest(
                item, req.deltaQty(), req.reason().trim(), auditLogService.currentUserId()));
        auditLogService.log("REQUEST_STOCK_ADJUST", "INVENTORY", item.getSku(),
                "ขอปรับสต็อก " + req.deltaQty() + " (" + req.reason().trim() + ")");
        return request;
    }

    @PatchMapping("/adjustments/{requestId}/approve")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Transactional
    public StockAdjustmentRequest approveAdjustment(@PathVariable Long requestId) {
        StockAdjustmentRequest request = lockPendingRequest(requestId);
        changeStock(request.getItem().getId(), request.getDeltaQty(), request.getReason(), "ADJUST_STOCK");
        request.decide(Enums.StockRequestStatus.APPROVED, auditLogService.currentUserId());
        return requestRepo.save(request);
    }

    @PatchMapping("/adjustments/{requestId}/reject")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Transactional
    public StockAdjustmentRequest rejectAdjustment(@PathVariable Long requestId) {
        StockAdjustmentRequest request = lockPendingRequest(requestId);
        request.decide(Enums.StockRequestStatus.REJECTED, auditLogService.currentUserId());
        auditLogService.log("REJECT_STOCK_ADJUST", "INVENTORY", request.getItem().getSku(),
                "ไม่อนุมัติปรับสต็อก " + request.getDeltaQty() + " (" + request.getReason() + ")");
        return requestRepo.save(request);
    }

    private StockAdjustmentRequest lockPendingRequest(Long requestId) {
        StockAdjustmentRequest request = requestRepo.findByIdForUpdate(requestId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบคำขอปรับสต็อก"));
        if (request.getStatus() != Enums.StockRequestStatus.PENDING) {
            throw new IllegalStateException("คำขอนี้ดำเนินการไปแล้ว");
        }
        return request;
    }

    private InventoryItem changeStock(Long itemId, int deltaQty, String reason, String action) {
        InventoryItem item = lockItem(itemId);
        int nextQty = item.getStockQty() + deltaQty;
        if (nextQty < 0) {
            throw new IllegalStateException("สต็อกคงเหลือไม่เพียงพอ (คงเหลือ " + item.getStockQty() + ")");
        }
        item.setStockQty(nextQty);
        item = itemRepo.save(item);
        movementRepo.save(new StockMovement(item, deltaQty, reason, null, auditLogService.currentUserId()));
        auditLogService.log(action, "INVENTORY", item.getSku(),
                "ปรับสต็อก " + deltaQty + " (" + reason + ") คงเหลือ " + nextQty);
        return item;
    }

    private InventoryItem lockItem(Long itemId) {
        InventoryItem item = itemRepo.findByIdForUpdate(itemId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบสินค้า"));
        entityManager.refresh(item); // it may have been loaded before the lock
        return item;
    }

    @PostMapping("/charge-folio")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    @Transactional
    public Map<String, Object> chargeToFolio(@Valid @RequestBody ChargeFolioRequest req) {
        int qty = Math.max(1, req.quantity());
        InventoryItem item = lockItem(req.itemId());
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
