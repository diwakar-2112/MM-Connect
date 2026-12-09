package com.MM_CONNECT.api.profile.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record Qualification(
        @NotBlank @Size(max = 100) String level,
        @NotBlank @Size(max = 100) String degree,
        @Size(max = 100) String specialization,
        @Size(max = 200) String institutionName
) {}
