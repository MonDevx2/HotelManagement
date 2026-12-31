package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.*;
import com.bfhotel.hotel.repository.PaymentRepository;
import com.bfhotel.hotel.repository.RefundRepository;
import com.bfhotel.hotel.repository.ReservationChargeRepository;
import com.bfhotel.hotel.repository.ReservationRepository;
import com.bfhotel.hotel.security.StaffRoles;
import com.bfhotel.hotel.service.RefundService;
import com.bfhotel.hotel.service.ReservationService;
import com.bfhotel.hotel.service.StayChangeService;
import com.bfhotel.hotel.util.PhoneUtil;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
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
    private final StayChangeService stayChangeService;
    private final RefundRepository refundRepo;
    private final RefundService refundService;

    public ReservationController(ReservationRepository reservationRepo,
                                 ReservationChargeRepository chargeRepo,
                                 PaymentRepository paymentRepo,
                                 ReservationService reservationService,
                                 StayChangeService stayChangeService,
                                 RefundRepository refundRepo,
                                 RefundService refundService) {
        this.reservationRepo = reservationRepo;
        this.chargeRepo = chargeRepo;
        this.paymentRepo = paymentRepo;
        this.reservationService = reservationService;
        this.stayChangeService = stayChangeService;
        this.refundRepo = refundRepo;
        this.refundService = refundService;
    }

    public record BookingRequest(
            @NotNull Long roomTypeId,
            Long roomId,
            @NotNull LocalDate checkInDate,
            @NotNull LocalDate checkOutDate,
            int adults,
            int children,
            @NotBlank @Size(max = 100) String firstName,
            @NotBlank @Size(max = 100) String lastName,
            @Size(max = 150) String email,
            @NotBlank @Size(max = 32) @Pattern(regexp = "(\\D*\\d){9,15}\\D*", message = "กรุณากรอกเบอร์โทรศัพท์ให้ครบ") String phone,
            @Size(max = 64) String idNumber,
            @Size(max = 64) String nationality,
            @Size(max = 1000) String specialRequests,
            String promoCode,
            Enums.ReservationSource source
    ) {}

    public record CheckInRequest(Long roomId) {}
    public record CheckOutRequest(boolean allowUnpaid, @Size(max = 500) String reason) {}
    public record CloseBody(@Size(max = 500) String reason, BigDecimal refundAmount, @Size(max = 200) String payoutDetails) {}
    public record ChangeBody(@NotNull LocalDate checkInDate, @NotNull LocalDate checkOutDate, Long roomId,
                             boolean keepPrice, @Size(max = 300) String reason) {
        StayChangeService.Change toChange() {
            return new StayChangeService.Change(checkInDate, checkOutDate, roomId, keepPrice, reason);
        }
    }
    public record ChargeRequest(
            @NotNull Enums.ChargeCategory category,
            @NotBlank @Size(max = 200) String description,
            int quantity,
            @NotNull @PositiveOrZero BigDecimal unitPrice
    ) {}

    @PostMapping("/public")
    public PublicViews.ReservationView createPublicBooking(@Valid @RequestBody BookingRequest req) {
        return PublicViews.ReservationView.of(reservationService.createReservation(
                req.roomTypeId(), null, req.checkInDate(), req.checkOutDate(),
                req.adults(), req.children(),
                req.firstName(), req.lastName(), req.email(), req.phone(),
                req.idNumber(), req.nationality(), req.specialRequests(),
                req.promoCode(),
                Enums.ReservationSource.WEBSITE, Enums.ReservationStatus.CONFIRMED, null
        ));
    }

    @GetMapping("/lookup")
    public PublicViews.LookupView lookup(@RequestParam String code, @RequestParam(defaultValue = "") String phone) {
        String normalizedPhone = PhoneUtil.normalize(phone);
        if (normalizedPhone.isEmpty()) {
            throw new IllegalArgumentException("กรุณากรอกเบอร์โทรศัพท์ที่ใช้จอง");
        }
        // Same answer for a wrong code and a wrong phone, so neither can be guessed on its own.
        Reservation res = reservationRepo.findByConfirmationCodeIgnoreCase(code.trim())
                .filter(r -> PhoneUtil.normalize(r.getGuest().getPhone()).equals(normalizedPhone))
                .orElseThrow(() -> new NoSuchElementException("ไม่พบการจองที่ตรงกับรหัสและเบอร์โทรศัพท์นี้"));
        return PublicViews.LookupView.of(res, refundRepo.findByReservationIdOrderByRequestedAtDesc(res.getId()));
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
    public Reservation checkOut(@PathVariable Long id, @Valid @RequestBody(required = false) CheckOutRequest req,
                                Authentication auth) {
        boolean allowUnpaid = req != null && req.allowUnpaid();
        if (allowUnpaid) {
            if (!StaffRoles.isManager(auth)) {
                throw new AccessDeniedException("ต้องให้ผู้จัดการอนุมัติเช็คเอาท์ที่ยังมียอดค้าง");
            }
            if (req.reason() == null || req.reason().isBlank()) {
                throw new IllegalArgumentException("กรุณาระบุเหตุผลที่ให้เช็คเอาท์ทั้งที่ยังมียอดค้าง");
            }
        }
        return reservationService.checkOut(id, allowUnpaid ? req.reason().trim() : null);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public Reservation cancel(@PathVariable Long id, @Valid @RequestBody(required = false) CloseBody req, Authentication auth) {
        return reservationService.cancel(id, closeRequest(req), StaffRoles.isManager(auth));
    }

    @PostMapping("/{id}/no-show")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public Reservation noShow(@PathVariable Long id, @Valid @RequestBody(required = false) CloseBody req, Authentication auth) {
        return reservationService.markNoShow(id, closeRequest(req), StaffRoles.isManager(auth));
    }

    /** Shows the new price and room before anything changes. */
    @PostMapping("/{id}/change/quote")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public StayChangeService.Quote quoteChange(@PathVariable Long id, @Valid @RequestBody ChangeBody req) {
        return stayChangeService.quote(id, req.toChange());
    }

    /** New dates, a longer stay or another room. */
    @PostMapping("/{id}/change")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public Reservation change(@PathVariable Long id, @Valid @RequestBody ChangeBody req, Authentication auth) {
        return stayChangeService.change(id, req.toChange(), StaffRoles.isManager(auth));
    }

    @GetMapping("/{id}/room-options")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public List<StayChangeService.RoomOption> roomOptions(@PathVariable Long id, @RequestParam LocalDate checkIn,
                                                          @RequestParam LocalDate checkOut) {
        return stayChangeService.roomOptions(id, checkIn, checkOut);
    }

    /** What the guest gets back if the booking is closed now. */
    @GetMapping("/{id}/cancellation-quote")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public ReservationService.CloseQuote cancellationQuote(@PathVariable Long id,
                                                           @RequestParam(defaultValue = "false") boolean noShow) {
        return reservationService.quoteClose(id, noShow);
    }

    private static ReservationService.CloseRequest closeRequest(CloseBody b) {
        return b == null ? new ReservationService.CloseRequest(null, null, null)
                : new ReservationService.CloseRequest(b.reason(), b.refundAmount(), b.payoutDetails());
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
        map.put("refunds", refundRepo.findByReservationIdOrderByRequestedAtDesc(res.getId()));
        map.put("refundable", refundService.refundable(res));
        map.put("balanceDue", res.getBalanceDue());
        return map;
    }
}
