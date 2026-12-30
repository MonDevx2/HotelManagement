package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.HousekeepingLog;
import com.bfhotel.hotel.domain.Room;
import com.bfhotel.hotel.domain.RoomType;
import com.bfhotel.hotel.repository.HousekeepingLogRepository;
import com.bfhotel.hotel.repository.RoomRepository;
import com.bfhotel.hotel.repository.RoomTypeRepository;
import com.bfhotel.hotel.service.AuditLogService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/v1/rooms")
public class RoomController {
    private final RoomRepository roomRepo;
    private final RoomTypeRepository roomTypeRepo;
    private final HousekeepingLogRepository hkLogRepo;
    private final AuditLogService auditLogService;

    public RoomController(RoomRepository roomRepo, RoomTypeRepository roomTypeRepo,
                          HousekeepingLogRepository hkLogRepo, AuditLogService auditLogService) {
        this.roomRepo = roomRepo;
        this.roomTypeRepo = roomTypeRepo;
        this.hkLogRepo = hkLogRepo;
        this.auditLogService = auditLogService;
    }

    public record CreateRoomRequest(@NotBlank String roomNumber, int floor, @NotNull Long roomTypeId, String notes) {}
    public record StatusRequest(@NotNull Enums.RoomStatus status, String notes) {}
    public record HousekeepingRequest(@NotNull Enums.HousekeepingStatus housekeepingStatus, String note) {}

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST','HOUSEKEEPING')")
    public List<Room> list() {
        return roomRepo.findByActiveTrueOrderByFloorAscRoomNumberAsc();
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public Room create(@Valid @RequestBody CreateRoomRequest req) {
        RoomType rt = roomTypeRepo.findById(req.roomTypeId())
                .orElseThrow(() -> new NoSuchElementException("ไม่พบประเภทห้องพัก"));
        Room r = new Room();
        r.setRoomNumber(req.roomNumber().trim());
        r.setFloor(req.floor());
        r.setRoomType(rt);
        r.setNotes(req.notes());
        r = roomRepo.save(r);
        auditLogService.log("CREATE_ROOM", "ROOM", r.getRoomNumber(), "เพิ่มห้อง " + r.getRoomNumber() + " (" + rt.getCode() + ")");
        return r;
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public Room update(@PathVariable Long id, @Valid @RequestBody CreateRoomRequest req) {
        Room r = roomRepo.findById(id).orElseThrow(() -> new NoSuchElementException("ไม่พบห้องพัก"));
        RoomType rt = roomTypeRepo.findById(req.roomTypeId())
                .orElseThrow(() -> new NoSuchElementException("ไม่พบประเภทห้องพัก"));
        r.setRoomNumber(req.roomNumber().trim());
        r.setFloor(req.floor());
        r.setRoomType(rt);
        r.setNotes(req.notes());
        r = roomRepo.save(r);
        auditLogService.log("UPDATE_ROOM", "ROOM", r.getRoomNumber(), "แก้ไขข้อมูลห้อง " + r.getRoomNumber() + " (" + rt.getCode() + ")");
        return r;
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public Room updateStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest req) {
        Room r = roomRepo.findById(id).orElseThrow(() -> new NoSuchElementException("ไม่พบห้องพัก"));
        String prev = r.getStatus().name();
        r.setStatus(req.status());
        if (req.notes() != null) r.setNotes(req.notes());
        r = roomRepo.save(r);
        auditLogService.log("ROOM_STATUS", "ROOM", r.getRoomNumber(), prev + " → " + req.status());
        return r;
    }

    @PatchMapping("/{id}/housekeeping")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST','HOUSEKEEPING')")
    public Room updateHousekeeping(@PathVariable Long id, @Valid @RequestBody HousekeepingRequest req) {
        Room r = roomRepo.findById(id).orElseThrow(() -> new NoSuchElementException("ไม่พบห้องพัก"));
        String prev = r.getHousekeepingStatus().name();
        r.setHousekeepingStatus(req.housekeepingStatus());
        roomRepo.save(r);
        hkLogRepo.save(new HousekeepingLog(r.getId(), auditLogService.currentUserId(), prev, req.housekeepingStatus().name(), req.note()));
        return r;
    }
}
