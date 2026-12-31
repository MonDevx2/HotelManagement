package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.BookingPolicy;
import com.bfhotel.hotel.repository.BookingPolicyRepository;
import com.bfhotel.hotel.service.AuditLogService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/booking-policy")
public class BookingPolicyController {
    private final BookingPolicyRepository policyRepo;
    private final AuditLogService auditLogService;

    public BookingPolicyController(BookingPolicyRepository policyRepo, AuditLogService auditLogService) {
        this.policyRepo = policyRepo;
        this.auditLogService = auditLogService;
    }

    public record PolicyRequest(@Min(0) @Max(100) int depositPercent, @Min(1) @Max(168) int holdHours,
                                @Min(0) @Max(90) int freeCancelDays, @Min(0) @Max(100) int lateCancelFeePercent,
                                @Min(0) @Max(100) int noShowFeePercent) {}

    /** Public: guests see the terms before they book. */
    @GetMapping
    public BookingPolicy get() {
        return policyRepo.current();
    }

    @PutMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public BookingPolicy update(@Valid @RequestBody PolicyRequest req) {
        BookingPolicy p = policyRepo.current();
        p.setDepositPercent(req.depositPercent());
        p.setHoldHours(req.holdHours());
        p.setFreeCancelDays(req.freeCancelDays());
        p.setLateCancelFeePercent(req.lateCancelFeePercent());
        p.setNoShowFeePercent(req.noShowFeePercent());
        p = policyRepo.save(p);
        auditLogService.log("UPDATE_BOOKING_POLICY", "BOOKING_POLICY", "1",
                "มัดจำ " + p.getDepositPercent() + "% ภายใน " + p.getHoldHours() + " ชม. ยกเลิกฟรีก่อนเข้าพัก "
                        + p.getFreeCancelDays() + " วัน หลังจากนั้นหัก " + p.getLateCancelFeePercent()
                        + "% ไม่มาพักหัก " + p.getNoShowFeePercent() + "%");
        return p;
    }
}
