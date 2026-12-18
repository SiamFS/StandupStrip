package com.siamcode.backend.controller;

import com.siamcode.backend.dto.request.UpdateUserRequest;
import com.siamcode.backend.dto.response.UserResponse;
import com.siamcode.backend.security.SecurityHelper;
import com.siamcode.backend.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final SecurityHelper securityHelper;

    @GetMapping("/{id}")
    public ResponseEntity<UserResponse> getUserById(@PathVariable Long id) {
        Long currentUserId = securityHelper.getCurrentUserId();
        return ResponseEntity.ok(userService.getUserById(id, currentUserId));
    }

    @PutMapping("/{id}")
    public ResponseEntity<UserResponse> updateUser(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserRequest request) {
        Long currentUserId = securityHelper.getCurrentUserId();
        return ResponseEntity.ok(userService.updateUser(id, request.getName(), currentUserId));
    }
}
