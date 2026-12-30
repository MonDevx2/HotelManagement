package com.grandaurora.hotel.repository;

import com.grandaurora.hotel.domain.Guest;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface GuestRepository extends JpaRepository<Guest, Long> {
    Optional<Guest> findFirstByPhoneOrderByIdDesc(String phone);
    List<Guest> findByFirstNameContainingIgnoreCaseOrLastNameContainingIgnoreCaseOrPhoneContaining(
            String firstName, String lastName, String phone);
}
