package com.bfhotel.hotel.service;

import com.bfhotel.hotel.repository.ReservationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;

/** Gives rooms back when a web booking misses its deposit deadline. */
@Component
@EnableScheduling
public class DepositExpiryJob {
    private static final Logger log = LoggerFactory.getLogger(DepositExpiryJob.class);
    private final ReservationRepository reservationRepo;
    private final ReservationService reservationService;
    private final Clock clock;

    public DepositExpiryJob(ReservationRepository reservationRepo, ReservationService reservationService, Clock clock) {
        this.reservationRepo = reservationRepo;
        this.reservationService = reservationService;
        this.clock = clock;
    }

    @Scheduled(initialDelay = 60_000, fixedDelay = 300_000)
    public void run() {
        for (Long id : reservationRepo.findIdsWithOverdueDeposit(clock.instant())) {
            try {
                reservationService.releaseIfDepositOverdue(id);
            } catch (RuntimeException e) {
                log.warn("Could not release booking {}", id, e); // one bad booking must not hold up the rest
            }
        }
    }
}
