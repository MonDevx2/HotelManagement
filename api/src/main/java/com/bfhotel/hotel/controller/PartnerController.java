package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.*;
import com.bfhotel.hotel.repository.*;
import com.bfhotel.hotel.service.PartnerBookingService;
import com.bfhotel.hotel.service.PromptPayService;
import com.bfhotel.hotel.service.ReservationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Limit;
import org.springframework.web.bind.annotation.*;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** For the BF-property server. PartnerKeyFilter checks its key before anything here runs. */
@RestController
@RequestMapping("/api/v1/partner")
public class PartnerController {
    private static final int MAX_CHANGES = 200;

    private final RoomTypeRepository roomTypeRepo;
    private final ReservationRepository reservationRepo;
    private final PaymentRepository paymentRepo;
    private final RefundRepository refundRepo;
    private final BookingPolicyRepository policyRepo;
    private final ReservationService reservationService;
    private final PartnerBookingService bookings;
    private final PromptPayService promptPay;
    private final HotelProfile profile;
    private final ObjectMapper json = new ObjectMapper();

    public PartnerController(RoomTypeRepository roomTypeRepo, ReservationRepository reservationRepo,
                             PaymentRepository paymentRepo, RefundRepository refundRepo,
                             BookingPolicyRepository policyRepo, ReservationService reservationService,
                             PartnerBookingService bookings, PromptPayService promptPay,
                             @Value("${app.hotel.name}") String name,
                             @Value("${app.hotel.address}") String address,
                             @Value("${app.hotel.province}") String province,
                             @Value("${app.hotel.phone}") String phone,
                             @Value("${app.hotel.latitude}") double latitude,
                             @Value("${app.hotel.longitude}") double longitude,
                             @Value("${app.hotel.check-in-time}") String checkInTime,
                             @Value("${app.hotel.check-out-time}") String checkOutTime) {
        this.roomTypeRepo = roomTypeRepo;
        this.reservationRepo = reservationRepo;
        this.paymentRepo = paymentRepo;
        this.refundRepo = refundRepo;
        this.policyRepo = policyRepo;
        this.reservationService = reservationService;
        this.bookings = bookings;
        this.promptPay = promptPay;
        this.profile = new HotelProfile(name, address, province, phone, latitude, longitude, checkInTime, checkOutTime);
    }

    public record HotelProfile(String name, String address, String province, String phone, double latitude,
                               double longitude, String checkInTime, String checkOutTime) {}

    record PartnerRoomType(Long id, String name, String nameEn, String description, BigDecimal basePrice,
                           int maxAdults, int maxChildren, int sizeSqm, String bedType, String photoUrl,
                           List<?> amenities) {}

    record HotelView(HotelProfile hotel, BookingPolicyController.PublicTerms terms, List<PartnerRoomType> roomTypes) {}

    record Offer(PartnerRoomType roomType, int nights, long availableRooms, BigDecimal averageNightlyRate,
                 BigDecimal taxAmount, BigDecimal totalAmount, BigDecimal depositAmount) {}

    record PaymentState(BigDecimal amount, Enums.PaymentStatus status, Instant sentAt) {}
    record RefundState(BigDecimal amount, Enums.RefundStatus status) {}

    record BookingView(String confirmationCode, String partnerReference, Enums.ReservationStatus status,
                       Long roomTypeId, String roomTypeName, String roomTypeNameEn,
                       LocalDate checkInDate, LocalDate checkOutDate, int nights, int adults, int children,
                       BigDecimal totalAmount, BigDecimal paidAmount, BigDecimal refundedAmount, BigDecimal balanceDue,
                       BigDecimal depositDue, Instant depositDueAt, LocalDate freeCancelUntil,
                       int lateCancelFeePercent, int noShowFeePercent, boolean cancellable, String closeReason,
                       List<PaymentState> payments, List<RefundState> refunds, Instant updatedAt) {}

    public record BookRequest(
            @NotBlank @Size(max = 64) String partnerReference,
            @NotNull Long roomTypeId,
            @NotNull LocalDate checkInDate,
            @NotNull LocalDate checkOutDate,
            @Min(1) int adults,
            @PositiveOrZero int children,
            @NotBlank @Size(max = 100) String firstName,
            @NotBlank @Size(max = 100) String lastName,
            @Email @Size(max = 150) String email,
            @NotBlank @Size(max = 32) @Pattern(regexp = "(\\D*\\d){9,15}\\D*", message = "กรุณากรอกเบอร์โทรศัพท์ให้ครบ") String phone,
            @Size(max = 1000) String specialRequests,
            @NotNull BigDecimal expectedTotal
    ) {}

    public record SlipRequest(@NotNull BigDecimal amount, @NotBlank String slipData) {}
    public record CancelRequest(@Size(max = 300) String reason, @Size(max = 200) String payoutDetails,
                                @NotNull BigDecimal expectedRefund) {}

    @GetMapping("/hotel")
    public HotelView hotel() {
        BookingPolicy p = policyRepo.current();
        return new HotelView(profile,
                new BookingPolicyController.PublicTerms(p.getDepositPercent(), p.getHoldHours(), p.getFreeCancelDays(),
                        p.getLateCancelFeePercent(), p.getNoShowFeePercent()),
                roomTypeRepo.findByActiveTrueOrderByBasePriceAsc().stream().map(this::view).toList());
    }

