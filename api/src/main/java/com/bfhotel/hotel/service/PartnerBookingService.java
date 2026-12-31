package com.bfhotel.hotel.service;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.Reservation;
import com.bfhotel.hotel.domain.RoomType;
import com.bfhotel.hotel.repository.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.NoSuchElementException;

/** Bookings made on BF-property. They follow the same rules as bookings on the hotel's own website. */
@Service
public class PartnerBookingService {
    private final ReservationRepository reservationRepo;
    private final ReservationService reservationService;
    private final PricingService pricingService;
    private final Clock clock;

    public PartnerBookingService(ReservationRepository reservationRepo, ReservationService reservationService,
                                PricingService pricingService, Clock clock) {
        this.reservationRepo = reservationRepo;
        this.reservationService = reservationService;
        this.pricingService = pricingService;
        this.clock = clock;
    }

    /** @param expectedTotal the price the guest agreed to */
    public record Booking(String partnerReference, Long roomTypeId, LocalDate checkIn, LocalDate checkOut,
                          int adults, int children, String firstName, String lastName, String email, String phone,
                          String specialRequests, BigDecimal expectedTotal) {}

    /** The same reference always gives the same booking, so BF-property can safely ask again after a timeout. */
    @Transactional
    public Reservation book(Booking b) {
        // Two copies of one request wait for each other here
        RoomType roomType = reservationService.lockRoomsOfType(b.roomTypeId());
        Reservation existing = reservationRepo.findByPartnerReference(b.partnerReference()).orElse(null);
        if (existing != null) return existing;

        if (!b.checkOut().isAfter(b.checkIn())) {
            throw new IllegalArgumentException("วันที่เช็คเอาท์ต้องมากกว่าวันที่เช็คอิน");
        }
        BigDecimal total = pricingService.calculateQuote(roomType, b.checkIn(), b.checkOut(), null).totalAmount();
        if (total.compareTo(b.expectedTotal()) != 0) {
            throw new IllegalStateException("ราคาห้องเปลี่ยนเป็น ฿" + total + " กรุณาตรวจสอบแล้วจองใหม่");
        }
        Reservation res = reservationService.createReservation(b.roomTypeId(), null, b.checkIn(), b.checkOut(),
                b.adults(), b.children(), b.firstName(), b.lastName(), b.email(), b.phone(), null, null,
                b.specialRequests(), null, Enums.ReservationSource.WEBSITE, Enums.ReservationStatus.CONFIRMED, null);
        res.setPartnerReference(b.partnerReference());
        return reservationRepo.save(res);
    }

    /** Only bookings that BF-property made. Any other code looks as if it does not exist. */
    public Reservation find(String code) {
        return reservationRepo.findByConfirmationCodeIgnoreCase(code)
                .filter(r -> r.getPartnerReference() != null)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรายการจอง"));
    }

    public boolean mayCancel(Reservation res) {
        // From the day after check-in it is a no-show, which only the hotel records
        return (res.getStatus() == Enums.ReservationStatus.PENDING || res.getStatus() == Enums.ReservationStatus.CONFIRMED)
                && !LocalDate.now(clock).isAfter(res.getCheckInDate());
    }

    /** @param expectedRefund the refund the guest was shown, so that a deadline passing meanwhile is not a surprise */
    @Transactional
    public Reservation cancel(String code, String reason, String payoutDetails, BigDecimal expectedRefund) {
        Reservation res = reservationService.lockReservation(find(code).getId());
        if (!mayCancel(res)) {
            throw new IllegalStateException("ยกเลิกการจองนี้เองไม่ได้แล้ว กรุณาติดต่อโรงแรม");
        }
        BigDecimal refund = reservationService.quoteClose(res.getId(), false).refund();
        if (refund.compareTo(expectedRefund) != 0) {
            throw new IllegalStateException("ยอดคืนเงินเปลี่ยนเป็น ฿" + refund + " กรุณาตรวจสอบอีกครั้ง");
        }
        if (refund.signum() > 0 && (payoutDetails == null || payoutDetails.isBlank())) {
            throw new IllegalArgumentException("กรุณาใส่เลขพร้อมเพย์หรือเลขบัญชีสำหรับรับเงินคืน");
        }
        String why = reason == null || reason.isBlank() ? "" : ": " + reason.trim();
        return reservationService.cancel(res.getId(),
                new ReservationService.CloseRequest("ลูกค้ายกเลิกผ่าน BF-property" + why, null, payoutDetails), false);
    }
}
