package com.siamcode.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class DemoLoginRequest {
    @NotBlank(message = "Role is required")
    private String role;
}