    @GetMapping("/availability")
    public List<Offer> availability(@RequestParam LocalDate checkIn, @RequestParam LocalDate checkOut,
                                    @RequestParam(defaultValue = "1") int guests) {
        return reservationService.checkAvailability(checkIn, checkOut, guests).stream().map(m -> {
            BigDecimal total = (BigDecimal) m.get("totalEstimate");
            return new Offer(view((RoomType) m.get("roomType")), (int) m.get("nights"), (long) m.get("availableRooms"),
                    (BigDecimal) m.get("averageNightlyRate"), (BigDecimal) m.get("taxAmount"), total,
                    ReservationService.depositFor(total, policyRepo.current()));
        }).toList();
    }

    @PostMapping("/reservations")
    public BookingView book(@Valid @RequestBody BookRequest r) {
        return view(bookings.book(new PartnerBookingService.Booking(r.partnerReference(), r.roomTypeId(),
                r.checkInDate(), r.checkOutDate(), r.adults(), r.children(), r.firstName().trim(), r.lastName().trim(),
                r.email(), r.phone(), r.specialRequests(), r.expectedTotal())));
    }

    /** Bookings that changed at or after a time, oldest change first, so BF-property can keep its copy up to date. */
    @GetMapping("/reservations")
    public List<BookingView> changes(@RequestParam Instant updatedSince) {
        return reservationRepo.findByPartnerReferenceIsNotNullAndUpdatedAtGreaterThanEqualOrderByUpdatedAtAsc(
                updatedSince, Limit.of(MAX_CHANGES)).stream().map(this::view).toList();
    }

    @GetMapping("/reservations/{code}")
    public BookingView get(@PathVariable String code) {
        return view(bookings.find(code));
    }

    /** Asks for the deposit while one is owed, and for the balance after that. */
    @GetMapping("/reservations/{code}/promptpay-qr")
    public PromptPayService.Qr qr(@PathVariable String code) {
        Reservation res = bookings.find(code);
        return promptPay.forReservation(res, res.getDepositDue());
    }

    @PostMapping("/reservations/{code}/slips")
    public BookingView sendSlip(@PathVariable String code, @Valid @RequestBody SlipRequest req) {
        Reservation res = bookings.find(code);
        reservationService.submitPublicSlip(res.getConfirmationCode(), req.amount(), Enums.PaymentMethod.PROMPTPAY,
                req.slipData(), "แนบสลิปจาก BF-property");
        return view(bookings.find(code));
    }

    @GetMapping("/reservations/{code}/cancellation-quote")
    public Map<String, Object> cancellationQuote(@PathVariable String code) {
        Reservation res = bookings.find(code);
        ReservationService.CloseQuote q = reservationService.quoteClose(res.getId(), false);
        return Map.of("cancellable", bookings.mayCancel(res), "paid", q.paid(), "fee", q.fee(), "refund", q.refund(),
                "pendingSlips", q.pendingSlips());
    }

    @PostMapping("/reservations/{code}/cancel")
    public BookingView cancel(@PathVariable String code, @Valid @RequestBody CancelRequest req) {
        return view(bookings.cancel(code, req.reason(), req.payoutDetails(), req.expectedRefund()));
    }

    private BookingView view(Reservation r) {
        return new BookingView(r.getConfirmationCode(), r.getPartnerReference(), r.getStatus(),
                r.getRoomType().getId(), r.getRoomType().getName(), r.getRoomType().getNameEn(),
                r.getCheckInDate(), r.getCheckOutDate(), r.getNights(), r.getAdults(), r.getChildren(),
                r.getTotalAmount(), r.getPaidAmount(), r.getRefundedAmount(), r.getBalanceDue(),
                r.getDepositDue(), r.getDepositDueAt(), r.getFreeCancelUntil(),
                r.getLateCancelFeePercent(), r.getNoShowFeePercent(), bookings.mayCancel(r), r.getCloseReason(),
                paymentRepo.findByReservationIdOrderByPaidAtDesc(r.getId()).stream()
                        .map(p -> new PaymentState(p.getAmount(), p.getStatus(), p.getPaidAt())).toList(),
                refundRepo.findByReservationIdOrderByRequestedAtDesc(r.getId()).stream()
                        .map(f -> new RefundState(f.getAmount(), f.getStatus())).toList(),
                r.getUpdatedAt());
    }

    private PartnerRoomType view(RoomType rt) {
        List<?> amenities = List.of();
        try {
            if (rt.getAmenitiesJson() != null) amenities = json.readValue(rt.getAmenitiesJson(), List.class);
        } catch (JacksonException ignored) {
            // typed by hand in Front Desk: a broken list only means that no amenities are shown
        }
        return new PartnerRoomType(rt.getId(), rt.getName(), rt.getNameEn(), rt.getDescription(), rt.getBasePrice(),
                rt.getMaxAdults(), rt.getMaxChildren(), rt.getSizeSqm(), rt.getBedType(), rt.getImageUrl(), amenities);
    }
}
