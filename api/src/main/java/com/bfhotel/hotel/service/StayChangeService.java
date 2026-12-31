package com.bfhotel.hotel.service;

import com.bfhotel.hotel.domain.*;
import com.bfhotel.hotel.repository.PromotionRepository;
import com.bfhotel.hotel.repository.ReservationRepository;
import com.bfhotel.hotel.repository.RoomRepository;
import jakarta.persistence.EntityManager;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Stream;

/** Moves a booking to other dates or another room, before or during the stay. */
@Service
public class StayChangeService {
    private final ReservationRepository reservationRepo;
    private final RoomRepository roomRepo;
    private final PromotionRepository promotionRepo;
    private final ReservationService reservationService;
    private final PricingService pricingService;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;
    private final EntityManager entityManager;
    private final Clock clock;

    public StayChangeService(ReservationRepository reservationRepo, RoomRepository roomRepo,
                             PromotionRepository promotionRepo, ReservationService reservationService,
                             PricingService pricingService, AuditLogService auditLogService,
                             NotificationService notificationService, EntityManager entityManager, Clock clock) {
        this.reservationRepo = reservationRepo;
        this.roomRepo = roomRepo;
        this.promotionRepo = promotionRepo;
        this.reservationService = reservationService;
        this.pricingService = pricingService;
        this.auditLogService = auditLogService;
        this.notificationService = notificationService;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    /**
     * @param roomId    null keeps the current room, or takes another of its type when that room is not free
     * @param keepPrice moves to another room type without charging its price; managers only
     */
    public record Change(LocalDate checkIn, LocalDate checkOut, Long roomId, boolean keepPrice, String reason) {}

    public record Quote(LocalDate checkIn, LocalDate checkOut, int nights, String roomNumber, String roomTypeName,
                        BigDecimal oldTotal, BigDecimal newTotal, BigDecimal balanceDue, BigDecimal overpaid,
                        String droppedPromo) {}

    public record RoomOption(Long id, String roomNumber, int floor, String roomTypeName, boolean sameType, boolean ready) {}

    private record Plan(LocalDate checkIn, LocalDate checkOut, Room room, BigDecimal roomSubtotal,
                        BigDecimal discount, boolean dropPromo) {
        int nights() { return (int) ChronoUnit.DAYS.between(checkIn, checkOut); }
    }

    @Transactional(readOnly = true)
    public Quote quote(Long reservationId, Change change) {
        Reservation res = find(reservationId);
        Plan plan = plan(res, change);
        BigDecimal newTotal = total(res, plan);
        BigDecimal balance = newTotal.subtract(res.getPaidAmount());
        return new Quote(plan.checkIn(), plan.checkOut(), plan.nights(),
                plan.room().getRoomNumber(), plan.room().getRoomType().getName(),
                res.getTotalAmount(), newTotal, balance.max(BigDecimal.ZERO), balance.negate().max(BigDecimal.ZERO),
                plan.dropPromo() ? res.getPromoCode() : null);
    }

    /** Rooms this booking could use on these dates. */
    @Transactional(readOnly = true)
    public List<RoomOption> roomOptions(Long reservationId, LocalDate checkIn, LocalDate checkOut) {
        Reservation res = find(reservationId);
        checkDates(res, checkIn, checkOut);
        Set<Long> held = heldRooms(res, checkIn, checkOut);
        return roomRepo.findByActiveTrueOrderByFloorAscRoomNumberAsc().stream()
                .filter(r -> r.getStatus() != Enums.RoomStatus.OUT_OF_ORDER && !held.contains(r.getId()))
                .filter(r -> !isInHouse(res) || isCurrentRoom(res, r) || ReservationService.whyNotReady(r) == null)
                .filter(r -> fits(res, r.getRoomType()))
                .filter(r -> hasSpace(res, r.getRoomType(), checkIn, checkOut))
                .map(r -> new RoomOption(r.getId(), r.getRoomNumber(), r.getFloor(), r.getRoomType().getName(),
                        r.getRoomType().getId().equals(res.getRoomType().getId()), ReservationService.whyNotReady(r) == null))
                .toList();
    }

    @Transactional
    public Reservation change(Long reservationId, Change change, boolean manager) {
        Reservation res = reservationService.lockReservation(reservationId);
        lockRooms(res, change.roomId());
        Plan plan = plan(res, change);

        Room oldRoom = res.getRoom();
        Room newRoom = plan.room();
        boolean moves = oldRoom == null || !oldRoom.getId().equals(newRoom.getId());
        boolean otherType = !newRoom.getRoomType().getId().equals(res.getRoomType().getId());
        boolean otherDates = !plan.checkIn().equals(res.getCheckInDate()) || !plan.checkOut().equals(res.getCheckOutDate());
        if (!moves && !otherDates) {
            throw new IllegalArgumentException("ยังไม่ได้เปลี่ยนวันหรือห้อง");
        }
        if (change.keepPrice() && otherType && !manager) {
            throw new AccessDeniedException("ต้องให้ผู้จัดการอนุมัติการเปลี่ยนประเภทห้องโดยคงราคาเดิม");
        }
        String before = describe(res);
        LocalDate today = LocalDate.now(clock);

        if (isInHouse(res)) {
            if (moves) {
                if (oldRoom != null) {
                    oldRoom.setStatus(Enums.RoomStatus.AVAILABLE);
                    oldRoom.setHousekeepingStatus(Enums.HousekeepingStatus.DIRTY);
                    roomRepo.save(oldRoom);
                }
                newRoom.setStatus(Enums.RoomStatus.OCCUPIED);
                roomRepo.save(newRoom);
            }
        } else {
            if (oldRoom != null) reservationService.releaseReservedRoom(oldRoom, res.getId(), today);
            if (newRoom.getStatus() == Enums.RoomStatus.AVAILABLE && !plan.checkIn().isAfter(today)) {
                newRoom.setStatus(Enums.RoomStatus.RESERVED);
                roomRepo.save(newRoom);
            }
        }

        moveFreeCancellation(res, plan.checkIn(), today);
        BigDecimal oldTotal = res.getTotalAmount();
        res.setCheckInDate(plan.checkIn());
        res.setCheckOutDate(plan.checkOut());
        res.setNights(plan.nights());
        res.setRoom(newRoom);
        res.setRoomType(newRoom.getRoomType());
        res.setRoomSubtotal(plan.roomSubtotal());
        res.setNightlyRate(plan.roomSubtotal().divide(BigDecimal.valueOf(plan.nights()), 2, RoundingMode.HALF_UP));
        res.setDiscountAmount(plan.discount());
        if (plan.dropPromo()) {
            promotionRepo.findByCodeIgnoreCase(res.getPromoCode()).ifPresent(promo -> {
                promo.setUsedCount(Math.max(0, promo.getUsedCount() - 1));
                promotionRepo.save(promo);
            });
            res.setPromoCode(null);
        }
        reservationService.recalculateTotals(res);
        moveDeposit(res, oldTotal);
        boolean confirmed = ReservationService.confirmOncePaid(res);
        res = reservationRepo.save(res);

        auditLogService.log("CHANGE_STAY", "RESERVATION", res.getConfirmationCode(),
                before + " → " + describe(res) + (change.keepPrice() && otherType ? " (คงราคาเดิม)" : "")
                        + (change.reason() == null || change.reason().isBlank() ? "" : " เหตุผล: " + change.reason().trim()));
        if (otherDates) notificationService.notifyStayChanged(res);
        if (confirmed) notificationService.notifyBookingConfirmed(res);
        return res;
    }

    private Reservation find(Long reservationId) {
        return reservationRepo.findById(reservationId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรายการจอง"));
    }

    /** Takes the same locks as booking and check-in, in id order so two changes cannot block each other. */
    private void lockRooms(Reservation res, Long roomId) {
        Room target = roomId == null ? null
                : roomRepo.findById(roomId).orElseThrow(() -> new NoSuchElementException("ไม่พบห้องพัก"));
        Stream.of(res.getRoomType(), res.getRoom() == null ? null : res.getRoom().getRoomType(),
                        target == null ? null : target.getRoomType())
                .filter(Objects::nonNull).map(RoomType::getId).distinct().sorted()
                .forEach(reservationService::lockRoomsOfType);
        roomRepo.findByRoomTypeIdAndActiveTrueOrderByRoomNumberAsc(res.getRoomType().getId()).forEach(entityManager::refresh);
        Stream.of(res.getRoom(), target).filter(Objects::nonNull).forEach(entityManager::refresh);
    }

    private Plan plan(Reservation res, Change change) {
        LocalDate checkIn = change.checkIn();
        LocalDate checkOut = change.checkOut();
        checkDates(res, checkIn, checkOut);
        Room room = pickRoom(res, change.roomId(), checkIn, checkOut);
        RoomType type = room.getRoomType();
        if (!fits(res, type)) {
            throw new IllegalStateException("ห้องประเภท " + type.getName() + " รับจำนวนผู้เข้าพักของการจองนี้ไม่ได้");
        }
        if (!hasSpace(res, type, checkIn, checkOut)) {
            throw new IllegalStateException("ห้องประเภท " + type.getName() + " เต็มแล้วในช่วงวันที่เลือก");
        }

        BigDecimal subtotal = newSubtotal(res, change, type);
        BigDecimal discount = BigDecimal.ZERO;
        boolean dropPromo = false;
        if (res.getDiscountAmount().signum() > 0) {
            Promotion promo = res.getPromoCode() == null ? null
                    : promotionRepo.findByCodeIgnoreCase(res.getPromoCode()).orElse(null);
            long nights = ChronoUnit.DAYS.between(checkIn, checkOut);
            dropPromo = promo != null && nights < res.getNights() && nights < promo.getMinNights();
            if (!dropPromo) {
                discount = promo != null && promo.getDiscountType() == Enums.DiscountType.PERCENT
                        ? share(res.getDiscountAmount(), subtotal, res.getRoomSubtotal())
                        : res.getDiscountAmount();
                discount = discount.min(subtotal);
            }
        }
        return new Plan(checkIn, checkOut, room, subtotal, discount, dropPromo);
    }

    private void checkDates(Reservation res, LocalDate checkIn, LocalDate checkOut) {
        boolean inHouse = isInHouse(res);
        if (!inHouse && res.getStatus() != Enums.ReservationStatus.PENDING
                && res.getStatus() != Enums.ReservationStatus.CONFIRMED) {
            throw new IllegalStateException("เปลี่ยนได้เฉพาะการจองที่ยังไม่เช็คเอาท์และไม่ถูกยกเลิก");
        }
        LocalDate today = LocalDate.now(clock);
        if (!checkOut.isAfter(checkIn)) {
            throw new IllegalArgumentException("วันที่เช็คเอาท์ต้องมากกว่าวันที่เช็คอิน");
        }
        if (checkOut.isBefore(today)) {
            throw new IllegalArgumentException("วันที่เช็คเอาท์ผ่านไปแล้ว");
        }
        if (!checkIn.equals(res.getCheckInDate())) {
            if (inHouse) throw new IllegalStateException("แขกเช็คอินแล้ว เปลี่ยนวันเช็คอินไม่ได้");
            if (checkIn.isBefore(today)) throw new IllegalArgumentException("วันที่เช็คอินผ่านไปแล้ว");
        }
        if (checkIn.isAfter(today.plusDays(ReservationService.MAX_ADVANCE_DAYS))) {
            throw new IllegalArgumentException("จองล่วงหน้าได้ไม่เกิน " + ReservationService.MAX_ADVANCE_DAYS + " วัน");
        }
        if (ChronoUnit.DAYS.between(checkIn, checkOut) > PricingService.MAX_NIGHTS) {
            throw new IllegalArgumentException("พักได้ครั้งละไม่เกิน " + PricingService.MAX_NIGHTS + " คืน");
        }
    }

    private Room pickRoom(Reservation res, Long roomId, LocalDate checkIn, LocalDate checkOut) {
        Set<Long> held = heldRooms(res, checkIn, checkOut);
        Room current = res.getRoom();
        if (roomId != null && (current == null || !roomId.equals(current.getId()))) {
            Room room = roomRepo.findById(roomId).orElseThrow(() -> new NoSuchElementException("ไม่พบห้องพัก"));
            String problem = isInHouse(res) ? ReservationService.whyNotReady(room)
                    : !room.isActive() || room.getStatus() == Enums.RoomStatus.OUT_OF_ORDER ? "ปิดใช้งานอยู่" : null;
            if (problem == null && held.contains(roomId)) problem = "มีการจองอื่นในช่วงวันเดียวกัน";
            if (problem != null) throw new IllegalStateException("ห้อง " + room.getRoomNumber() + " " + problem);
            return room;
        }
        if (current != null && !held.contains(current.getId())
                && (isInHouse(res) || current.getStatus() != Enums.RoomStatus.OUT_OF_ORDER)) {
            return current;
        }
        if (isInHouse(res) || roomId != null) {
            throw new IllegalStateException("ห้อง " + (current == null ? "-" : current.getRoomNumber())
                    + " มีการจองอื่นต่อในช่วงวันที่เลือก กรุณาเลือกห้องอื่น");
        }
        return roomRepo.findByRoomTypeIdAndActiveTrueOrderByRoomNumberAsc(res.getRoomType().getId()).stream()
                .filter(r -> r.getStatus() != Enums.RoomStatus.OUT_OF_ORDER && !held.contains(r.getId()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "ห้องประเภท " + res.getRoomType().getName() + " เต็มแล้วในช่วงวันที่เลือก"));
    }

    private Set<Long> heldRooms(Reservation res, LocalDate checkIn, LocalDate checkOut) {
        Set<Long> held = new HashSet<>();
        for (Reservation other : othersBetween(res, checkIn, checkOut)) {
            if (other.getRoom() != null) held.add(other.getRoom().getId());
        }
        return held;
    }

    /** Other bookings on the nights that are still to come. */
    private List<Reservation> othersBetween(Reservation res, LocalDate checkIn, LocalDate checkOut) {
        LocalDate today = LocalDate.now(clock);
        LocalDate from = checkIn.isBefore(today) ? today : checkIn;
        // A guest who leaves today still holds the room for now
        LocalDate to = checkOut.isAfter(from) ? checkOut : from.plusDays(1);
        return reservationRepo.findOverlappingActive(from, to).stream()
                .filter(o -> !o.getId().equals(res.getId())).toList();
    }

    private boolean hasSpace(Reservation res, RoomType type, LocalDate checkIn, LocalDate checkOut) {
        // Leaving earlier, or moving within the same type and dates, needs no extra room
        if (type.getId().equals(res.getRoomType().getId())
                && !checkIn.isBefore(res.getCheckInDate()) && !checkOut.isAfter(res.getCheckOutDate())) {
            return true;
        }
        long sellable = roomRepo.findByRoomTypeIdAndActiveTrueOrderByRoomNumberAsc(type.getId()).stream()
                .filter(r -> r.getStatus() != Enums.RoomStatus.OUT_OF_ORDER).count();
        long booked = othersBetween(res, checkIn, checkOut).stream()
                .filter(o -> o.getRoomType().getId().equals(type.getId())).count();
        return booked < sellable;
    }

    /**
     * Nights that stay the same keep the price they were booked at. Added nights, and nights in a room of
     * another type, cost today's price.
     */
    private BigDecimal newSubtotal(Reservation res, Change change, RoomType type) {
        RoomType oldType = res.getRoomType();
        boolean reprice = !type.getId().equals(oldType.getId()) && !change.keepPrice();
        LocalDate today = LocalDate.now(clock);
        Map<LocalDate, BigDecimal> oldNights = pricingService.nightPrices(oldType, res.getCheckInDate(), res.getCheckOutDate());
        Map<LocalDate, BigDecimal> newNights = pricingService.nightPrices(
                change.keepPrice() ? oldType : type, change.checkIn(), change.checkOut());

        BigDecimal kept = BigDecimal.ZERO;
        BigDecimal added = BigDecimal.ZERO;
        for (var night : newNights.entrySet()) {
            boolean alreadySpent = isInHouse(res) && night.getKey().isBefore(today);
            BigDecimal old = oldNights.get(night.getKey());
            if (old != null && (!reprice || alreadySpent)) {
                kept = kept.add(old);
            } else {
                added = added.add(night.getValue());
            }
        }
        BigDecimal oldValue = oldNights.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return share(res.getRoomSubtotal(), kept, oldValue).add(added);
    }

    private static BigDecimal share(BigDecimal amount, BigDecimal part, BigDecimal whole) {
        return whole.signum() == 0 ? BigDecimal.ZERO.setScale(2)
                : amount.multiply(part).divide(whole, 2, RoundingMode.HALF_UP);
    }

    private BigDecimal total(Reservation res, Plan plan) {
        return reservationService.totalWithTax(plan.roomSubtotal().add(res.getExtraCharges()).subtract(plan.discount()));
    }

    /** Later dates move the free cancellation day too, unless it has passed: a change must not undo the fee. */
    private static void moveFreeCancellation(Reservation res, LocalDate newCheckIn, LocalDate today) {
        LocalDate until = res.getFreeCancelUntil();
        if (until == null) return;
        LocalDate moved = newCheckIn.minusDays(ChronoUnit.DAYS.between(until, res.getCheckInDate()));
        if (moved.isBefore(until) || !today.isAfter(until)) res.setFreeCancelUntil(moved);
    }

    private void moveDeposit(Reservation res, BigDecimal oldTotal) {
        if (res.getStatus() != Enums.ReservationStatus.PENDING || res.getDepositAmount().signum() == 0) return;
        res.setDepositAmount(res.getDepositAmount().multiply(res.getTotalAmount())
                .divide(oldTotal, 0, RoundingMode.UP).min(res.getTotalAmount()));
        Instant endOfArrivalDay = res.getCheckInDate().plusDays(1).atStartOfDay(clock.getZone()).toInstant();
        if (res.getDepositDueAt() != null && res.getDepositDueAt().isAfter(endOfArrivalDay)) {
            res.setDepositDueAt(endOfArrivalDay);
        }
    }

    private static boolean isInHouse(Reservation res) {
        return res.getStatus() == Enums.ReservationStatus.CHECKED_IN;
    }

    private static boolean isCurrentRoom(Reservation res, Room room) {
        return res.getRoom() != null && res.getRoom().getId().equals(room.getId());
    }

    private static boolean fits(Reservation res, RoomType type) {
        return res.getAdults() <= type.getMaxAdults()
                && res.getAdults() + res.getChildren() <= type.getMaxAdults() + type.getMaxChildren();
    }

    private static String describe(Reservation res) {
        return res.getCheckInDate() + " ถึง " + res.getCheckOutDate() + " ห้อง "
                + (res.getRoom() == null ? "-" : res.getRoom().getRoomNumber()) + " ฿" + res.getTotalAmount();
    }
}
