package com.bfhotel.hotel.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/** "Today" is the hotel's local date, whatever time zone the server runs in. */
@Configuration
public class ClockConfig {
    @Bean
    public Clock hotelClock(@Value("${app.hotel.time-zone:Asia/Bangkok}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }
}
