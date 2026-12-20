package com.siamcode.backend.service.demo;

import com.siamcode.backend.exception.ForbiddenException;
import com.siamcode.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Refuses actions that the shared demo account must not perform. */
@Component
@RequiredArgsConstructor
public class DemoGuard {

    public static final String MESSAGE = "This isn't available in the demo";

    private final UserRepository userRepository;

    public void requireNotDemo(Long userId) {
        userRepository.findById(userId).ifPresent(user -> {
            if (user.isDemo()) {
                throw new ForbiddenException(MESSAGE);
            }
        });
    }
}
