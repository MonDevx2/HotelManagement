package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.Payment;
import com.bfhotel.hotel.domain.Refund;
import com.bfhotel.hotel.domain.Reservation;
import com.bfhotel.hotel.domain.ReservationCharge;
import com.bfhotel.hotel.repository.MaintenanceTicketRepository;
import com.bfhotel.hotel.repository.PaymentRepository;
import com.bfhotel.hotel.repository.RefundRepository;
import com.bfhotel.hotel.repository.ReservationChargeRepository;
import com.bfhotel.hotel.repository.ReservationRepository;
import com.bfhotel.hotel.repository.RoomRepository;
import com.bfhotel.hotel.service.AuditLogService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;

@RestController
@RequestMapping("/api/v1/reports")
@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
public class ReportController {
    private final ReservationRepository reservationRepo;
    private final PaymentRepository paymentRepo;
    private final RoomRepository roomRepo;
    private final MaintenanceTicketRepository maintenanceRepo;
    private final ReservationChargeRepository chargeRepo;
    private final RefundRepository refundRepo;
    private final AuditLogService auditLogService;
    private final Clock clock;

    public ReportController(ReservationRepository reservationRepo,
                            PaymentRepository paymentRepo,
                            RoomRepository roomRepo,
                            MaintenanceTicketRepository maintenanceRepo,
                            ReservationChargeRepository chargeRepo,
                            RefundRepository refundRepo,
                            AuditLogService auditLogService,
                            Clock clock) {
        this.reservationRepo = reservationRepo;
        this.paymentRepo = paymentRepo;
        this.roomRepo = roomRepo;
        this.maintenanceRepo = maintenanceRepo;
        this.chargeRepo = chargeRepo;
        this.refundRepo = refundRepo;
        this.auditLogService = auditLogService;
        this.clock = clock;
    }

    @GetMapping("/overview")
    public Map<String, Object> overview(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate end = to != null ? to : LocalDate.now(clock).plusDays(7);
        LocalDate start = from != null ? from : LocalDate.now(clock).minusDays(30);
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("วันที่สิ้นสุดต้องไม่น้อยกว่าวันที่เริ่มต้น");
        }
        long periodDays = Math.max(1, ChronoUnit.DAYS.between(start, end) + 1);
        long totalRooms = Math.max(1, roomRepo.countByActiveTrue());

        List<Reservation> activeBookings = reservationRepo.findAll().stream()
                .filter(r -> !r.isClosed()
                        && !r.getCheckInDate().isAfter(end)
                        && nightsWithin(r, start, end) > 0)
                .toList();

        BigDecimal roomRevenue = BigDecimal.ZERO;
        BigDecimal extraRevenue = BigDecimal.ZERO;
        long totalRoomNights = 0;
        Map<String, BigDecimal> byRoomType = new LinkedHashMap<>();

        for (Reservation r : activeBookings) {
            // Only the nights inside the period count, so a long stay is split between the months it covers.
            long nights = nightsWithin(r, start, end);
            BigDecimal netRoom = r.getRoomSubtotal().subtract(r.getDiscountAmount()).max(BigDecimal.ZERO)
                    .multiply(BigDecimal.valueOf(nights))
                    .divide(BigDecimal.valueOf(Math.max(1, r.getNights())), 2, RoundingMode.HALF_UP);
            roomRevenue = roomRevenue.add(netRoom);
            totalRoomNights += nights;
            byRoomType.merge(r.getRoomType().getName(), netRoom, BigDecimal::add);
        }

        ZoneId zone = clock.getZone();
        for (ReservationCharge c : chargeRepo.findAll()) {
            if (isWithin(c.getChargedAt().atZone(zone).toLocalDate(), start, end)) {
                extraRevenue = extraRevenue.add(c.getAmount());
            }
        }

        List<Payment> completedPayments = paymentRepo.findAll().stream()
                .filter(p -> p.getStatus() == Enums.PaymentStatus.COMPLETED
                        && isWithin(p.getPaidAt().atZone(zone).toLocalDate(), start, end))
                .toList();
        Map<String, BigDecimal> byPaymentMethod = new LinkedHashMap<>();
        BigDecimal collectedRevenue = BigDecimal.ZERO;
        for (Payment p : completedPayments) {
            collectedRevenue = collectedRevenue.add(p.getAmount());
            byPaymentMethod.merge(p.getMethod().name(), p.getAmount(), BigDecimal::add);
        }

        BigDecimal refundedAmount = BigDecimal.ZERO;
        for (Refund f : refundRepo.findByStatus(Enums.RefundStatus.COMPLETED)) {
            if (isWithin(f.getDecidedAt().atZone(zone).toLocalDate(), start, end)) {
                refundedAmount = refundedAmount.add(f.getAmount());
            }
        }

        // What the hotel keeps from bookings closed in the period, without refunds still to be sent.
        BigDecimal cancellationFees = BigDecimal.ZERO;
        for (Reservation r : reservationRepo.findAll()) {
            if (r.isClosed() && r.getClosedAt() != null && r.getPaidAmount().signum() > 0
                    && isWithin(r.getClosedAt().atZone(zone).toLocalDate(), start, end)) {
                cancellationFees = cancellationFees.add(r.getPaidAmount().subtract(refundRepo.sumPending(r.getId())));
            }
        }

