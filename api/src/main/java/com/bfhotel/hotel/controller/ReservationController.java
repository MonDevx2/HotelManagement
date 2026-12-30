package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.*;
import com.bfhotel.hotel.repository.PaymentRepository;
import com.bfhotel.hotel.repository.ReservationChargeRepository;
import com.bfhotel.hotel.repository.ReservationRepository;
import com.bfhotel.hotel.service.ReservationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/v1/reservations")
public class ReservationController {
    private final ReservationRepository reservationRepo;
    private final ReservationChargeRepository chargeRepo;
    private final PaymentRepository paymentRepo;
    private final ReservationService reservationService;

    public ReservationController(ReservationRepository reservationRepo,
                                 ReservationChargeRepository chargeRepo,
                                 PaymentRepository paymentRepo,
                                 ReservationService reservationService) {
        this.reservationRepo = reservationRepo;
        this.chargeRepo = chargeRepo;
        this.paymentRepo = paymentRepo;
        this.reservationService = reservationService;
    }

    public record BookingRequest(
            @NotNull Long roomTypeId,
            Long roomId,
            @NotNull LocalDate checkInDate,
            @NotNull LocalDate checkOutDate,
            int adults,
            int children,
            @NotBlank String firstName,
            @NotBlank String lastName,
            String email,
            @NotBlank String phone,
            String idNumber,
            String nationality,
            String specialRequests,
            String promoCode,
            Enums.ReservationSource source
    ) {}

    public record CheckInRequest(Long roomId) {}
    public record ChargeRequest(
            @NotNull Enums.ChargeCategory category,
            @NotBlank String description,
            int quantity,
            @NotNull BigDecimal unitPrice
    ) {}

    @PostMapping("/public")
    public Reservation createPublicBooking(@Valid @RequestBody BookingRequest req) {
        return reservationService.createReservation(
                req.roomTypeId(), null, req.checkInDate(), req.checkOutDate(),
                req.adults(), req.children(),
                req.firstName(), req.lastName(), req.email(), req.phone(),
                req.idNumber(), req.nationality(), req.specialRequests(),
                req.promoCode(),
                Enums.ReservationSource.WEBSITE, Enums.ReservationStatus.CONFIRMED, null
        );
    }

    @GetMapping("/lookup")
    public Map<String, Object> lookup(@RequestParam String code, @RequestParam(required = false) String phone) {
        Reservation res = reservationRepo.findByConfirmationCodeIgnoreCase(code.trim())
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรหัสการจอง " + code));
        if (phone != null && !phone.isBlank()) {
            String normalizedInput = phone.replaceAll("\\D", "");
            String normalizedGuest = res.getGuest().getPhone().replaceAll("\\D", "");
            if (!normalizedInput.isEmpty() && !normalizedGuest.endsWith(normalizedInput)
                    && !normalizedInput.equals(normalizedGuest)) {
                throw new NoSuchElementException("เบอร์โทรศัพท์ไม่ตรงกับรายการจอง");
            }
        }
        return detailMap(res);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public List<Reservation> list(@RequestParam(required = false) Enums.ReservationStatus status) {
        if (status != null) {
            return reservationRepo.findByStatusOrderByCheckInDateAsc(status);
        }
        return reservationRepo.findAllByOrderByCreatedAtDesc();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public Map<String, Object> get(@PathVariable Long id) {
        Reservation res = reservationRepo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรายการจอง"));
        return detailMap(res);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public Reservation createStaffBooking(@Valid @RequestBody BookingRequest req) {
        return reservationService.createReservation(
                req.roomTypeId(), req.roomId(), req.checkInDate(), req.checkOutDate(),
                req.adults(), req.children(),
                req.firstName(), req.lastName(), req.email(), req.phone(),
                req.idNumber(), req.nationality(), req.specialRequests(),
                req.promoCode(),
                req.source() != null ? req.source() : Enums.ReservationSource.WALK_IN,
                Enums.ReservationStatus.CONFIRMED, null
        );
    }

    @PostMapping("/{id}/check-in")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public Reservation checkIn(@PathVariable Long id, @RequestBody(required = false) CheckInRequest req) {
        return reservationService.checkIn(id, req != null ? req.roomId() : null);
    }

    @PostMapping("/{id}/check-out")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public Reservation checkOut(@PathVariable Long id) {
        return reservationService.checkOut(id);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public Reservation cancel(@PathVariable Long id) {
        return reservationService.cancel(id);
    }

    @PostMapping("/{id}/charges")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public ReservationCharge addCharge(@PathVariable Long id, @Valid @RequestBody ChargeRequest req) {
        return reservationService.addCharge(id, req.category(), req.description(),
                Math.max(1, req.quantity()), req.unitPrice(), null);
    }

    private Map<String, Object> detailMap(Reservation res) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("reservation", res);
        map.put("charges", chargeRepo.findByReservationIdOrderByChargedAtDesc(res.getId()));
        map.put("payments", paymentRepo.findByReservationIdOrderByPaidAtDesc(res.getId()));
        map.put("balanceDue", res.getTotalAmount().subtract(res.getPaidAmount()).max(BigDecimal.ZERO));
        return map;
    }
}
