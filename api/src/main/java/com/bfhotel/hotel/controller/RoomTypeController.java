package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.RoomType;
import com.bfhotel.hotel.repository.RoomTypeRepository;
import com.bfhotel.hotel.service.AuditLogService;
import com.bfhotel.hotel.service.ReservationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/v1")
public class RoomTypeController {
    private final RoomTypeRepository roomTypeRepo;
    private final ReservationService reservationService;
    private final AuditLogService auditLogService;

    public RoomTypeController(RoomTypeRepository roomTypeRepo,
                              ReservationService reservationService,
                              AuditLogService auditLogService) {
        this.roomTypeRepo = roomTypeRepo;
        this.reservationService = reservationService;
        this.auditLogService = auditLogService;
    }

    public record RoomTypeRequest(
            @NotBlank String code,
            @NotBlank String name,
            @NotBlank String nameEn,
            String description,
            @NotNull BigDecimal basePrice,
            int maxAdults,
            int maxChildren,
            int sizeSqm,
            @NotBlank String bedType,
            String imageUrl,
            String amenitiesJson
    ) {}

    @GetMapping("/room-types")
    public List<RoomType> list() {
        return roomTypeRepo.findByActiveTrueOrderByBasePriceAsc();
    }

    @GetMapping("/room-types/{id}")
    public RoomType get(@PathVariable Long id) {
        return roomTypeRepo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบประเภทห้องพัก"));
    }

    @PostMapping("/room-types")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public RoomType create(@Valid @RequestBody RoomTypeRequest req) {
        RoomType rt = new RoomType();
        apply(rt, req);
        rt = roomTypeRepo.save(rt);
        auditLogService.log("CREATE_ROOM_TYPE", "ROOM_TYPE", rt.getCode(),
                "เพิ่มประเภทห้อง " + rt.getName() + " ราคา ฿" + rt.getBasePrice());
        return rt;
    }

    @PutMapping("/room-types/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public RoomType update(@PathVariable Long id, @Valid @RequestBody RoomTypeRequest req) {
        RoomType rt = roomTypeRepo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบประเภทห้องพัก"));
        BigDecimal oldPrice = rt.getBasePrice();
        apply(rt, req);
        rt = roomTypeRepo.save(rt);
        auditLogService.log("UPDATE_ROOM_TYPE", "ROOM_TYPE", rt.getCode(),
                "แก้ไขประเภทห้อง " + rt.getName() + " (ราคา ฿" + oldPrice + " → ฿" + rt.getBasePrice() + ")");
        return rt;
    }

    @DeleteMapping("/room-types/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> delete(@PathVariable Long id) {
        RoomType rt = roomTypeRepo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบประเภทห้องพัก"));
        rt.setActive(false);
        roomTypeRepo.save(rt);
        auditLogService.log("DELETE_ROOM_TYPE", "ROOM_TYPE", rt.getCode(), "ปิดใช้งานประเภทห้อง " + rt.getName());
        return Map.of("deleted", true, "id", id);
    }

    @GetMapping("/availability")
    public List<Map<String, Object>> availability(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut,
            @RequestParam(defaultValue = "2") int guests) {
        return reservationService.checkAvailability(checkIn, checkOut, guests);
    }

    private void apply(RoomType rt, RoomTypeRequest req) {
        rt.setCode(req.code().trim().toUpperCase());
        rt.setName(req.name().trim());
        rt.setNameEn(req.nameEn().trim());
        rt.setDescription(req.description());
        rt.setBasePrice(req.basePrice());
        rt.setMaxAdults(Math.max(1, req.maxAdults()));
        rt.setMaxChildren(Math.max(0, req.maxChildren()));
        rt.setSizeSqm(Math.max(1, req.sizeSqm()));
        rt.setBedType(req.bedType());
        rt.setImageUrl(req.imageUrl());
        if (req.amenitiesJson() != null && !req.amenitiesJson().isBlank()) {
            rt.setAmenitiesJson(req.amenitiesJson());
        } else if (rt.getAmenitiesJson() == null) {
            rt.setAmenitiesJson("[]");
        }
    }
}
