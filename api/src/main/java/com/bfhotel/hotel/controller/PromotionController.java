package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.Promotion;
import com.bfhotel.hotel.domain.RoomType;
import com.bfhotel.hotel.domain.SeasonalRate;
import com.bfhotel.hotel.repository.PromotionRepository;
import com.bfhotel.hotel.repository.RoomTypeRepository;
import com.bfhotel.hotel.repository.SeasonalRateRepository;
import com.bfhotel.hotel.service.AuditLogService;
import com.bfhotel.hotel.service.PricingService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/v1")
public class PromotionController {
    private final PromotionRepository promotionRepo;
    private final SeasonalRateRepository seasonalRateRepo;
    private final RoomTypeRepository roomTypeRepo;
    private final PricingService pricingService;
    private final AuditLogService auditLogService;
    private final Clock clock;

    public PromotionController(PromotionRepository promotionRepo,
                               SeasonalRateRepository seasonalRateRepo,
                               RoomTypeRepository roomTypeRepo,
                               PricingService pricingService,
                               AuditLogService auditLogService,
                               Clock clock) {
        this.promotionRepo = promotionRepo;
        this.seasonalRateRepo = seasonalRateRepo;
        this.roomTypeRepo = roomTypeRepo;
        this.pricingService = pricingService;
        this.auditLogService = auditLogService;
        this.clock = clock;
    }

    public record PromoRequest(
            @NotBlank String code,
            @NotBlank String name,
            @NotNull Enums.DiscountType discountType,
            @NotNull BigDecimal discountValue,
            int minNights,
            @NotNull LocalDate validFrom,
            @NotNull LocalDate validTo,
            Integer maxUses,
            Boolean active
    ) {}

    public record SeasonRequest(
            @NotBlank String name,
            Long roomTypeId,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            @NotNull BigDecimal priceMultiplier,
            Boolean active
    ) {}

    @GetMapping("/pricing/quote")
    public Map<String, Object> quote(
            @RequestParam Long roomTypeId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut,
            @RequestParam(required = false) String promoCode) {
        RoomType rt = roomTypeRepo.findById(roomTypeId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบประเภทห้องพัก"));
        return pricingService.toResponseMap(pricingService.calculateQuote(rt, checkIn, checkOut, promoCode), rt);
    }

    @GetMapping("/promotions/validate")
    public Map<String, Object> validate(@RequestParam String code,
                                        @RequestParam(defaultValue = "1") int nights,
                                        @RequestParam(defaultValue = "0") BigDecimal subtotal) {
        Promotion p = promotionRepo.findByCodeIgnoreCase(code.trim())
                .orElseThrow(() -> new NoSuchElementException("ไม่พบโค้ดส่วนลด " + code));
        LocalDate today = LocalDate.now(clock);
        boolean valid = p.isActive()
                && !today.isBefore(p.getValidFrom())
                && !today.isAfter(p.getValidTo())
                && nights >= p.getMinNights()
                && (p.getMaxUses() == null || p.getUsedCount() < p.getMaxUses());
        BigDecimal discount = BigDecimal.ZERO;
        if (valid && subtotal.compareTo(BigDecimal.ZERO) > 0) {
            discount = p.getDiscountType() == Enums.DiscountType.PERCENT
                    ? subtotal.multiply(p.getDiscountValue()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                    : p.getDiscountValue().min(subtotal);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("valid", valid);
        m.put("code", p.getCode());
        m.put("name", p.getName());
        m.put("discountType", p.getDiscountType());
        m.put("discountValue", p.getDiscountValue());
        m.put("minNights", p.getMinNights());
        m.put("estimatedDiscount", discount);
        return m;
    }

    @GetMapping("/promotions")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public List<Promotion> listPromotions() {
        return promotionRepo.findAllByOrderByCreatedAtDesc();
    }

    @PostMapping("/promotions")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public Promotion createPromotion(@Valid @RequestBody PromoRequest req) {
        Promotion p = new Promotion();
        applyPromo(p, req);
        p = promotionRepo.save(p);
        auditLogService.log("CREATE_PROMO", "PROMOTION", p.getCode(), "สร้างโปรโมชัน " + p.getName());
        return p;
    }

    @PutMapping("/promotions/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public Promotion updatePromotion(@PathVariable Long id, @Valid @RequestBody PromoRequest req) {
        Promotion p = promotionRepo.findById(id).orElseThrow(() -> new NoSuchElementException("ไม่พบโปรโมชัน"));
        applyPromo(p, req);
        p = promotionRepo.save(p);
        auditLogService.log("UPDATE_PROMO", "PROMOTION", p.getCode(), "แก้ไขโปรโมชัน " + p.getName());
        return p;
    }

    @DeleteMapping("/promotions/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public Map<String, Object> deletePromotion(@PathVariable Long id) {
        Promotion p = promotionRepo.findById(id).orElseThrow(() -> new NoSuchElementException("ไม่พบโปรโมชัน"));
        p.setActive(!p.isActive());
        promotionRepo.save(p);
        auditLogService.log("TOGGLE_PROMO", "PROMOTION", p.getCode(), "สลับสถานะเป็น active=" + p.isActive());
        return Map.of("id", id, "active", p.isActive());
    }

    @GetMapping("/seasonal-rates")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public List<SeasonalRate> listSeasonalRates() {
        return seasonalRateRepo.findAllByOrderByStartDateAsc();
    }

    @PostMapping("/seasonal-rates")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public SeasonalRate createSeasonalRate(@Valid @RequestBody SeasonRequest req) {
        if (req.endDate().isBefore(req.startDate())) {
            throw new IllegalArgumentException("วันที่สิ้นสุดต้องไม่น้อยกว่าวันที่เริ่มต้น");
        }
        SeasonalRate sr = new SeasonalRate();
        sr.setName(req.name().trim());
        sr.setStartDate(req.startDate());
        sr.setEndDate(req.endDate());
        sr.setPriceMultiplier(req.priceMultiplier());
        sr.setActive(req.active() == null || req.active());
        if (req.roomTypeId() != null) {
            RoomType rt = roomTypeRepo.findById(req.roomTypeId())
                    .orElseThrow(() -> new NoSuchElementException("ไม่พบประเภทห้องพัก"));
            sr.setRoomType(rt);
        }
        sr = seasonalRateRepo.save(sr);
        auditLogService.log("CREATE_SEASONAL_RATE", "SEASONAL_RATE", String.valueOf(sr.getId()),
                sr.getName() + " ×" + sr.getPriceMultiplier());
        return sr;
    }

    @DeleteMapping("/seasonal-rates/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public Map<String, Object> deleteSeasonalRate(@PathVariable Long id) {
        seasonalRateRepo.deleteById(id);
        auditLogService.log("DELETE_SEASONAL_RATE", "SEASONAL_RATE", String.valueOf(id), "ลบช่วงราคาฤดูกาล");
        return Map.of("deleted", true, "id", id);
    }

    private void applyPromo(Promotion p, PromoRequest req) {
        p.setCode(req.code().trim().toUpperCase());
        p.setName(req.name().trim());
        p.setDiscountType(req.discountType());
        p.setDiscountValue(req.discountValue());
        p.setMinNights(Math.max(1, req.minNights()));
        p.setValidFrom(req.validFrom());
        p.setValidTo(req.validTo());
        p.setMaxUses(req.maxUses());
        if (req.active() != null) p.setActive(req.active());
    }
}
