package com.grandaurora.hotel.controller;

import com.grandaurora.hotel.domain.Enums;
import com.grandaurora.hotel.domain.Payment;
import com.grandaurora.hotel.repository.PaymentRepository;
import com.grandaurora.hotel.service.ReservationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/payments")
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
public class PaymentController {
    private final PaymentRepository paymentRepo;
    private final ReservationService reservationService;

    public PaymentController(PaymentRepository paymentRepo, ReservationService reservationService) {
        this.paymentRepo = paymentRepo;
        this.reservationService = reservationService;
    }

    public record PaymentRequest(@NotNull Long reservationId, @NotNull BigDecimal amount,
                                 @NotNull Enums.PaymentMethod method, String note) {}

    @GetMapping
    public List<Payment> list(@RequestParam(required = false) Long reservationId) {
        if (reservationId != null) {
            return paymentRepo.findByReservationIdOrderByPaidAtDesc(reservationId);
        }
        return paymentRepo.findAllByOrderByPaidAtDesc();
    }

    @PostMapping
    public Payment record(@Valid @RequestBody PaymentRequest req) {
        return reservationService.recordPayment(req.reservationId(), req.amount(), req.method(), req.note(), null);
    }
}
