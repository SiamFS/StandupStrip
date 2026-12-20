package com.siamcode.backend.dto.response;

import java.util.List;

/** Whether the demo is on, and the demo accounts a visitor can sign in with. */
public record DemoInfoResponse(boolean enabled, List<DemoAccountResponse> accounts) {
}
