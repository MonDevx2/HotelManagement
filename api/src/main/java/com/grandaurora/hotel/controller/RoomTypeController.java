package com.grandaurora.hotel.controller;

import com.grandaurora.hotel.domain.RoomType;
import com.grandaurora.hotel.repository.RoomTypeRepository;
import com.grandaurora.hotel.service.ReservationService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/v1")
public class RoomTypeController {
    private final RoomTypeRepository roomTypeRepo;
    private final ReservationService reservationService;

    public RoomTypeController(RoomTypeRepository roomTypeRepo, ReservationService reservationService) {
        this.roomTypeRepo = roomTypeRepo;
        this.reservationService = reservationService;
    }

    @GetMapping("/room-types")
    public List<RoomType> list() {
        return roomTypeRepo.findByActiveTrueOrderByBasePriceAsc();
    }

    @GetMapping("/room-types/{id}")
    public RoomType get(@PathVariable Long id) {
        return roomTypeRepo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบประเภทห้องพัก"));
    }

    @GetMapping("/availability")
    public List<Map<String, Object>> availability(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut,
            @RequestParam(defaultValue = "2") int guests) {
        return reservationService.checkAvailability(checkIn, checkOut, guests);
    }
}
