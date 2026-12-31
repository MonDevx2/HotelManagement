package com.bfhotel.hotel.controller;

import com.bfhotel.hotel.domain.Guest;
import com.bfhotel.hotel.repository.GuestRepository;
import com.bfhotel.hotel.security.IdNumberSerializer;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/v1/guests")
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','RECEPTIONIST')")
public class GuestController {
    private final GuestRepository guestRepo;

    public GuestController(GuestRepository guestRepo) {
        this.guestRepo = guestRepo;
    }

    @GetMapping
    public List<Guest> list(@RequestParam(required = false) String q) {
        if (q != null && !q.isBlank()) {
            return guestRepo.findByFirstNameContainingIgnoreCaseOrLastNameContainingIgnoreCaseOrPhoneContaining(q, q, q);
        }
        return guestRepo.findAll();
    }

    @PostMapping
    public Guest create(@Valid @RequestBody Guest guest) {
        guest.setId(null);
        return guestRepo.save(guest);
    }

    @PutMapping("/{id}")
    public Guest update(@PathVariable Long id, @RequestBody Guest req) {
        Guest g = guestRepo.findById(id).orElseThrow(() -> new NoSuchElementException("ไม่พบข้อมูลลูกค้า"));
        if (req.getFirstName() != null) g.setFirstName(req.getFirstName());
        if (req.getLastName() != null) g.setLastName(req.getLastName());
        if (req.getEmail() != null) g.setEmail(req.getEmail());
        if (req.getPhone() != null) g.setPhone(req.getPhone());
        // Staff who only see the masked number send it back unchanged; that must not overwrite the real one.
        boolean masked = g.getIdNumber() != null && IdNumberSerializer.mask(g.getIdNumber()).equals(req.getIdNumber());
        if (req.getIdNumber() != null && !masked) g.setIdNumber(req.getIdNumber());
        if (req.getNationality() != null) g.setNationality(req.getNationality());
        if (req.getVipLevel() != null) g.setVipLevel(req.getVipLevel());
        if (req.getNotes() != null) g.setNotes(req.getNotes());
        return guestRepo.save(g);
    }
}
