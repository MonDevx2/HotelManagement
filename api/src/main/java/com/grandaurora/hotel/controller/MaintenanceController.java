package com.grandaurora.hotel.controller;

import com.grandaurora.hotel.domain.Enums;
import com.grandaurora.hotel.domain.MaintenanceTicket;
import com.grandaurora.hotel.domain.Room;
import com.grandaurora.hotel.repository.MaintenanceTicketRepository;
import com.grandaurora.hotel.repository.RoomRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/v1/maintenance")
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST','HOUSEKEEPING')")
public class MaintenanceController {
    private final MaintenanceTicketRepository maintenanceRepo;
    private final RoomRepository roomRepo;

    public MaintenanceController(MaintenanceTicketRepository maintenanceRepo, RoomRepository roomRepo) {
        this.maintenanceRepo = maintenanceRepo;
        this.roomRepo = roomRepo;
    }

    public record CreateTicketRequest(@NotNull Long roomId, @NotBlank String title, String description,
                                      Enums.MaintenancePriority priority, String assignedTo) {}
    public record UpdateStatusRequest(@NotNull Enums.MaintenanceStatus status, String assignedTo) {}

    @GetMapping
    public List<MaintenanceTicket> list() {
        return maintenanceRepo.findAllByOrderByCreatedAtDesc();
    }

    @PostMapping
    public MaintenanceTicket create(@Valid @RequestBody CreateTicketRequest req) {
        Room room = roomRepo.findById(req.roomId())
                .orElseThrow(() -> new NoSuchElementException("ไม่พบห้องพัก"));
        MaintenanceTicket t = new MaintenanceTicket();
        t.setRoom(room);
        t.setTitle(req.title());
        t.setDescription(req.description());
        t.setPriority(req.priority() != null ? req.priority() : Enums.MaintenancePriority.MEDIUM);
        t.setStatus(Enums.MaintenanceStatus.OPEN);
        t.setAssignedTo(req.assignedTo());
        return maintenanceRepo.save(t);
    }

    @PatchMapping("/{id}/status")
    public MaintenanceTicket updateStatus(@PathVariable Long id, @Valid @RequestBody UpdateStatusRequest req) {
        MaintenanceTicket t = maintenanceRepo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบใบแจ้งซ่อม"));
        t.setStatus(req.status());
        if (req.assignedTo() != null) t.setAssignedTo(req.assignedTo());
        if (req.status() == Enums.MaintenanceStatus.RESOLVED) {
            t.setResolvedAt(Instant.now());
        }
        return maintenanceRepo.save(t);
    }
}
