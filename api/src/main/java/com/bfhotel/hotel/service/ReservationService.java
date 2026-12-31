package com.bfhotel.hotel.service;

import com.bfhotel.hotel.domain.*;
import com.bfhotel.hotel.repository.*;
import com.bfhotel.hotel.util.SlipImageValidator;
import jakarta.persistence.EntityManager;
import com.bfhotel.hotel.util.PhoneUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class ReservationService {
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    static final int MAX_ADVANCE_DAYS = 730;
    private static final int MAX_PENDING_SLIPS = 3;
    private static final Duration SLIP_RETRY = Duration.ofHours(2);
    private static final DateTimeFormatter DUE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Set<Enums.ReservationStatus> ACTIVE = EnumSet.of(Enums.ReservationStatus.PENDING,
            Enums.ReservationStatus.CONFIRMED, Enums.ReservationStatus.CHECKED_IN);
    private final SecureRandom random = new SecureRandom();
    private final BigDecimal taxRate;

    private final RoomTypeRepository roomTypeRepo;
    private final RoomRepository roomRepo;
    private final GuestRepository guestRepo;
    private final ReservationRepository reservationRepo;
    private final ReservationChargeRepository chargeRepo;
    private final PaymentRepository paymentRepo;
    private final PromotionRepository promotionRepo;
    private final BookingPolicyRepository policyRepo;
    private final RefundService refundService;
    private final PricingService pricingService;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;
    private final EntityManager entityManager;
    private final Clock clock;

    public ReservationService(@Value("${app.hotel.tax-rate:0.07}") double taxRate,
                              RoomTypeRepository roomTypeRepo,
                              RoomRepository roomRepo,
                              GuestRepository guestRepo,
                              ReservationRepository reservationRepo,
                              ReservationChargeRepository chargeRepo,
                              PaymentRepository paymentRepo,
                              PromotionRepository promotionRepo,
                              BookingPolicyRepository policyRepo,
                              RefundService refundService,
                              PricingService pricingService,
                              AuditLogService auditLogService,
                              NotificationService notificationService,
                              EntityManager entityManager,
                              Clock clock) {
        this.taxRate = BigDecimal.valueOf(taxRate);
        this.roomTypeRepo = roomTypeRepo;
        this.roomRepo = roomRepo;
        this.guestRepo = guestRepo;
        this.reservationRepo = reservationRepo;
        this.chargeRepo = chargeRepo;
        this.paymentRepo = paymentRepo;
        this.promotionRepo = promotionRepo;
        this.policyRepo = policyRepo;
        this.refundService = refundService;
        this.pricingService = pricingService;
        this.auditLogService = auditLogService;
        this.notificationService = notificationService;
        this.entityManager = entityManager;
        this.clock = clock;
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
                                         String promoCode,
                                         Enums.ReservationSource source,
                                         Enums.ReservationStatus initialStatus,
                                         Long createdBy) {
        if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) {
            throw new IllegalArgumentException("วันที่เช็คเอาท์ต้องมากกว่าวันที่เช็คอิน");
        }
        boolean fromWebsite = source == Enums.ReservationSource.WEBSITE;
        LocalDate today = LocalDate.now(clock);
        // Staff may still enter a guest who arrives after midnight for the night before.
        if (checkIn.isBefore(fromWebsite ? today : today.minusDays(1))) {
            throw new IllegalArgumentException("วันที่เช็คอินผ่านไปแล้ว");
        }
        if (checkIn.isAfter(today.plusDays(MAX_ADVANCE_DAYS))) {
            throw new IllegalArgumentException("จองล่วงหน้าได้ไม่เกิน " + MAX_ADVANCE_DAYS + " วัน");
        }

        // Acquire pessimistic write lock on the RoomType row to prevent concurrent overbooking
        RoomType rt = lockRoomsOfType(roomTypeId);
        if (!rt.isActive()) {
            throw new IllegalStateException("ห้องพักประเภทนี้ปิดการขายแล้ว");
        }
        if (adults > rt.getMaxAdults() || Math.max(0, children) + Math.max(1, adults) > rt.getMaxAdults() + rt.getMaxChildren()) {
            throw new IllegalArgumentException("ห้องประเภทนี้พักได้ไม่เกินผู้ใหญ่ " + rt.getMaxAdults()
                    + " คน และเด็ก " + rt.getMaxChildren() + " คน");
        }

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
            if (!assignedRoom.isActive() || !assignedRoom.getRoomType().getId().equals(roomTypeId)) {
                throw new IllegalArgumentException("ห้อง " + assignedRoom.getRoomNumber() + " ไม่ใช่ห้องประเภทที่เลือก");
            }
            if (assignedRoom.getStatus() == Enums.RoomStatus.OUT_OF_ORDER || takenRoomIds.contains(assignedRoom.getId())) {
                throw new IllegalStateException("ห้องพัก " + assignedRoom.getRoomNumber() + " ไม่ว่างในช่วงวันที่เลือก");
            }
        } else {
            assignedRoom = sellableRooms.stream()
                    .filter(r -> !takenRoomIds.contains(r.getId()))
                    .findFirst()
                    .orElse(null);
        }

        // A web visitor is not verified, so their booking never touches an existing guest record.
        // Staff reuse a record only when both name and phone match: families and companies share numbers.
        Guest guest = fromWebsite ? new Guest()
                : guestRepo.findFirstByPhoneAndFirstNameIgnoreCaseAndLastNameIgnoreCaseOrderByIdDesc(phone, firstName, lastName)
                        .orElseGet(Guest::new);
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
        applyPolicy(res, fromWebsite);
        res.setSpecialRequests(specialRequests);
        res.setCreatedBy(createdBy != null ? createdBy : auditLogService.currentUserId());

        if (quote.matchedPromo() != null) {
            Promotion promo = quote.matchedPromo();
            promo.setUsedCount(promo.getUsedCount() + 1);
            promotionRepo.save(promo);
        }

        if (assignedRoom != null && assignedRoom.getStatus() == Enums.RoomStatus.AVAILABLE
                && checkIn.equals(today)) {
            assignedRoom.setStatus(Enums.RoomStatus.RESERVED);
            roomRepo.save(assignedRoom);
        }
        res = reservationRepo.save(res);

        auditLogService.log("CREATE_RESERVATION", "RESERVATION", res.getConfirmationCode(),
                "สร้างการจอง " + rt.getCode() + " (" + checkIn + " → " + checkOut + ") ยอดสุทธิ ฿" + res.getTotalAmount());
        if (res.getDepositDueAt() != null) {
            notificationService.notifyDepositRequested(res, DUE_FORMAT.format(res.getDepositDueAt().atZone(clock.getZone())));
        } else {
            notificationService.notifyBookingConfirmed(res);
        }
        return res;
    }

    /** Copies today's terms onto the booking. Only web bookings owe a deposit; staff take payment as they see fit. */
    private void applyPolicy(Reservation res, boolean fromWebsite) {
        BookingPolicy policy = policyRepo.current();
        res.setFreeCancelUntil(res.getCheckInDate().minusDays(policy.getFreeCancelDays()));
        res.setLateCancelFeePercent(policy.getLateCancelFeePercent());
        res.setNoShowFeePercent(policy.getNoShowFeePercent());
        BigDecimal deposit = depositFor(res.getTotalAmount(), policy);
        if (fromWebsite && deposit.signum() > 0) {
            Instant endOfArrivalDay = res.getCheckInDate().plusDays(1).atStartOfDay(clock.getZone()).toInstant();
            Instant holdUntil = clock.instant().plus(Duration.ofHours(policy.getHoldHours()));
            res.setStatus(Enums.ReservationStatus.PENDING);
            res.setDepositAmount(deposit);
            res.setDepositDueAt(holdUntil.isBefore(endOfArrivalDay) ? holdUntil : endOfArrivalDay);
        }
    }

    /** What an online booking pays up front, in whole baht. */
    public static BigDecimal depositFor(BigDecimal total, BookingPolicy policy) {
        return percentOf(total, policy.getDepositPercent(), RoundingMode.UP).setScale(0, RoundingMode.UP).min(total);
    }

    /** Same answer for a wrong code and a wrong phone, so neither can be guessed on its own. */
    public static Reservation requirePhone(Optional<Reservation> found, String phone) {
        String normalized = PhoneUtil.normalize(phone);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("กรุณากรอกเบอร์โทรศัพท์ที่ใช้จอง");
        }
        return found.filter(r -> PhoneUtil.normalize(r.getGuest().getPhone()).equals(normalized))
                .orElseThrow(() -> new NoSuchElementException("ไม่พบการจองที่ตรงกับรหัสและเบอร์โทรศัพท์นี้"));
    }

    @Transactional
    public Reservation checkIn(Long reservationId, Long roomId) {
        Reservation res = lockReservation(reservationId);
        if (res.getStatus() != Enums.ReservationStatus.PENDING
                && res.getStatus() != Enums.ReservationStatus.CONFIRMED) {
            throw new IllegalStateException("เช็คอินได้เฉพาะการจองที่ยังไม่เข้าพักและไม่ถูกยกเลิก");
        }
        LocalDate today = LocalDate.now(clock);
        if (today.isBefore(res.getCheckInDate())) {
            throw new IllegalStateException("ยังไม่ถึงวันเช็คอิน (" + res.getCheckInDate() + ")");
        }
        if (!today.isBefore(res.getCheckOutDate())) {
            throw new IllegalStateException("เลยวันเช็คเอาท์ของการจองนี้แล้ว (" + res.getCheckOutDate() + ")");
        }
        Room room = roomId != null
                ? pickRequestedRoom(res, roomId, today)
                : pickReadyRoom(res, today);
        room.setStatus(Enums.RoomStatus.OCCUPIED);
        roomRepo.save(room);

        Room bookedRoom = res.getRoom();
        res.setRoom(room);
        res.setStatus(Enums.ReservationStatus.CHECKED_IN);
        res.setActualCheckIn(Instant.now());
        res = reservationRepo.save(res);
        if (bookedRoom != null && !bookedRoom.getId().equals(room.getId())) {
            releaseReservedRoom(bookedRoom, res.getId(), today);
        }

        auditLogService.log("CHECK_IN", "RESERVATION", res.getConfirmationCode(),
                "เช็คอินเข้าห้อง " + room.getRoomNumber());
        notificationService.notifyCheckIn(res);
        return res;
    }

    private Room pickRequestedRoom(Reservation res, Long roomId, LocalDate today) {
        Room room = roomRepo.findById(roomId).orElseThrow(() -> new NoSuchElementException("ไม่พบห้องพัก"));
        lockRoomsOfType(room.getRoomType().getId());
        entityManager.refresh(room);
        String problem = whyNotReady(room);
        if (problem != null) {
            throw new IllegalStateException("ห้อง " + room.getRoomNumber() + " " + problem);
        }
        if (roomsHeldByOthers(res, today).contains(room.getId())) {
            throw new IllegalStateException("ห้อง " + room.getRoomNumber() + " มีการจองอื่นในช่วงวันเดียวกัน");
        }
        return room;
    }

    /** The booked room when it is ready, otherwise another ready room of the same type. */
    private Room pickReadyRoom(Reservation res, LocalDate today) {
        Room booked = res.getRoom();
        Long typeId = booked != null ? booked.getRoomType().getId() : res.getRoomType().getId();
        lockRoomsOfType(typeId);
        List<Room> rooms = new ArrayList<>(roomRepo.findByRoomTypeIdAndActiveTrueOrderByRoomNumberAsc(typeId));
        rooms.forEach(entityManager::refresh);
        if (booked != null) {
            rooms.sort(Comparator.comparing((Room r) -> !r.getId().equals(booked.getId())));
        }
        Set<Long> held = roomsHeldByOthers(res, today);
        return rooms.stream()
                .filter(r -> whyNotReady(r) == null && !held.contains(r.getId()))
                .findFirst()
                .orElseThrow(() -> {
                    String reason = booked != null ? whyNotReady(booked) : null;
                    return new IllegalStateException(reason != null
                            ? "ห้อง " + booked.getRoomNumber() + " " + reason + " และไม่มีห้องประเภทเดียวกันที่พร้อมเข้าพัก"
                            : "ไม่มีห้องประเภทนี้ที่พร้อมเข้าพัก");
                });
    }

    /** Booking and check-in both take this lock, so two guests cannot be given the same room at once. */
    RoomType lockRoomsOfType(Long roomTypeId) {
        return roomTypeRepo.findByIdForUpdate(roomTypeId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบประเภทห้องพัก"));
    }

    static String whyNotReady(Room room) {
        if (!room.isActive()) return "ปิดใช้งานอยู่";
        if (room.getStatus() == Enums.RoomStatus.OCCUPIED) return "ยังมีแขกพักอยู่";
        if (room.getStatus() == Enums.RoomStatus.OUT_OF_ORDER) return "ปิดซ่อมอยู่";
        if (room.getHousekeepingStatus() != Enums.HousekeepingStatus.CLEAN) return "ยังทำความสะอาดไม่เสร็จ";
        return null;
    }

    private Set<Long> roomsHeldByOthers(Reservation res, LocalDate from) {
        Set<Long> held = new HashSet<>();
        for (Reservation other : reservationRepo.findOverlappingActive(from, res.getCheckOutDate())) {
            if (other.getRoom() != null && !other.getId().equals(res.getId())) held.add(other.getRoom().getId());
        }
        return held;
    }

    /** Frees a RESERVED room, unless another booking still needs it today. */
    void releaseReservedRoom(Room room, Long reservationId, LocalDate today) {
        if (room.getStatus() != Enums.RoomStatus.RESERVED) return;
        boolean stillNeeded = reservationRepo.findOverlappingActive(today, today.plusDays(1)).stream()
                .anyMatch(o -> !o.getId().equals(reservationId)
                        && o.getRoom() != null && o.getRoom().getId().equals(room.getId()));
        if (!stillNeeded) {
            room.setStatus(Enums.RoomStatus.AVAILABLE);
            roomRepo.save(room);
        }
    }

    Reservation lockReservation(Long reservationId) {
        return reservationRepo.findByIdForUpdate(reservationId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรายการจอง"));
    }

    /** @param unpaidReason why a manager lets the guest leave with a balance, or null when the bill must be settled */
    @Transactional
    public Reservation checkOut(Long reservationId, String unpaidReason) {
        Reservation res = lockReservation(reservationId);
        if (res.getStatus() != Enums.ReservationStatus.CHECKED_IN) {
            throw new IllegalStateException("เช็คเอาท์ได้เฉพาะรายการที่เช็คอินแล้วเท่านั้น");
        }
        BigDecimal balanceDue = res.getBalanceDue();
        if (balanceDue.signum() > 0 && unpaidReason == null) {
            boolean slipWaiting = paymentRepo.countByReservationIdAndStatus(reservationId, Enums.PaymentStatus.PENDING) > 0;
            throw new IllegalStateException("ยังมียอดค้างชำระ ฿" + balanceDue
                    + (slipWaiting ? " และมีสลิปรอตรวจสอบอยู่" : "") + " กรุณาเคลียร์ยอดก่อนเช็คเอาท์");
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
        if (balanceDue.signum() > 0) {
            auditLogService.log("CHECK_OUT_UNPAID", "RESERVATION", res.getConfirmationCode(),
                    "อนุมัติเช็คเอาท์ทั้งที่ค้าง ฿" + balanceDue + " เหตุผล: " + unpaidReason);
        }
        return res;
    }

    /** What cancelling now would cost, under the terms this booking was made with. */
    public record CloseQuote(BigDecimal paid, BigDecimal fee, BigDecimal refund, LocalDate freeCancelUntil, long pendingSlips) {}

    /** @param refundAmount null for the amount the terms give */
    public record CloseRequest(String reason, BigDecimal refundAmount, String payoutDetails) {}

    @Transactional(readOnly = true)
    public CloseQuote quoteClose(Long reservationId, boolean noShow) {
        return quoteClose(reservationRepo.findById(reservationId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรายการจอง")), noShow);
    }

    private CloseQuote quoteClose(Reservation res, boolean noShow) {
        boolean free = !noShow && res.getFreeCancelUntil() != null
                && !LocalDate.now(clock).isAfter(res.getFreeCancelUntil());
        int feePercent = noShow ? res.getNoShowFeePercent() : free ? 0 : res.getLateCancelFeePercent();
        BigDecimal held = refundService.refundable(res);
        BigDecimal fee = percentOf(res.getTotalAmount(), feePercent, RoundingMode.HALF_UP).min(held);
        return new CloseQuote(held, fee, held.subtract(fee), res.getFreeCancelUntil(),
                paymentRepo.countByReservationIdAndStatus(res.getId(), Enums.PaymentStatus.PENDING));
    }

    static BigDecimal percentOf(BigDecimal amount, int percent, RoundingMode rounding) {
        return amount.multiply(BigDecimal.valueOf(percent)).divide(BigDecimal.valueOf(100), 2, rounding);
    }

    /** @param mayChooseRefund whether the caller may refund another amount than the terms give */
    @Transactional
    public Reservation cancel(Long reservationId, CloseRequest req, boolean mayChooseRefund) {
        return close(reservationId, Enums.ReservationStatus.CANCELLED, req, mayChooseRefund);
    }

    @Transactional
    public Reservation markNoShow(Long reservationId, CloseRequest req, boolean mayChooseRefund) {
        return close(reservationId, Enums.ReservationStatus.NO_SHOW, req, mayChooseRefund);
    }

    private Reservation close(Long reservationId, Enums.ReservationStatus outcome, CloseRequest req, boolean mayChooseRefund) {
        Reservation res = lockReservation(reservationId);
        boolean noShow = outcome == Enums.ReservationStatus.NO_SHOW;
        if (res.getStatus() != Enums.ReservationStatus.PENDING
                && res.getStatus() != Enums.ReservationStatus.CONFIRMED) {
            throw new IllegalStateException("ยกเลิกได้เฉพาะการจองที่ยังไม่เข้าพักและยังไม่ถูกยกเลิก");
        }
        if (noShow && !LocalDate.now(clock).isAfter(res.getCheckInDate())) {
            throw new IllegalStateException("บันทึกว่าไม่มาพักได้ตั้งแต่วันถัดจากวันเช็คอิน");
        }
        CloseQuote quote = quoteClose(res, noShow);
        BigDecimal refundAmount = req.refundAmount() != null ? req.refundAmount() : quote.refund();
        if (refundAmount.signum() < 0) {
            throw new IllegalArgumentException("ยอดคืนเงินต้องไม่ติดลบ");
        }
        if (refundAmount.compareTo(quote.refund()) != 0 && !mayChooseRefund) {
            throw new AccessDeniedException("ต้องให้ผู้จัดการกำหนดยอดคืนเงินที่ต่างจากเงื่อนไข");
        }
        String reason = req.reason() == null || req.reason().isBlank()
                ? (noShow ? "ไม่มาเข้าพัก" : "ยกเลิกโดยพนักงาน") : req.reason().trim();
        if (refundAmount.signum() > 0) {
            refundService.request(res, refundAmount, reason, req.payoutDetails());
        }
        return finishClosing(res, outcome, reason);
    }

    private Reservation finishClosing(Reservation res, Enums.ReservationStatus outcome, String reason) {
        if (res.getRoom() != null) {
            releaseReservedRoom(res.getRoom(), res.getId(), LocalDate.now(clock));
        }
        res.setStatus(outcome);
        res.setClosedAt(clock.instant());
        res.setCloseReason(reason);
        res = reservationRepo.save(res);
        if (outcome == Enums.ReservationStatus.CANCELLED && res.getPromoCode() != null) {
            promotionRepo.findByCodeIgnoreCase(res.getPromoCode()).ifPresent(promo -> {
                promo.setUsedCount(Math.max(0, promo.getUsedCount() - 1));
                promotionRepo.save(promo);
            });
        }
        auditLogService.log(outcome == Enums.ReservationStatus.NO_SHOW ? "NO_SHOW" : "CANCEL_RESERVATION",
                "RESERVATION", res.getConfirmationCode(), reason);
        notificationService.notifyBookingClosed(res);
        return res;
    }

    /** Cancels a web booking whose deposit never came. A slip that waits for review keeps the room. */
    @Transactional
    public void releaseIfDepositOverdue(Long reservationId) {
        Reservation res = lockReservation(reservationId);
        boolean overdue = res.getStatus() == Enums.ReservationStatus.PENDING
                && res.getPaidAmount().signum() == 0
                && res.getDepositDueAt() != null && res.getDepositDueAt().isBefore(clock.instant());
        if (overdue && paymentRepo.countByReservationIdAndStatus(reservationId, Enums.PaymentStatus.PENDING) == 0) {
            finishClosing(res, Enums.ReservationStatus.CANCELLED, "ไม่ได้ชำระมัดจำภายในเวลาที่กำหนด");
        }
    }

    @Transactional
    public ReservationCharge addCharge(Long reservationId, Enums.ChargeCategory category,
                                       String description, int quantity, BigDecimal unitPrice, Long userId) {
        Reservation res = lockReservation(reservationId);
        if (!ACTIVE.contains(res.getStatus())) {
            throw new IllegalStateException("เพิ่มค่าใช้จ่ายได้เฉพาะการจองที่ยังใช้งานอยู่");
        }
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
        Reservation res = lockReservation(reservationId);
        amount = payableAmount(res, amount);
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
        boolean confirmed = confirmOncePaid(res);
        reservationRepo.save(res);

        auditLogService.log("RECORD_PAYMENT", "PAYMENT", p.getPaymentReference(),
                "รับชำระ ฿" + p.getAmount() + " (" + method + ") สำหรับ " + res.getConfirmationCode());
        notificationService.notifyPaymentReceived(res, p);
        if (confirmed) notificationService.notifyBookingConfirmed(res);
        return p;
    }

    @Transactional
    public Payment submitPublicSlip(String confirmationCode, BigDecimal amount,
                                    Enums.PaymentMethod method, String slipData, String note) {
        Reservation res = reservationRepo.findByCodeForUpdate(confirmationCode.trim())
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรหัสการจอง " + confirmationCode));
        amount = payableAmount(res, amount);
        SlipImageValidator.validate(slipData);
        if (paymentRepo.countByReservationIdAndStatus(res.getId(), Enums.PaymentStatus.PENDING) >= MAX_PENDING_SLIPS) {
            throw new IllegalStateException("มีสลิปรอตรวจสอบอยู่แล้ว กรุณารอพนักงานตรวจสอบก่อนส่งเพิ่ม");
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
        res.touch();
        reservationRepo.save(res);

        auditLogService.log("SUBMIT_SLIP", "PAYMENT", p.getPaymentReference(),
                "ลูกค้าแนบสลิป ฿" + p.getAmount() + " สำหรับ " + res.getConfirmationCode());
        return p;
    }

    @Transactional
    public Payment verifyPayment(Long paymentId, boolean approve, String note, boolean manager) {
        Payment p = paymentRepo.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรายการชำระเงิน"));
        if (p.getStatus() != Enums.PaymentStatus.PENDING) {
            throw new IllegalStateException("รายการนี้ถูกตรวจสอบไปแล้ว");
        }
        BigDecimal limit = policyRepo.current().getFrontDeskSlipLimit();
        if (approve && !manager && limit.signum() > 0 && p.getAmount().compareTo(limit) >= 0) {
            throw new AccessDeniedException("สลิปตั้งแต่ ฿" + limit.stripTrailingZeros().toPlainString() + " ขึ้นไปต้องให้ผู้จัดการอนุมัติ");
        }
        Reservation res = lockReservation(p.getReservationId());
        p.setVerifiedAt(Instant.now());
        p.setReceivedBy(auditLogService.currentUserId());
        if (note != null && !note.isBlank()) {
            p.setNote((p.getNote() == null ? "" : p.getNote() + " | ") + note);
        }

        if (approve) {
            p.setStatus(Enums.PaymentStatus.COMPLETED);
            p = paymentRepo.save(p);
            res.setPaidAmount(res.getPaidAmount().add(p.getAmount()));
            boolean confirmed = confirmOncePaid(res);
            reservationRepo.save(res);
            auditLogService.log("VERIFY_PAYMENT", "PAYMENT", p.getPaymentReference(),
                    "อนุมัติสลิป ฿" + p.getAmount() + " สำหรับ " + res.getConfirmationCode());
            notificationService.notifyPaymentReceived(res, p);
            if (confirmed) notificationService.notifyBookingConfirmed(res);
            // The money has arrived, so record it even when it is no longer owed, and queue the excess for return.
            BigDecimal excess = res.isClosed() ? p.getAmount()
                    : refundService.refundable(res).min(res.getPaidAmount().subtract(refundService.pending(res))
                            .subtract(res.getTotalAmount()));
            if (excess.signum() > 0) {
                refundService.request(res, excess, res.isClosed()
                        ? "ได้รับเงินหลังการจองถูกยกเลิก" : "ชำระเกินยอดที่ต้องจ่าย", null);
            }
        } else {
            p.setStatus(Enums.PaymentStatus.FAILED);
            p = paymentRepo.save(p);
            auditLogService.log("REJECT_PAYMENT", "PAYMENT", p.getPaymentReference(),
                    "ปฏิเสธสลิปสำหรับ " + res.getConfirmationCode());
            // Leave the guest time to send a readable slip before the room is released.
            Instant retryUntil = clock.instant().plus(SLIP_RETRY);
            if (res.getDepositDueAt() != null && res.getDepositDueAt().isBefore(retryUntil)) {
                res.setDepositDueAt(retryUntil);
            }
            res.touch();
            reservationRepo.save(res);
        }
        return p;
    }

    /** Checks that this booking can take the payment, and returns the amount in satang precision. */
    private static BigDecimal payableAmount(Reservation res, BigDecimal amount) {
        if (amount == null || amount.setScale(2, RoundingMode.HALF_UP).signum() <= 0) {
            throw new IllegalArgumentException("จำนวนเงินต้องมากกว่า 0");
        }
        if (res.isClosed()) {
            throw new IllegalStateException("การจองนี้ถูกยกเลิกแล้ว รับชำระไม่ได้");
        }
        BigDecimal rounded = amount.setScale(2, RoundingMode.HALF_UP);
        if (rounded.compareTo(res.getBalanceDue()) > 0) {
            throw new IllegalStateException("จำนวนเงิน ฿" + rounded + " เกินยอดค้างชำระ ฿" + res.getBalanceDue());
        }
        return rounded;
    }

    static boolean confirmOncePaid(Reservation res) {
        if (res.getStatus() != Enums.ReservationStatus.PENDING || res.getDepositDue().signum() > 0) return false;
        res.setStatus(Enums.ReservationStatus.CONFIRMED);
        return true;
    }

    void recalculateTotals(Reservation res) {
        List<ReservationCharge> charges = chargeRepo.findByReservationIdOrderByChargedAtDesc(res.getId());
        BigDecimal extraSum = charges.stream()
                .map(ReservationCharge::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        res.setExtraCharges(extraSum);
        BigDecimal taxable = res.getRoomSubtotal().add(extraSum).subtract(res.getDiscountAmount()).max(BigDecimal.ZERO);
        res.setTotalAmount(totalWithTax(taxable));
        res.setTaxAmount(res.getTotalAmount().subtract(taxable));
        reservationRepo.save(res);
    }

    BigDecimal totalWithTax(BigDecimal amount) {
        BigDecimal taxable = amount.max(BigDecimal.ZERO);
        return taxable.add(taxable.multiply(taxRate).setScale(2, RoundingMode.HALF_UP));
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
