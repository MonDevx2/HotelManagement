package com.grandaurora.hotel.service;

import com.grandaurora.hotel.domain.*;
import com.grandaurora.hotel.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class ReservationService {
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final SecureRandom random = new SecureRandom();
    private final BigDecimal taxRate;

    private final RoomTypeRepository roomTypeRepo;
    private final RoomRepository roomRepo;
    private final GuestRepository guestRepo;
    private final ReservationRepository reservationRepo;
    private final ReservationChargeRepository chargeRepo;
    private final PaymentRepository paymentRepo;

    public ReservationService(@Value("${app.hotel.tax-rate:0.07}") double taxRate,
                              RoomTypeRepository roomTypeRepo,
                              RoomRepository roomRepo,
                              GuestRepository guestRepo,
                              ReservationRepository reservationRepo,
                              ReservationChargeRepository chargeRepo,
                              PaymentRepository paymentRepo) {
        this.taxRate = BigDecimal.valueOf(taxRate);
        this.roomTypeRepo = roomTypeRepo;
        this.roomRepo = roomRepo;
        this.guestRepo = guestRepo;
        this.reservationRepo = reservationRepo;
        this.chargeRepo = chargeRepo;
        this.paymentRepo = paymentRepo;
    }

    public List<Map<String, Object>> checkAvailability(LocalDate checkIn, LocalDate checkOut, int guests) {
        if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) {
            throw new IllegalArgumentException("วันที่เช็คเอาท์ต้องมากกว่าวันที่เช็คอิน");
        }
        int nights = (int) ChronoUnit.DAYS.between(checkIn, checkOut);
        List<RoomType> types = roomTypeRepo.findByActiveTrueOrderByBasePriceAsc();
        List<Room> allRooms = roomRepo.findByActiveTrueOrderByFloorAscRoomNumberAsc();
        List<Reservation> overlapping = reservationRepo.findOverlappingActive(checkIn, checkOut);

        List<Map<String, Object>> result = new ArrayList<>();
        for (RoomType rt : types) {
            if (rt.getMaxAdults() + rt.getMaxChildren() < guests) continue;
            long totalRooms = allRooms.stream()
                    .filter(r -> r.getRoomType().getId().equals(rt.getId())
                            && r.getStatus() != Enums.RoomStatus.OUT_OF_ORDER)
                    .count();
            long bookedCount = overlapping.stream()
                    .filter(res -> res.getRoomType().getId().equals(rt.getId()))
                    .count();
            long available = Math.max(0, totalRooms - bookedCount);

            BigDecimal subtotal = rt.getBasePrice().multiply(BigDecimal.valueOf(nights));
            BigDecimal tax = subtotal.multiply(taxRate).setScale(2, RoundingMode.HALF_UP);
            BigDecimal total = subtotal.add(tax);

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("roomType", rt);
            item.put("nights", nights);
            item.put("totalRooms", totalRooms);
            item.put("availableRooms", available);
            item.put("roomSubtotal", subtotal);
            item.put("taxAmount", tax);
            item.put("totalEstimate", total);
            result.add(item);
        }
        return result;
    }

    @Transactional
    public Reservation createReservation(Long roomTypeId, Long preferredRoomId,
                                         LocalDate checkIn, LocalDate checkOut,
                                         int adults, int children,
                                         String firstName, String lastName,
                                         String email, String phone,
                                         String idNumber, String nationality,
                                         String specialRequests,
                                         Enums.ReservationSource source,
                                         Enums.ReservationStatus initialStatus,
                                         Long createdBy) {
        if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) {
            throw new IllegalArgumentException("วันที่เช็คเอาท์ต้องมากกว่าวันที่เช็คอิน");
        }
        RoomType rt = roomTypeRepo.findById(roomTypeId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบประเภทห้องพัก"));

        Guest guest = guestRepo.findFirstByPhoneOrderByIdDesc(phone).orElseGet(Guest::new);
        guest.setFirstName(firstName);
        guest.setLastName(lastName);
        if (email != null && !email.isBlank()) guest.setEmail(email);
        guest.setPhone(phone);
        if (idNumber != null && !idNumber.isBlank()) guest.setIdNumber(idNumber);
        if (nationality != null && !nationality.isBlank()) guest.setNationality(nationality);
        guest = guestRepo.save(guest);

        Room assignedRoom = null;
        if (preferredRoomId != null) {
            assignedRoom = roomRepo.findById(preferredRoomId)
                    .orElseThrow(() -> new NoSuchElementException("ไม่พบห้องพักที่เลือก"));
        } else {
            List<Reservation> overlapping = reservationRepo.findOverlappingActive(checkIn, checkOut);
            Set<Long> takenRoomIds = new HashSet<>();
            for (Reservation ov : overlapping) {
                if (ov.getRoom() != null) takenRoomIds.add(ov.getRoom().getId());
            }
            assignedRoom = roomRepo.findByRoomTypeIdAndActiveTrueOrderByRoomNumberAsc(roomTypeId).stream()
                    .filter(r -> r.getStatus() != Enums.RoomStatus.OUT_OF_ORDER && !takenRoomIds.contains(r.getId()))
                    .findFirst()
                    .orElse(null);
        }

        int nights = (int) Math.max(1, ChronoUnit.DAYS.between(checkIn, checkOut));
        BigDecimal rate = rt.getBasePrice();
        BigDecimal subtotal = rate.multiply(BigDecimal.valueOf(nights));
        BigDecimal tax = subtotal.multiply(taxRate).setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = subtotal.add(tax);

        Reservation res = new Reservation();
        res.setConfirmationCode(generateConfirmationCode());
        res.setGuest(guest);
        res.setRoomType(rt);
        res.setRoom(assignedRoom);
        res.setCheckInDate(checkIn);
        res.setCheckOutDate(checkOut);
        res.setAdults(Math.max(1, adults));
        res.setChildren(Math.max(0, children));
        res.setStatus(initialStatus != null ? initialStatus : Enums.ReservationStatus.CONFIRMED);
        res.setSource(source != null ? source : Enums.ReservationSource.WEBSITE);
        res.setNightlyRate(rate);
        res.setNights(nights);
        res.setRoomSubtotal(subtotal);
        res.setExtraCharges(BigDecimal.ZERO);
        res.setTaxAmount(tax);
        res.setDiscountAmount(BigDecimal.ZERO);
        res.setTotalAmount(total);
        res.setPaidAmount(BigDecimal.ZERO);
        res.setSpecialRequests(specialRequests);
        res.setCreatedBy(createdBy);

        if (assignedRoom != null && assignedRoom.getStatus() == Enums.RoomStatus.AVAILABLE
                && checkIn.equals(LocalDate.now())) {
            assignedRoom.setStatus(Enums.RoomStatus.RESERVED);
            roomRepo.save(assignedRoom);
        }
        return reservationRepo.save(res);
    }

    @Transactional
    public Reservation checkIn(Long reservationId, Long roomId) {
        Reservation res = reservationRepo.findById(reservationId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรายการจอง"));
        if (res.getStatus() == Enums.ReservationStatus.CHECKED_OUT
                || res.getStatus() == Enums.ReservationStatus.CANCELLED) {
            throw new IllegalStateException("ไม่สามารถเช็คอินรายการจองนี้ได้");
        }
        Room room = roomId != null
                ? roomRepo.findById(roomId).orElseThrow(() -> new NoSuchElementException("ไม่พบห้องพัก"))
                : res.getRoom();
        if (room == null) {
            room = roomRepo.findByRoomTypeIdAndActiveTrueOrderByRoomNumberAsc(res.getRoomType().getId()).stream()
                    .filter(r -> r.getStatus() == Enums.RoomStatus.AVAILABLE || r.getStatus() == Enums.RoomStatus.RESERVED)
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("ไม่มีห้องว่างสำหรับประเภทห้องนี้ กรุณาเลือกห้องด้วยตนเอง"));
        }
        room.setStatus(Enums.RoomStatus.OCCUPIED);
        roomRepo.save(room);

        res.setRoom(room);
        res.setStatus(Enums.ReservationStatus.CHECKED_IN);
        res.setActualCheckIn(Instant.now());
        return reservationRepo.save(res);
    }

    @Transactional
    public Reservation checkOut(Long reservationId) {
        Reservation res = reservationRepo.findById(reservationId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรายการจอง"));
        if (res.getStatus() != Enums.ReservationStatus.CHECKED_IN) {
            throw new IllegalStateException("เช็คเอาท์ได้เฉพาะรายการที่เช็คอินแล้วเท่านั้น");
        }
        if (res.getRoom() != null) {
            Room room = res.getRoom();
            room.setStatus(Enums.RoomStatus.AVAILABLE);
            room.setHousekeepingStatus(Enums.HousekeepingStatus.DIRTY);
            roomRepo.save(room);
        }
        res.setStatus(Enums.ReservationStatus.CHECKED_OUT);
        res.setActualCheckOut(Instant.now());
        return reservationRepo.save(res);
    }

    @Transactional
    public Reservation cancel(Long reservationId) {
        Reservation res = reservationRepo.findById(reservationId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรายการจอง"));
        if (res.getStatus() == Enums.ReservationStatus.CHECKED_IN
                || res.getStatus() == Enums.ReservationStatus.CHECKED_OUT) {
            throw new IllegalStateException("ไม่สามารถยกเลิกรายการที่เข้าพักแล้วได้");
        }
        if (res.getRoom() != null && res.getRoom().getStatus() == Enums.RoomStatus.RESERVED) {
            Room room = res.getRoom();
            room.setStatus(Enums.RoomStatus.AVAILABLE);
            roomRepo.save(room);
        }
        res.setStatus(Enums.ReservationStatus.CANCELLED);
        return reservationRepo.save(res);
    }

    @Transactional
    public ReservationCharge addCharge(Long reservationId, Enums.ChargeCategory category,
                                       String description, int quantity, BigDecimal unitPrice, Long userId) {
        Reservation res = reservationRepo.findById(reservationId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรายการจอง"));
        BigDecimal amount = unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
        ReservationCharge charge = new ReservationCharge();
        charge.setReservationId(reservationId);
        charge.setCategory(category);
        charge.setDescription(description);
        charge.setQuantity(quantity);
        charge.setUnitPrice(unitPrice);
        charge.setAmount(amount);
        charge.setCreatedBy(userId);
        charge = chargeRepo.save(charge);

        recalculateTotals(res);
        return charge;
    }

    @Transactional
    public Payment recordPayment(Long reservationId, BigDecimal amount, Enums.PaymentMethod method,
                                 String note, Long userId) {
        Reservation res = reservationRepo.findById(reservationId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรายการจอง"));
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("จำนวนเงินต้องมากกว่า 0");
        }
        Payment p = new Payment();
        p.setReservationId(reservationId);
        p.setPaymentReference("PAY-" + System.currentTimeMillis() % 100000000);
        p.setAmount(amount.setScale(2, RoundingMode.HALF_UP));
        p.setMethod(method);
        p.setStatus(Enums.PaymentStatus.COMPLETED);
        p.setNote(note);
        p.setReceivedBy(userId);
        p = paymentRepo.save(p);

        res.setPaidAmount(res.getPaidAmount().add(p.getAmount()));
        if (res.getStatus() == Enums.ReservationStatus.PENDING) {
            res.setStatus(Enums.ReservationStatus.CONFIRMED);
        }
        reservationRepo.save(res);
        return p;
    }

    private void recalculateTotals(Reservation res) {
        List<ReservationCharge> charges = chargeRepo.findByReservationIdOrderByChargedAtDesc(res.getId());
        BigDecimal extraSum = charges.stream()
                .map(ReservationCharge::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        res.setExtraCharges(extraSum);
        BigDecimal taxable = res.getRoomSubtotal().add(extraSum).subtract(res.getDiscountAmount());
        if (taxable.compareTo(BigDecimal.ZERO) < 0) taxable = BigDecimal.ZERO;
        BigDecimal tax = taxable.multiply(taxRate).setScale(2, RoundingMode.HALF_UP);
        res.setTaxAmount(tax);
        res.setTotalAmount(taxable.add(tax));
        reservationRepo.save(res);
    }

    private String generateConfirmationCode() {
        StringBuilder sb = new StringBuilder("GA-");
        for (int i = 0; i < 6; i++) {
            sb.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length())));
        }
        return sb.toString();
    }
}
