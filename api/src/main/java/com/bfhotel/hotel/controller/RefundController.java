package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.Refund;
import com.bfhotel.hotel.repository.RefundRepository;
import com.bfhotel.hotel.service.RefundService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

/** The front desk asks for a refund; a manager or admin sends the money and records it. */
@RestController
@RequestMapping("/api/v1/refunds")
public class RefundController {
    private final RefundRepository refundRepo;
    private final RefundService refundService;

    public RefundController(RefundRepository refundRepo, RefundService refundService) {
        this.refundRepo = refundRepo;
        this.refundService = refundService;
    }

    public record RefundRequest(@NotNull Long reservationId, @NotNull BigDecimal amount,
                                @NotBlank @Size(max = 500) String reason, @Size(max = 200) String payoutDetails) {}
    public record CompleteRequest(@NotNull Enums.PaymentMethod method, @Size(max = 100) String payoutReference,
                                  @Size(max = 500) String note) {}
    public record RejectRequest(@NotBlank @Size(max = 500) String note) {}

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public List<Refund> list() {
        return refundRepo.findAllByOrderByRequestedAtDesc();
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public Refund request(@Valid @RequestBody RefundRequest req) {
        return refundService.request(req.reservationId(), req.amount(), req.reason().trim(), req.payoutDetails());
    }

    @PatchMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public Refund complete(@PathVariable Long id, @Valid @RequestBody CompleteRequest req) {
        return refundService.complete(id, req.method(), req.payoutReference(), req.note());
    }

    @PatchMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public Refund reject(@PathVariable Long id, @Valid @RequestBody RejectRequest req) {
        return refundService.reject(id, req.note().trim());
    }
}
