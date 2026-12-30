package com.bfhotel.hotel.service;

import com.bfhotel.hotel.domain.*;
import com.bfhotel.hotel.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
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
    private final PromotionRepository promotionRepo;
    private final PricingService pricingService;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;

    public ReservationService(@Value("${app.hotel.tax-rate:0.07}") double taxRate,
                              RoomTypeRepository roomTypeRepo,
                              RoomRepository roomRepo,
                              GuestRepository guestRepo,
                              ReservationRepository reservationRepo,
                              ReservationChargeRepository chargeRepo,
                              PaymentRepository paymentRepo,
                              PromotionRepository promotionRepo,
                              PricingService pricingService,
                              AuditLogService auditLogService,
                              NotificationService notificationService) {
        this.taxRate = BigDecimal.valueOf(taxRate);
        this.roomTypeRepo = roomTypeRepo;
        this.roomRepo = roomRepo;
        this.guestRepo = guestRepo;
        this.reservationRepo = reservationRepo;
        this.chargeRepo = chargeRepo;
        this.paymentRepo = paymentRepo;
        this.promotionRepo = promotionRepo;
        this.pricingService = pricingService;
        this.auditLogService = auditLogService;
        this.notificationService = notificationService;
    }

    public List<Map<String, Object>> checkAvailability(LocalDate checkIn, LocalDate checkOut, int guests) {
        if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) {
            throw new IllegalArgumentException("วันที่เช็คเอาท์ต้องมากกว่าวันที่เช็คอิน");
        }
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

            PricingService.QuoteResult quote = pricingService.calculateQuote(rt, checkIn, checkOut, null);

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("roomType", rt);
            item.put("nights", quote.nights());
            item.put("totalRooms", totalRooms);
            item.put("availableRooms", available);
            item.put("averageNightlyRate", quote.averageNightlyRate());
            item.put("seasonalAdjustment", quote.seasonalAdjustment());
            item.put("appliedSeasons", quote.appliedSeasons());
            item.put("roomSubtotal", quote.roomSubtotal());
            item.put("taxAmount", quote.taxAmount());
            item.put("totalEstimate", quote.totalAmount());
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
        return createReservation(roomTypeId, preferredRoomId, checkIn, checkOut, adults, children,
                firstName, lastName, email, phone, idNumber, nationality, specialRequests,
                null, source, initialStatus, createdBy);
    }

    @Transactional
    public Reservation createReservation(Long roomTypeId, Long preferredRoomId,
                                         LocalDate checkIn, LocalDate checkOut,
                                         int adults, int children,
                                         String firstName, String lastName,
                                         String email, String phone,
                                         String idNumber, String nationality,
                                         String specialRequests,
                                         String promoCode,
                                         Enums.ReservationSource source,
                                         Enums.ReservationStatus initialStatus,
                                         Long createdBy) {
        if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) {
            throw new IllegalArgumentException("วันที่เช็คเอาท์ต้องมากกว่าวันที่เช็คอิน");
        }

        // Acquire pessimistic write lock on the RoomType row to prevent concurrent overbooking
        RoomType rt = roomTypeRepo.findByIdForUpdate(roomTypeId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบประเภทห้องพัก"));

        List<Room> typeRooms = roomRepo.findByRoomTypeIdAndActiveTrueOrderByRoomNumberAsc(roomTypeId);
        List<Room> sellableRooms = typeRooms.stream()
                .filter(r -> r.getStatus() != Enums.RoomStatus.OUT_OF_ORDER)
                .toList();

        List<Reservation> overlapping = reservationRepo.findOverlappingActive(checkIn, checkOut);
        long bookedOfType = overlapping.stream()
                .filter(ov -> ov.getRoomType().getId().equals(roomTypeId))
                .count();

        if (bookedOfType >= sellableRooms.size()) {
            throw new IllegalStateException("ห้องพักประเภท " + rt.getName() + " เต็มแล้วในช่วงวันที่เลือก กรุณาเลือกวันอื่นหรือประเภทห้องอื่น");
        }

        Set<Long> takenRoomIds = new HashSet<>();
        for (Reservation ov : overlapping) {
            if (ov.getRoom() != null) takenRoomIds.add(ov.getRoom().getId());
        }

        Room assignedRoom;
        if (preferredRoomId != null) {
            assignedRoom = roomRepo.findById(preferredRoomId)
                    .orElseThrow(() -> new NoSuchElementException("ไม่พบห้องพักที่เลือก"));
            if (assignedRoom.getStatus() == Enums.RoomStatus.OUT_OF_ORDER || takenRoomIds.contains(assignedRoom.getId())) {
                throw new IllegalStateException("ห้องพัก " + assignedRoom.getRoomNumber() + " ไม่ว่างในช่วงวันที่เลือก");
            }
        } else {
            assignedRoom = sellableRooms.stream()
                    .filter(r -> !takenRoomIds.contains(r.getId()))
                    .findFirst()
                    .orElse(null);
        }

        Guest guest = guestRepo.findFirstByPhoneOrderByIdDesc(phone).orElseGet(Guest::new);
        guest.setFirstName(firstName);
        guest.setLastName(lastName);
        if (email != null && !email.isBlank()) guest.setEmail(email);
        guest.setPhone(phone);
        if (idNumber != null && !idNumber.isBlank()) guest.setIdNumber(idNumber);
        if (nationality != null && !nationality.isBlank()) guest.setNationality(nationality);
        guest = guestRepo.save(guest);

        PricingService.QuoteResult quote = pricingService.calculateQuote(rt, checkIn, checkOut, promoCode);
        if (promoCode != null && !promoCode.isBlank() && quote.promoError() != null) {
            throw new IllegalArgumentException(quote.promoError());
        }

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
        res.setNightlyRate(quote.averageNightlyRate());
        res.setNights(quote.nights());
        res.setRoomSubtotal(quote.roomSubtotal());
        res.setExtraCharges(BigDecimal.ZERO);
        res.setDiscountAmount(quote.discountAmount());
        res.setPromoCode(quote.promoCode());
        res.setTaxAmount(quote.taxAmount());
        res.setTotalAmount(quote.totalAmount());
        res.setPaidAmount(BigDecimal.ZERO);
        res.setSpecialRequests(specialRequests);
        res.setCreatedBy(createdBy != null ? createdBy : auditLogService.currentUserId());

        if (quote.matchedPromo() != null) {
            Promotion promo = quote.matchedPromo();
            promo.setUsedCount(promo.getUsedCount() + 1);
            promotionRepo.save(promo);
        }

        if (assignedRoom != null && assignedRoom.getStatus() == Enums.RoomStatus.AVAILABLE
                && checkIn.equals(LocalDate.now())) {
            assignedRoom.setStatus(Enums.RoomStatus.RESERVED);
            roomRepo.save(assignedRoom);
        }
        res = reservationRepo.save(res);

        auditLogService.log("CREATE_RESERVATION", "RESERVATION", res.getConfirmationCode(),
                "สร้างการจอง " + rt.getCode() + " (" + checkIn + " → " + checkOut + ") ยอดสุทธิ ฿" + res.getTotalAmount());
        notificationService.notifyBookingConfirmed(res);
        return res;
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
        res = reservationRepo.save(res);

        auditLogService.log("CHECK_IN", "RESERVATION", res.getConfirmationCode(),
                "เช็คอินเข้าห้อง " + room.getRoomNumber());
        notificationService.notifyCheckIn(res);
        return res;
    }

    @Transactional
    public Reservation checkOut(Long reservationId) {
        Reservation res = reservationRepo.findById(reservationId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรายการจอง"));
        if (res.getStatus() != Enums.ReservationStatus.CHECKED_IN) {
            throw new IllegalStateException("เช็คเอาท์ได้เฉพาะรายการที่เช็คอินแล้วเท่านั้น");
        }
        String roomNo = res.getRoom() != null ? res.getRoom().getRoomNumber() : "-";
        if (res.getRoom() != null) {
            Room room = res.getRoom();
            room.setStatus(Enums.RoomStatus.AVAILABLE);
            room.setHousekeepingStatus(Enums.HousekeepingStatus.DIRTY);
            roomRepo.save(room);
        }
        res.setStatus(Enums.ReservationStatus.CHECKED_OUT);
        res.setActualCheckOut(Instant.now());
        res = reservationRepo.save(res);

        auditLogService.log("CHECK_OUT", "RESERVATION", res.getConfirmationCode(),
                "เช็คเอาท์ออกจากห้อง " + roomNo + " (ตั้งเป็น DIRTY)");
        return res;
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
        res = reservationRepo.save(res);

        auditLogService.log("CANCEL_RESERVATION", "RESERVATION", res.getConfirmationCode(), "ยกเลิกการจอง");
        return res;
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
        charge.setCreatedBy(userId != null ? userId : auditLogService.currentUserId());
        charge = chargeRepo.save(charge);

        recalculateTotals(res);
        auditLogService.log("ADD_CHARGE", "RESERVATION", res.getConfirmationCode(),
                "เพิ่มค่าใช้จ่าย " + category + ": " + description + " (฿" + amount + ")");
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
        p.setPaymentReference(generatePaymentRef());
        p.setAmount(amount.setScale(2, RoundingMode.HALF_UP));
        p.setMethod(method);
        p.setStatus(Enums.PaymentStatus.COMPLETED);
        p.setVerifiedAt(Instant.now());
        p.setNote(note);
        p.setReceivedBy(userId != null ? userId : auditLogService.currentUserId());
        p = paymentRepo.save(p);

        res.setPaidAmount(res.getPaidAmount().add(p.getAmount()));
        if (res.getStatus() == Enums.ReservationStatus.PENDING) {
            res.setStatus(Enums.ReservationStatus.CONFIRMED);
        }
        reservationRepo.save(res);

        auditLogService.log("RECORD_PAYMENT", "PAYMENT", p.getPaymentReference(),
                "รับชำระ ฿" + p.getAmount() + " (" + method + ") สำหรับ " + res.getConfirmationCode());
        notificationService.notifyPaymentReceived(res, p);
        return p;
    }

    @Transactional
    public Payment submitPublicSlip(String confirmationCode, BigDecimal amount,
                                    Enums.PaymentMethod method, String slipData, String note) {
        Reservation res = reservationRepo.findByConfirmationCodeIgnoreCase(confirmationCode.trim())
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรหัสการจอง " + confirmationCode));
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("จำนวนเงินต้องมากกว่า 0");
        }
        if (slipData == null || slipData.isBlank()) {
            throw new IllegalArgumentException("กรุณาแนบรูปสลิปการโอนเงิน");
        }
        if (slipData.length() > 4_000_000) {
            throw new IllegalArgumentException("ไฟล์สลิปมีขนาดใหญ่เกินไป (สูงสุด ~3 MB)");
        }
        Payment p = new Payment();
        p.setReservationId(res.getId());
        p.setPaymentReference(generatePaymentRef());
        p.setAmount(amount.setScale(2, RoundingMode.HALF_UP));
        p.setMethod(method != null ? method : Enums.PaymentMethod.PROMPTPAY);
        p.setStatus(Enums.PaymentStatus.PENDING);
        p.setSlipData(slipData);
        p.setNote(note != null && !note.isBlank() ? note : "แนบสลิปออนไลน์จากเว็บไซต์");
        p = paymentRepo.save(p);

        auditLogService.log("SUBMIT_SLIP", "PAYMENT", p.getPaymentReference(),
                "ลูกค้าแนบสลิป ฿" + p.getAmount() + " สำหรับ " + res.getConfirmationCode());
        return p;
    }

    @Transactional
    public Payment verifyPayment(Long paymentId, boolean approve, String note) {
        Payment p = paymentRepo.findById(paymentId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรายการชำระเงิน"));
        if (p.getStatus() != Enums.PaymentStatus.PENDING) {
            throw new IllegalStateException("รายการนี้ถูกตรวจสอบไปแล้ว");
        }
        Reservation res = reservationRepo.findById(p.getReservationId())
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรายการจอง"));
        p.setVerifiedAt(Instant.now());
        p.setReceivedBy(auditLogService.currentUserId());
        if (note != null && !note.isBlank()) {
            p.setNote((p.getNote() == null ? "" : p.getNote() + " | ") + note);
        }

        if (approve) {
            p.setStatus(Enums.PaymentStatus.COMPLETED);
            p = paymentRepo.save(p);
            res.setPaidAmount(res.getPaidAmount().add(p.getAmount()));
            if (res.getStatus() == Enums.ReservationStatus.PENDING) {
                res.setStatus(Enums.ReservationStatus.CONFIRMED);
            }
            reservationRepo.save(res);
            auditLogService.log("VERIFY_PAYMENT", "PAYMENT", p.getPaymentReference(),
                    "อนุมัติสลิป ฿" + p.getAmount() + " สำหรับ " + res.getConfirmationCode());
            notificationService.notifyPaymentReceived(res, p);
        } else {
            p.setStatus(Enums.PaymentStatus.FAILED);
            p = paymentRepo.save(p);
            auditLogService.log("REJECT_PAYMENT", "PAYMENT", p.getPaymentReference(),
                    "ปฏิเสธสลิปสำหรับ " + res.getConfirmationCode());
        }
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
        StringBuilder sb = new StringBuilder("BF-");
        for (int i = 0; i < 6; i++) {
            sb.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length())));
        }
        return sb.toString();
    }

    private String generatePaymentRef() {
        return "PAY-" + (System.currentTimeMillis() % 100000000L) + "-" + (10 + random.nextInt(89));
    }
}
