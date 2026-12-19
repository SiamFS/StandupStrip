package com.siamcode.backend.controller;

import com.siamcode.backend.dto.response.BlockerResponse;
import com.siamcode.backend.dto.response.BlockerThemeResponse;
import com.siamcode.backend.dto.response.BlockerThemesResponse;
import com.siamcode.backend.exception.BadRequestException;
import com.siamcode.backend.exception.GlobalExceptionHandler;
import com.siamcode.backend.security.SecurityHelper;
import com.siamcode.backend.service.BlockerService;
import com.siamcode.backend.service.BlockerThemeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BlockerControllerTest {

    private final BlockerService blockerService = mock(BlockerService.class);
    private final BlockerThemeService blockerThemeService = mock(BlockerThemeService.class);
    private final SecurityHelper securityHelper = mock(SecurityHelper.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new BlockerController(blockerService, blockerThemeService, securityHelper))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void listReturnsBlockerJsonFields() throws Exception {
        when(securityHelper.getCurrentUserId()).thenReturn(7L);
        when(blockerService.getTeamBlockers(5L, null, 7L)).thenReturn(List.of(response()));

        mockMvc.perform(get("/api/blockers/teams/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].text").value("Waiting on API keys"))
                .andExpect(jsonPath("$[0].ageDays").value(3))
                .andExpect(jsonPath("$[0].status").value("OPEN"));
    }

    @Test
    void listPassesStatusAndServiceBadRequestIs400() throws Exception {
        when(securityHelper.getCurrentUserId()).thenReturn(7L);
        when(blockerService.getTeamBlockers(5L, "BOGUS", 7L))
                .thenThrow(new BadRequestException("Status must be OPEN or RESOLVED"));

        mockMvc.perform(get("/api/blockers/teams/5").param("status", "BOGUS"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Status must be OPEN or RESOLVED"));
    }

    @Test
    void resolveRejectsNoteLongerThan500Characters() throws Exception {
        String note = "a".repeat(501);

        mockMvc.perform(post("/api/blockers/50/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"" + note + "\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(blockerService);
    }

    @Test
    void resolveWithoutBodyCallsServiceWithNullNote() throws Exception {
        when(securityHelper.getCurrentUserId()).thenReturn(7L);
        when(blockerService.resolve(50L, null, 7L)).thenReturn(response());

        mockMvc.perform(post("/api/blockers/50/resolve"))
                .andExpect(status().isOk());

        verify(blockerService).resolve(50L, null, 7L);
    }

    @Test
    void reopenCallsServiceAndReturnsBlocker() throws Exception {
        when(securityHelper.getCurrentUserId()).thenReturn(7L);
        when(blockerService.reopen(50L, 7L)).thenReturn(response());

        mockMvc.perform(post("/api/blockers/50/reopen"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(50))
                .andExpect(jsonPath("$.status").value("OPEN"));

        verify(blockerService).reopen(50L, 7L);
    }

    @Test
    void getThemesReturnsThemeJsonFields() throws Exception {
        when(securityHelper.getCurrentUserId()).thenReturn(7L);
        when(blockerThemeService.getThemes(5L, 7L)).thenReturn(themesResponse());

        mockMvc.perform(get("/api/blockers/teams/5/themes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openCount").value(2))
                .andExpect(jsonPath("$.groupedCount").value(2))
                .andExpect(jsonPath("$.omittedCount").value(0))
                .andExpect(jsonPath("$.stale").value(false))
                .andExpect(jsonPath("$.aiAvailable").value(true))
                .andExpect(jsonPath("$.aiModel").value("primary"))
                .andExpect(jsonPath("$.generatedAt").exists())
                .andExpect(jsonPath("$.themes[0].title").value("CI pipeline"))
                .andExpect(jsonPath("$.themes[0].summary").value("Fix the pipeline."))
                .andExpect(jsonPath("$.themes[0].blockerIds[0]").value(10));

        verify(blockerThemeService).getThemes(5L, 7L);
    }

    @Test
    void refreshThemesCallsServiceAndReturnsThemes() throws Exception {
        when(securityHelper.getCurrentUserId()).thenReturn(7L);
        when(blockerThemeService.refreshThemes(5L, 7L)).thenReturn(themesResponse());

        mockMvc.perform(post("/api/blockers/teams/5/themes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.themes[0].title").value("CI pipeline"))
                .andExpect(jsonPath("$.openCount").value(2));

        verify(blockerThemeService).refreshThemes(5L, 7L);
    }

    private BlockerThemesResponse themesResponse() {
        return new BlockerThemesResponse(
                List.of(new BlockerThemeResponse("CI pipeline", "Fix the pipeline.", List.of(10L, 11L))),
                2,
                2,
                0,
                false,
                true,
                "primary",
                LocalDateTime.of(2026, 12, 19, 10, 0),
                null);
    }

    private BlockerResponse response() {
        return new BlockerResponse(
                50L,
                5L,
                100L,
                9L,
                "Sam",
                "Waiting on API keys",
                LocalDate.of(2026, 12, 16),
                3,
                "OPEN",
                null,
                null,
                null,
                null);
    }
}
