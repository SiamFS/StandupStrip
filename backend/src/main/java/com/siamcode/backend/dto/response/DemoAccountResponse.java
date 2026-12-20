package com.siamcode.backend.dto.response;

/** A demo account's sign-in details, shown on the login page while the demo is on. */
public record DemoAccountResponse(String role, String name, String email, String password) {
}
