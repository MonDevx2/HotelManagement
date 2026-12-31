package com.bfhotel.hotel.repository;

import com.bfhotel.hotel.domain.BookingPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingPolicyRepository extends JpaRepository<BookingPolicy, Integer> {
    default BookingPolicy current() {
        return findById(BookingPolicy.ID).orElseGet(BookingPolicy::new);
    }
}