        BigDecimal totalRevenue = roomRevenue.add(extraRevenue).add(cancellationFees);
        BigDecimal adr = totalRoomNights == 0 ? BigDecimal.ZERO
                : roomRevenue.divide(BigDecimal.valueOf(totalRoomNights), 2, RoundingMode.HALF_UP);
        long availableRoomNights = totalRooms * periodDays;
        BigDecimal revPar = availableRoomNights == 0 ? BigDecimal.ZERO
                : roomRevenue.divide(BigDecimal.valueOf(availableRoomNights), 2, RoundingMode.HALF_UP);
        double occupancyRate = BigDecimal.valueOf(totalRoomNights * 100.0 / availableRoomNights)
                .setScale(1, RoundingMode.HALF_UP).doubleValue();

        // Daily check-in revenue snapshot (last 7 days or within range)
        List<Map<String, Object>> daily = new ArrayList<>();
        LocalDate dStart = start.isBefore(end.minusDays(13)) ? end.minusDays(13) : start;
        for (LocalDate d = dStart; !d.isAfter(end); d = d.plusDays(1)) {
            final LocalDate day = d;
            long staying = activeBookings.stream()
                    .filter(r -> !r.getCheckInDate().isAfter(day) && r.getCheckOutDate().isAfter(day))
                    .count();
            BigDecimal dayRev = activeBookings.stream()
                    .filter(r -> !r.getCheckInDate().isAfter(day) && r.getCheckOutDate().isAfter(day))
                    .map(Reservation::getNightlyRate)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            daily.add(Map.of("date", day.toString(), "occupiedRooms", staying, "estimatedRoomRevenue", dayRev));
        }

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("from", start.toString());
        m.put("to", end.toString());
        m.put("totalBookings", activeBookings.size());
        m.put("totalRoomNights", totalRoomNights);
        m.put("roomRevenue", roomRevenue);
        m.put("extraRevenue", extraRevenue);
        m.put("totalRevenue", totalRevenue);
        m.put("cancellationFees", cancellationFees);
        m.put("collectedRevenue", collectedRevenue);
        m.put("refundedAmount", refundedAmount);
        m.put("netCollected", collectedRevenue.subtract(refundedAmount));
        m.put("adr", adr);
        m.put("revPar", revPar);
        m.put("occupancyRate", Math.min(100.0, occupancyRate));
        m.put("byPaymentMethod", byPaymentMethod);
        m.put("byRoomType", byRoomType);
        m.put("dailyBreakdown", daily);
        return m;
    }

    public record ShiftPayment(String paymentReference, String confirmationCode, BigDecimal amount,
                               Enums.PaymentMethod method, Instant receivedAt) {}
    public record ShiftReport(LocalDate date, BigDecimal totalCollected,
                              Map<Enums.PaymentMethod, BigDecimal> byMethod, List<ShiftPayment> payments) {}

    /** Payments the signed-in person received, or slips they approved, on one day. */
    @GetMapping("/my-shift")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public ShiftReport myShift(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        LocalDate day = date != null ? date : LocalDate.now(clock);
        ZoneId zone = clock.getZone();
        Map<Enums.PaymentMethod, BigDecimal> byMethod = new EnumMap<>(Enums.PaymentMethod.class);
        BigDecimal total = BigDecimal.ZERO;
        List<ShiftPayment> payments = new ArrayList<>();
        for (Payment p : paymentRepo.findShift(auditLogService.currentUserId(),
                day.atStartOfDay(zone).toInstant(), day.plusDays(1).atStartOfDay(zone).toInstant())) {
            total = total.add(p.getAmount());
            byMethod.merge(p.getMethod(), p.getAmount(), BigDecimal::add);
            payments.add(new ShiftPayment(p.getPaymentReference(),
                    reservationRepo.findById(p.getReservationId()).map(Reservation::getConfirmationCode).orElse("-"),
                    p.getAmount(), p.getMethod(), p.getVerifiedAt()));
        }
        return new ShiftReport(day, total, byMethod, payments);
    }

    @GetMapping("/night-audit")
    public Map<String, Object> nightAudit(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        LocalDate target = date != null ? date : LocalDate.now(clock);
        ZoneId zone = clock.getZone();

        List<Reservation> allRes = reservationRepo.findAll();
        long arrivals = allRes.stream().filter(r -> r.getCheckInDate().equals(target)
                && !r.isClosed()).count();
        long departures = allRes.stream().filter(r -> r.getCheckOutDate().equals(target)
                && !r.isClosed()).count();
        long inHouse = allRes.stream().filter(r -> r.getStatus() == Enums.ReservationStatus.CHECKED_IN).count();
        long noShowCandidates = allRes.stream().filter(r -> r.getCheckInDate().equals(target)
                && (r.getStatus() == Enums.ReservationStatus.PENDING || r.getStatus() == Enums.ReservationStatus.CONFIRMED)).count();

        List<Payment> allPayments = paymentRepo.findAll();
        Map<String, BigDecimal> dayPaymentsByMethod = new LinkedHashMap<>();
        BigDecimal dayTotalCollected = BigDecimal.ZERO;
        for (Payment p : allPayments) {
            if (p.getStatus() == Enums.PaymentStatus.COMPLETED
                    && p.getPaidAt().atZone(zone).toLocalDate().equals(target)) {
                dayTotalCollected = dayTotalCollected.add(p.getAmount());
                dayPaymentsByMethod.merge(p.getMethod().name(), p.getAmount(), BigDecimal::add);
            }
        }
        BigDecimal dayRefunded = refundRepo.findByStatus(Enums.RefundStatus.COMPLETED).stream()
                .filter(f -> f.getDecidedAt().atZone(zone).toLocalDate().equals(target))
                .map(Refund::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long pendingRefunds = refundRepo.findByStatus(Enums.RefundStatus.PENDING).size();
        long pendingSlips = allPayments.stream().filter(p -> p.getStatus() == Enums.PaymentStatus.PENDING).count();
        long openTickets = maintenanceRepo.countByStatusIn(
                List.of(Enums.MaintenanceStatus.OPEN, Enums.MaintenanceStatus.IN_PROGRESS));
        long dirtyRooms = roomRepo.countByActiveTrueAndHousekeepingStatus(Enums.HousekeepingStatus.DIRTY);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("auditDate", target.toString());
        m.put("arrivals", arrivals);
        m.put("departures", departures);
        m.put("inHouse", inHouse);
        m.put("noShowCandidates", noShowCandidates);
        m.put("dayTotalCollected", dayTotalCollected);
        m.put("dayPaymentsByMethod", dayPaymentsByMethod);
        m.put("dayRefunded", dayRefunded);
        m.put("dayNetCollected", dayTotalCollected.subtract(dayRefunded));
        m.put("pendingRefunds", pendingRefunds);
        m.put("pendingSlips", pendingSlips);
        m.put("openMaintenanceTickets", openTickets);
        m.put("dirtyRooms", dirtyRooms);
        return m;
    }

    @GetMapping("/export/csv")
    public ResponseEntity<byte[]> exportCsv(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate end = to != null ? to : LocalDate.now(clock).plusDays(30);
        LocalDate start = from != null ? from : LocalDate.now(clock).minusDays(30);

        List<Reservation> rows = reservationRepo.findAllByOrderByCreatedAtDesc().stream()
                .filter(r -> !r.getCheckInDate().isAfter(end) && !r.getCheckOutDate().isBefore(start))
                .toList();

        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF'); // UTF-8 BOM so Microsoft Excel opens Thai cleanly
        sb.append("รหัสการจอง,ผู้เข้าพัก,เบอร์โทร,ประเภทห้อง,ห้อง,เช็คอิน,เช็คเอาท์,คืน,ค่าห้อง,ส่วนลด,โปรโมชัน,ค่าใช้จ่ายเสริม,VAT 7%,ยอดสุทธิ,ชำระแล้ว,สถานะ,ช่องทาง\n");
        for (Reservation r : rows) {
            sb.append(csv(r.getConfirmationCode())).append(',')
              .append(csv(r.getGuest().getFirstName() + " " + r.getGuest().getLastName())).append(',')
              .append(csv(r.getGuest().getPhone())).append(',')
              .append(csv(r.getRoomType().getName())).append(',')
              .append(csv(r.getRoom() != null ? r.getRoom().getRoomNumber() : "-")).append(',')
              .append(csv(r.getCheckInDate().toString())).append(',')
              .append(csv(r.getCheckOutDate().toString())).append(',')
              .append(r.getNights()).append(',')
              .append(r.getRoomSubtotal()).append(',')
              .append(r.getDiscountAmount()).append(',')
              .append(csv(r.getPromoCode() != null ? r.getPromoCode() : "")).append(',')
              .append(r.getExtraCharges()).append(',')
              .append(r.getTaxAmount()).append(',')
              .append(r.getTotalAmount()).append(',')
              .append(r.getPaidAmount()).append(',')
              .append(csv(r.getStatus().name())).append(',')
              .append(csv(r.getSource().name())).append('\n');
        }

        byte[] bytes = sb.toString().getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"bfhotel-report-" + start + "-to-" + end + ".csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(bytes);
    }

    private static long nightsWithin(Reservation r, LocalDate start, LocalDate end) {
        LocalDate first = r.getCheckInDate().isBefore(start) ? start : r.getCheckInDate();
        LocalDate last = r.getCheckOutDate().isAfter(end) ? end.plusDays(1) : r.getCheckOutDate();
        return Math.max(0, ChronoUnit.DAYS.between(first, last));
    }

    private static boolean isWithin(LocalDate date, LocalDate start, LocalDate end) {
        return !date.isBefore(start) && !date.isAfter(end);
    }

    private String csv(String s) {
        if (s == null) return "";
        // Guests type some of these values. A leading quote stops Excel from running them as formulas.
        if (s.length() > 1 && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) s = "'" + s;
        String escaped = s.replace("\"", "\"\"");
        return "\"" + escaped + "\"";
    }
}
