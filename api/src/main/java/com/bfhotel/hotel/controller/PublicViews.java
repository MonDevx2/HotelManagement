package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.Guest;
import com.bfhotel.hotel.domain.Payment;
import com.bfhotel.hotel.domain.Reservation;
import com.bfhotel.hotel.domain.Room;
import com.bfhotel.hotel.domain.RoomType;
import com.bfhotel.hotel.util.PhoneUtil;

import java.math.BigDecimal;
import java.time.LocalDate;

/** What people without a staff login may see. Never return the entities themselves from a public endpoint. */
final class PublicViews {
    private PublicViews() {}

    record GuestView(String firstName, String lastName, String phone) {
        static GuestView of(Guest g) {
            return new GuestView(g.getFirstName(), g.getLastName(), PhoneUtil.mask(g.getPhone()));
        }
    }

    record RoomTypeView(Long id, String code, String name, String nameEn) {
        static RoomTypeView of(RoomType rt) {
            return new RoomTypeView(rt.getId(), rt.getCode(), rt.getName(), rt.getNameEn());
        }
    }

    record RoomView(String roomNumber) {
        static RoomView of(Room r) {
            return r == null ? null : new RoomView(r.getRoomNumber());
        }
    }

    record ReservationView(String confirmationCode, Enums.ReservationStatus status, GuestView guest,
                           RoomTypeView roomType, RoomView room, LocalDate checkInDate, LocalDate checkOutDate,
                           int nights, int adults, int children, String promoCode, BigDecimal discountAmount,
                           BigDecimal totalAmount, BigDecimal paidAmount) {
        static ReservationView of(Reservation r) {
            return new ReservationView(r.getConfirmationCode(), r.getStatus(), GuestView.of(r.getGuest()),
                    RoomTypeView.of(r.getRoomType()), RoomView.of(r.getRoom()), r.getCheckInDate(), r.getCheckOutDate(),
                    r.getNights(), r.getAdults(), r.getChildren(), r.getPromoCode(), r.getDiscountAmount(),
                    r.getTotalAmount(), r.getPaidAmount());
        }
    }

    record LookupView(ReservationView reservation, BigDecimal balanceDue) {}

    record PaymentView(Long id, String paymentReference, BigDecimal amount,
                       Enums.PaymentMethod method, Enums.PaymentStatus status) {
        static PaymentView of(Payment p) {
            return new PaymentView(p.getId(), p.getPaymentReference(), p.getAmount(), p.getMethod(), p.getStatus());
        }
    }
}
