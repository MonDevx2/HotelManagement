package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.StayGuest;
import com.bfhotel.hotel.service.StayGuestService;
import com.bfhotel.hotel.service.StayGuestService.GuestInput;
import com.bfhotel.hotel.service.Tm30Service;
import com.bfhotel.hotel.util.Nationalities;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

/** The people who sleep in the rooms, and the notice about the foreigners among them. */
@RestController
@RequestMapping("/api/v1")
public class StayGuestController {
    private static final String FRONT_DESK = "hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')";

    private final StayGuestService stayGuestService;
    private final Tm30Service tm30Service;

    public StayGuestController(StayGuestService stayGuestService, Tm30Service tm30Service) {
        this.stayGuestService = stayGuestService;
        this.tm30Service = tm30Service;
    }

    public record OnlineCheckInRequest(
            @NotBlank @Size(max = 24) String code,
            @Size(max = 32) String phone,
            @Pattern(regexp = "([01]\\d|2[0-3]):[0-5]\\d", message = "เวลาไม่ถูกต้อง") String arrivalTime,
            @NotEmpty(message = "กรุณากรอกผู้เข้าพักอย่างน้อย 1 คน") @Size(max = 20) List<@Valid @NotNull GuestInput> guests
    ) {}
    public record GuestsRequest(@NotNull @Size(max = 20) List<@Valid @NotNull GuestInput> guests) {}
    public record ReportedRequest(@NotNull LocalDate date, @NotNull List<@NotNull Long> guestIds, boolean reported) {}

    @GetMapping("/nationalities")
    public ResponseEntity<List<Nationalities.Nationality>> nationalities() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic()).body(Nationalities.ALL);
    }

    @PostMapping("/reservations/online-check-in")
    public StayGuestService.OnlineCheckIn onlineCheckIn(@Valid @RequestBody OnlineCheckInRequest req) {
        return stayGuestService.submitOnline(req.code(), req.phone(), req.arrivalTime(), req.guests());
    }

    @GetMapping("/reservations/{id}/guests")
    @PreAuthorize(FRONT_DESK)
    public List<StayGuest> guests(@PathVariable Long id) {
        return stayGuestService.list(id);
    }

    @PutMapping("/reservations/{id}/guests")
    @PreAuthorize(FRONT_DESK)
    public List<StayGuest> saveGuests(@PathVariable Long id, @Valid @RequestBody GuestsRequest req) {
        return stayGuestService.saveByStaff(id, req.guests());
    }

    @GetMapping("/tm30")
    @PreAuthorize(FRONT_DESK)
    public Tm30Service.Report tm30(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return tm30Service.report(date);
    }

    /** The file comes as base64 in JSON, because the Front Desk app reads every answer as JSON. */
    @GetMapping("/tm30/file")
    @PreAuthorize(FRONT_DESK)
    public Tm30Service.File tm30File(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return tm30Service.file(date);
    }

    @PostMapping("/tm30/reported")
    @PreAuthorize(FRONT_DESK)
    public Tm30Service.Report tm30Reported(@Valid @RequestBody ReportedRequest req) {
        return tm30Service.mark(req.date(), req.guestIds(), req.reported());
    }
}
