package com.MM_CONNECT.api.profile.dto;

import com.MM_CONNECT.api.profile.contact.ContactDetails;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** The HTTP submission keeps private contacts separate from the biodata used in reviews. */
public record CompleteOnboardingRequest(
        @NotBlank String profileCreatedFor,
        @Valid @NotNull OnboardingRequest.BasicDetails basicDetails,
        @Valid @NotNull OnboardingRequest.Background background,
        @Valid @NotNull OnboardingRequest.EducationAndCareer educationAndCareer,
        @Valid @NotNull OnboardingRequest.LocationAndFamily locationAndFamily,
        @Valid @NotNull OnboardingRequest.Lifestyle lifestyle,
        @Valid @NotNull OnboardingRequest.PartnerPreferencesDto partnerPreferences,
        @Valid ContactDetails contactDetails
) {
    public OnboardingRequest biodata() {
        return new OnboardingRequest(profileCreatedFor, basicDetails, background, educationAndCareer,
                locationAndFamily, lifestyle, partnerPreferences);
    }
}
