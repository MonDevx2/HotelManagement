package com.bfhotel.hotel.repository;

import com.bfhotel.hotel.domain.Guest;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface GuestRepository extends JpaRepository<Guest, Long> {
    Optional<Guest> findFirstByPhoneAndFirstNameIgnoreCaseAndLastNameIgnoreCaseOrderByIdDesc(
            String phone, String firstName, String lastName);
    List<Guest> findByFirstNameContainingIgnoreCaseOrLastNameContainingIgnoreCaseOrPhoneContaining(
            String firstName, String lastName, String phone);
}
