package com.siamcode.backend.controller;

import com.siamcode.backend.dto.request.ResolveBlockerRequest;
import com.siamcode.backend.dto.response.BlockerResponse;
import com.siamcode.backend.dto.response.BlockerThemesResponse;
import com.siamcode.backend.security.SecurityHelper;
import com.siamcode.backend.service.BlockerService;
import com.siamcode.backend.service.BlockerThemeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/blockers")
@RequiredArgsConstructor
public class BlockerController {

    private final BlockerService blockerService;
    private final BlockerThemeService blockerThemeService;
    private final SecurityHelper securityHelper;

    @GetMapping("/teams/{teamId}")
    public ResponseEntity<List<BlockerResponse>> getTeamBlockers(
            @PathVariable Long teamId,
            @RequestParam(required = false) String status) {
        Long currentUserId = securityHelper.getCurrentUserId();
        return ResponseEntity.ok(blockerService.getTeamBlockers(teamId, status, currentUserId));
    }

    @PostMapping("/{blockerId}/resolve")
    public ResponseEntity<BlockerResponse> resolve(
            @PathVariable Long blockerId,
            @Valid @RequestBody(required = false) ResolveBlockerRequest request) {
        Long currentUserId = securityHelper.getCurrentUserId();
        String note = request != null ? request.getNote() : null;
        return ResponseEntity.ok(blockerService.resolve(blockerId, note, currentUserId));
    }

    @PostMapping("/{blockerId}/reopen")
    public ResponseEntity<BlockerResponse> reopen(@PathVariable Long blockerId) {
        Long currentUserId = securityHelper.getCurrentUserId();
        return ResponseEntity.ok(blockerService.reopen(blockerId, currentUserId));
    }

    @GetMapping("/teams/{teamId}/themes")
    public ResponseEntity<BlockerThemesResponse> getThemes(@PathVariable Long teamId) {
        Long currentUserId = securityHelper.getCurrentUserId();
        return ResponseEntity.ok(blockerThemeService.getThemes(teamId, currentUserId));
    }

    @PostMapping("/teams/{teamId}/themes")
    public ResponseEntity<BlockerThemesResponse> refreshThemes(@PathVariable Long teamId) {
        Long currentUserId = securityHelper.getCurrentUserId();
        return ResponseEntity.ok(blockerThemeService.refreshThemes(teamId, currentUserId));
    }
}
