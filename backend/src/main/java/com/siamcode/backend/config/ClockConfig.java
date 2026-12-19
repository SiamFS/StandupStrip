package com.siamcode.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** The application clock in the app time zone (APP_TIME_ZONE), injected wherever "now" or "today" is needed. */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock(@Value("${app.time-zone:Asia/Dhaka}") String timeZone) {
        return Clock.system(AppTimeZone.resolve(timeZone));
    }
}
