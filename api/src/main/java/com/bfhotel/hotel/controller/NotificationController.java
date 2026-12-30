package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.NotificationLog;
import com.bfhotel.hotel.domain.Reservation;
import com.bfhotel.hotel.repository.NotificationLogRepository;
import com.bfhotel.hotel.repository.ReservationRepository;
import com.bfhotel.hotel.service.NotificationService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/v1/notifications")
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
public class NotificationController {
    private final NotificationLogRepository notificationRepo;
    private final ReservationRepository reservationRepo;
    private final NotificationService notificationService;

    public NotificationController(NotificationLogRepository notificationRepo,
                                  ReservationRepository reservationRepo,
                                  NotificationService notificationService) {
        this.notificationRepo = notificationRepo;
        this.reservationRepo = reservationRepo;
        this.notificationService = notificationService;
    }

    @GetMapping
    public List<NotificationLog> list() {
        return notificationRepo.findTop100ByOrderByCreatedAtDesc();
    }

    @PostMapping("/reminder/{reservationId}")
    public NotificationLog sendReminder(@PathVariable Long reservationId) {
        Reservation res = reservationRepo.findById(reservationId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรายการจอง"));
        return notificationService.sendPreArrivalReminder(res);
    }
}
