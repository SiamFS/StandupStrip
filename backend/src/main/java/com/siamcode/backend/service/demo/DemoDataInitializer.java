package com.siamcode.backend.service.demo;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Resets the demo team on startup when the demo is enabled; a failure never stops the app. */
@Component
@Slf4j
@RequiredArgsConstructor
public class DemoDataInitializer implements ApplicationRunner {

    @Value("${app.demo.enabled:false}")
    private boolean enabled;

    private final DemoDataService demoDataService;

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            return;
        }
        try {
            demoDataService.reset();
        } catch (RuntimeException e) {
            log.error("Demo data was not seeded: {}", e.getMessage());
        }
    }
}
