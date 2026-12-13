package com.MM_CONNECT.api.profile.contact;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ContactDetails(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Pattern(regexp = "\\+[1-9][0-9]{6,14}", message = "Use an international number starting with + and country code.")
        String phoneNumber
) {
    public ContactDetails {
        email = email == null ? null : email.strip();
        phoneNumber = phoneNumber == null ? null : phoneNumber.strip();
    }
}
