package com.siamcode.backend.controller;

import com.siamcode.backend.exception.ForbiddenException;
import com.siamcode.backend.exception.GlobalExceptionHandler;
import com.siamcode.backend.security.SecurityHelper;
import com.siamcode.backend.service.TeamService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TeamControllerTest {

    private final TeamService teamService = mock(TeamService.class);
    private final SecurityHelper securityHelper = mock(SecurityHelper.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new TeamController(teamService, securityHelper))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void nonMemberGets403() throws Exception {
        when(securityHelper.getCurrentUserId()).thenReturn(7L);
        when(teamService.getTeamById(5L, 7L))
                .thenThrow(new ForbiddenException("You are not a member of this team"));

        mockMvc.perform(get("/api/teams/5"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("You are not a member of this team"));
    }
}
