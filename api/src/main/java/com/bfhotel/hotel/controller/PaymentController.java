package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.Payment;
import com.bfhotel.hotel.domain.Reservation;
import com.bfhotel.hotel.repository.PaymentRepository;
import com.bfhotel.hotel.repository.ReservationRepository;
import com.bfhotel.hotel.security.StaffRoles;
import com.bfhotel.hotel.service.ReservationService;
import com.bfhotel.hotel.util.PromptPayUtil;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {
    private final PaymentRepository paymentRepo;
    private final ReservationRepository reservationRepo;
    private final ReservationService reservationService;
    private final String promptPayId;

    public PaymentController(PaymentRepository paymentRepo,
                             ReservationRepository reservationRepo,
                             ReservationService reservationService,
                             @Value("${app.hotel.promptpay-id:0811111111}") String promptPayId) {
        this.paymentRepo = paymentRepo;
        this.reservationRepo = reservationRepo;
        this.reservationService = reservationService;
        this.promptPayId = promptPayId;
    }

    public record PaymentRequest(@NotNull Long reservationId, @NotNull BigDecimal amount,
                                 @NotNull Enums.PaymentMethod method, String note) {}
    public record SlipSubmissionRequest(@NotBlank String confirmationCode, @NotNull BigDecimal amount,
                                        Enums.PaymentMethod method, @NotBlank String slipData, @Size(max = 200) String note) {}
    public record VerifyRequest(String note) {}

    @GetMapping("/promptpay-qr")
    public Map<String, Object> promptPayQr(@RequestParam String code,
                                           @RequestParam(required = false) BigDecimal amount) {
        Reservation res = reservationRepo.findByConfirmationCodeIgnoreCase(code.trim())
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรหัสการจอง " + code));
        if (res.isClosed()) {
            throw new IllegalStateException("การจองนี้ถูกยกเลิกแล้ว รับชำระไม่ได้");
        }
        BigDecimal balanceDue = res.getBalanceDue();
        BigDecimal qrAmount = (amount != null && amount.signum() > 0) ? amount.min(balanceDue) : balanceDue;
        String payload = PromptPayUtil.generatePayload(promptPayId, qrAmount);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("confirmationCode", res.getConfirmationCode());
        m.put("promptPayId", promptPayId);
        m.put("merchantName", "BFhotel");
        m.put("amount", qrAmount);
        m.put("payload", payload);
        return m;
    }

    @PostMapping("/public-slip")
    public PublicViews.PaymentView submitPublicSlip(@Valid @RequestBody SlipSubmissionRequest req) {
        return PublicViews.PaymentView.of(reservationService.submitPublicSlip(
                req.confirmationCode(), req.amount(), req.method(), req.slipData(), req.note()));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public List<Payment> list(@RequestParam(required = false) Long reservationId) {
        if (reservationId != null) {
            return paymentRepo.findByReservationIdOrderByPaidAtDesc(reservationId);
        }
        return paymentRepo.findAllByOrderByPaidAtDesc();
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public Payment record(@Valid @RequestBody PaymentRequest req) {
        return reservationService.recordPayment(req.reservationId(), req.amount(), req.method(), req.note(), null);
    }

    @PatchMapping("/{id}/verify")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public Payment verify(@PathVariable Long id, @RequestBody(required = false) VerifyRequest req, Authentication auth) {
        return reservationService.verifyPayment(id, true, req != null ? req.note() : null, StaffRoles.isManager(auth));
    }

    @PatchMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public Payment reject(@PathVariable Long id, @RequestBody(required = false) VerifyRequest req, Authentication auth) {
        return reservationService.verifyPayment(id, false, req != null ? req.note() : null, StaffRoles.isManager(auth));
    }
}
