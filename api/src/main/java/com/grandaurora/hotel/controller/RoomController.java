package com.grandaurora.hotel.controller;

import com.grandaurora.hotel.domain.Enums;
import com.grandaurora.hotel.domain.HousekeepingLog;
import com.grandaurora.hotel.domain.Room;
import com.grandaurora.hotel.domain.RoomType;
import com.grandaurora.hotel.repository.HousekeepingLogRepository;
import com.grandaurora.hotel.repository.RoomRepository;
import com.grandaurora.hotel.repository.RoomTypeRepository;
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

    public RoomController(RoomRepository roomRepo, RoomTypeRepository roomTypeRepo, HousekeepingLogRepository hkLogRepo) {
        this.roomRepo = roomRepo;
        this.roomTypeRepo = roomTypeRepo;
        this.hkLogRepo = hkLogRepo;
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
        r.setRoomNumber(req.roomNumber());
        r.setFloor(req.floor());
        r.setRoomType(rt);
        r.setNotes(req.notes());
        return roomRepo.save(r);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
    public Room updateStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest req) {
        Room r = roomRepo.findById(id).orElseThrow(() -> new NoSuchElementException("ไม่พบห้องพัก"));
        r.setStatus(req.status());
        if (req.notes() != null) r.setNotes(req.notes());
        return roomRepo.save(r);
    }

    @PatchMapping("/{id}/housekeeping")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST','HOUSEKEEPING')")
    public Room updateHousekeeping(@PathVariable Long id, @Valid @RequestBody HousekeepingRequest req) {
        Room r = roomRepo.findById(id).orElseThrow(() -> new NoSuchElementException("ไม่พบห้องพัก"));
        String prev = r.getHousekeepingStatus().name();
        r.setHousekeepingStatus(req.housekeepingStatus());
        roomRepo.save(r);
        hkLogRepo.save(new HousekeepingLog(r.getId(), null, prev, req.housekeepingStatus().name(), req.note()));
        return r;
    }
}
