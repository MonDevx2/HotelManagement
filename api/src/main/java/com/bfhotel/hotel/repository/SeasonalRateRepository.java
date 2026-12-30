package com.bfhotel.hotel.repository;

import com.bfhotel.hotel.domain.SeasonalRate;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface SeasonalRateRepository extends JpaRepository<SeasonalRate, Long> {
    List<SeasonalRate> findByActiveTrueOrderByStartDateAsc();
    List<SeasonalRate> findAllByOrderByStartDateAsc();
}
