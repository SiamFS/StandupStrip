package com.siamcode.backend.service;

import com.siamcode.backend.dto.request.RegisterRequest;
import com.siamcode.backend.dto.response.UserResponse;
import com.siamcode.backend.entity.User;
import com.siamcode.backend.exception.BadRequestException;
import com.siamcode.backend.exception.ForbiddenException;
import com.siamcode.backend.exception.ResourceNotFoundException;
import com.siamcode.backend.repository.UserRepository;
import com.siamcode.backend.service.demo.DemoGuard;
import com.siamcode.backend.util.EntityMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final EntityMapper entityMapper;
    private final DemoGuard demoGuard;

    @Transactional
    public UserResponse registerUser(RegisterRequest request) {
        // Check if email already exists (case-insensitive)
        if (userRepository.existsByEmailIgnoreCase(request.getEmail())) {
            throw new BadRequestException("Email already registered");
        }

        // Create new user
        User user = new User();
        user.setName(request.getName());
        user.setEmail(request.getEmail().toLowerCase()); // Normalize to lowercase
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));

        User savedUser = userRepository.save(user);
        return entityMapper.toUserResponse(savedUser);
    }

    public UserResponse getUserById(Long id, Long currentUserId) {
        if (!id.equals(currentUserId)) {
            throw new ForbiddenException("You can only view your own profile");
        }
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
        return entityMapper.toUserResponse(user);
    }

    @Transactional
    public UserResponse updateUser(Long id, String name, Long currentUserId) {
        demoGuard.requireNotDemo(currentUserId);
        if (!id.equals(currentUserId)) {
            throw new ForbiddenException("You can only update your own profile");
        }
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));

        user.setName(name.trim());
        User updatedUser = userRepository.save(user);
        return entityMapper.toUserResponse(updatedUser);
    }

    public User findByEmail(String email) {
        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));
    }

    public User findUserEntityById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
    }

    @Transactional
    public User saveUser(User user) {
        return userRepository.save(user);
    }
}
