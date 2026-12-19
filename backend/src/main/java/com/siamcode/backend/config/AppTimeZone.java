package com.siamcode.backend.config;

import java.time.DateTimeException;
import java.time.ZoneId;

/** The application's time zone, from APP_TIME_ZONE; "today" and stored timestamps follow it. */
public final class AppTimeZone {

    public static final String ENV = "APP_TIME_ZONE";
    public static final ZoneId DEFAULT = ZoneId.of("Asia/Dhaka");

    private AppTimeZone() {
    }

    /** Blank or null gives DEFAULT; an invalid id throws IllegalStateException. */
    public static ZoneId resolve(String value) {
        if (value == null || value.isBlank()) {
            return DEFAULT;
        }
        try {
            return ZoneId.of(value.trim());
        } catch (DateTimeException e) {
            throw new IllegalStateException("APP_TIME_ZONE is not a valid time zone id: " + value, e);
        }
    }
}
