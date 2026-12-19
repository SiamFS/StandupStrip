package com.siamcode.backend.dto.request;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ResolveBlockerRequest {
    @Size(max = 500, message = "Note must be at most 500 characters")
    private String note;
}
