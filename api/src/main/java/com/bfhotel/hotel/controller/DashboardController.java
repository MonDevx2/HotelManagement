package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.Payment;
import com.bfhotel.hotel.domain.Refund;
import com.bfhotel.hotel.repository.MaintenanceTicketRepository;
import com.bfhotel.hotel.repository.PaymentRepository;
import com.bfhotel.hotel.repository.RefundRepository;
import com.bfhotel.hotel.repository.ReservationRepository;
import com.bfhotel.hotel.repository.RoomRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/dashboard")
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST','HOUSEKEEPING')")
public class DashboardController {
    private final RoomRepository roomRepo;
    private final ReservationRepository reservationRepo;
    private final PaymentRepository paymentRepo;
    private final MaintenanceTicketRepository maintenanceRepo;
    private final RefundRepository refundRepo;
    private final Clock clock;

    public DashboardController(RoomRepository roomRepo, ReservationRepository reservationRepo,
                               PaymentRepository paymentRepo, MaintenanceTicketRepository maintenanceRepo,
                               RefundRepository refundRepo,
                               Clock clock) {
        this.roomRepo = roomRepo;
        this.reservationRepo = reservationRepo;
        this.paymentRepo = paymentRepo;
        this.maintenanceRepo = maintenanceRepo;
        this.refundRepo = refundRepo;
        this.clock = clock;
    }

    @GetMapping("/summary")
    public Map<String, Object> summary(Authentication auth) {
        long totalRooms = roomRepo.countByActiveTrue();
        long available = roomRepo.countByActiveTrueAndStatus(Enums.RoomStatus.AVAILABLE);
        long occupied = roomRepo.countByActiveTrueAndStatus(Enums.RoomStatus.OCCUPIED);
        long reserved = roomRepo.countByActiveTrueAndStatus(Enums.RoomStatus.RESERVED);
        long outOfOrder = roomRepo.countByActiveTrueAndStatus(Enums.RoomStatus.OUT_OF_ORDER);
        long dirtyRooms = roomRepo.countByActiveTrueAndHousekeepingStatus(Enums.HousekeepingStatus.DIRTY);

        double occupancyRate = totalRooms == 0 ? 0.0
                : BigDecimal.valueOf((occupied + reserved) * 100.0 / totalRooms)
                        .setScale(1, RoundingMode.HALF_UP).doubleValue();

        LocalDate today = LocalDate.now(clock);
        long arrivalsToday = reservationRepo.countByCheckInDateAndStatusIn(today,
                List.of(Enums.ReservationStatus.PENDING, Enums.ReservationStatus.CONFIRMED));
        long departuresToday = reservationRepo.countByCheckOutDateAndStatusIn(today,
                List.of(Enums.ReservationStatus.CHECKED_IN));

        BigDecimal totalRevenue = paymentRepo.findAll().stream()
                .filter(p -> p.getStatus() == Enums.PaymentStatus.COMPLETED)
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .subtract(refundRepo.findByStatus(Enums.RefundStatus.COMPLETED).stream()
                        .map(Refund::getAmount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add));

        long openTickets = maintenanceRepo.countByStatusIn(
                List.of(Enums.MaintenanceStatus.OPEN, Enums.MaintenanceStatus.IN_PROGRESS));

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalRooms", totalRooms);
        m.put("availableRooms", available);
        m.put("occupiedRooms", occupied);
        m.put("reservedRooms", reserved);
        m.put("outOfOrderRooms", outOfOrder);
        m.put("dirtyRooms", dirtyRooms);
        m.put("occupancyRate", occupancyRate);
        m.put("arrivalsToday", arrivalsToday);
        m.put("departuresToday", departuresToday);
        boolean housekeeping = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_HOUSEKEEPING".equals(a.getAuthority()));
        if (!housekeeping) {
            m.put("totalRevenue", totalRevenue);
        }
        m.put("openMaintenanceTickets", openTickets);
        return m;
    }
}
