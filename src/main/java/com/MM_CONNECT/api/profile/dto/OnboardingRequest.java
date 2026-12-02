package com.MM_CONNECT.api.profile.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record OnboardingRequest(
        @NotBlank String profileCreatedFor, // MYSELF, SON, DAUGHTER, BROTHER, SISTER
        @Valid @NotNull BasicDetails basicDetails,
        @Valid @NotNull Background background,
        @Valid @NotNull EducationAndCareer educationAndCareer,
        @Valid @NotNull LocationAndFamily locationAndFamily,
        @Valid @NotNull Lifestyle lifestyle,
        @Valid @NotNull PartnerPreferencesDto partnerPreferences
) {
    public record BasicDetails(
            @NotBlank String fullName,
            @NotBlank String gender,
            @NotNull LocalDate dateOfBirth,
            Integer heightCm,
            @NotBlank String maritalStatus,
            @Size(max = 100) String motherTongue
    ) {}

    public record Background(
            String religion,
            String community,
            boolean showCommunityOnProfile,
            @Size(max = 100) String subCommunity,
            @NotBlank @Size(max = 100) String paternalGotra,
            @Size(max = 100) String maternalGotra,
            @Size(max = 100) String sampradaya
    ) {}

    public record EducationAndCareer(
            String highestQualification,
            String fieldOfStudy,
            String professionDomain,
            String employmentType,
            Long annualIncomeInr,
            @Size(max = 100) String workCity,
            @JsonInclude(JsonInclude.Include.NON_NULL) @Size(max = 100) String annualIncomeRange,
            @JsonInclude(JsonInclude.Include.NON_NULL) @Valid EducationLevel highSchool,
            @JsonInclude(JsonInclude.Include.NON_NULL) @Valid EducationLevel seniorSecondary,
            @JsonInclude(JsonInclude.Include.NON_NULL) @Valid EducationLevel graduation
    ) {
        public EducationAndCareer {
            if (annualIncomeRange != null && annualIncomeRange.isBlank()) annualIncomeRange = null;
            if (annualIncomeInr != null && annualIncomeRange != null) {
                throw new IllegalArgumentException("Provide either an exact annual income or an annual income range.");
            }
        }

        public EducationAndCareer(String highestQualification, String fieldOfStudy, String professionDomain,
                                  String employmentType, Long annualIncomeInr, String workCity) {
            this(highestQualification, fieldOfStudy, professionDomain, employmentType, annualIncomeInr, workCity, null);
        }

        public EducationAndCareer(String highestQualification, String fieldOfStudy, String professionDomain,
                                  String employmentType, Long annualIncomeInr, String workCity, String annualIncomeRange) {
            this(highestQualification, fieldOfStudy, professionDomain, employmentType, annualIncomeInr, workCity,
                    annualIncomeRange, null, null, null);
        }

        @JsonCreator(mode = JsonCreator.Mode.PROPERTIES)
        public static EducationAndCareer fromJson(
                @JsonProperty("highestQualification") String highestQualification,
                @JsonProperty("fieldOfStudy") String fieldOfStudy,
                @JsonProperty("professionDomain") String professionDomain,
                @JsonProperty("employmentType") String employmentType,
                @JsonProperty("annualIncomeInr") Object income,
                @JsonProperty("workCity") String workCity,
                @JsonProperty("annualIncomeRange") String annualIncomeRange,
                @JsonProperty("highSchool") EducationLevel highSchool,
                @JsonProperty("seniorSecondary") EducationLevel seniorSecondary,
                @JsonProperty("graduation") EducationLevel graduation) {
            // Existing Flutter versions send their selected dropdown label in annualIncomeInr.
            if (income instanceof String text && !text.isBlank() && !text.strip().matches("[+-]?\\d+")) {
                if (annualIncomeRange != null && !annualIncomeRange.equals(text)) {
                    throw new IllegalArgumentException("The supplied annual income ranges differ.");
                }
                annualIncomeRange = text;
                income = null;
            }
            return new EducationAndCareer(highestQualification, fieldOfStudy, professionDomain, employmentType,
                    parseExactIncome(income), workCity, annualIncomeRange, highSchool, seniorSecondary, graduation);
        }

        private static Long parseExactIncome(Object income) {
            if (income == null) return null;
            if (income instanceof String text) return text.isBlank() ? null : Long.valueOf(text.strip());
            if (income instanceof Number number) return new BigDecimal(number.toString()).longValueExact();
            throw new IllegalArgumentException("Annual income must be a whole rupee amount or a range label.");
        }
    }

    public record LocationAndFamily(
            @NotBlank String currentCity,
            String nativePlace,
            String familyType,
            String fatherOccupation,
            @Size(max = 100) String motherOccupation,
            @Size(max = 30) String siblings,
            @Size(max = 100) String currentState,
            @Size(max = 100) String nativeDistrict,
            @Size(max = 30) String relocationPreference,
            @JsonInclude(JsonInclude.Include.NON_NULL) @Size(max = 100) String fatherName,
            @JsonInclude(JsonInclude.Include.NON_NULL) @Size(max = 100) String motherName,
            @JsonInclude(JsonInclude.Include.NON_NULL) List<@NotNull @Valid SiblingDetail> siblingDetails
    ) {
        public LocationAndFamily(String currentCity, String nativePlace, String familyType, String fatherOccupation,
                                 String motherOccupation, String siblings, String currentState, String nativeDistrict,
                                 String relocationPreference) {
            this(currentCity, nativePlace, familyType, fatherOccupation, motherOccupation, siblings, currentState,
                    nativeDistrict, relocationPreference, null, null, null);
        }
    }

    public record Lifestyle(
            String foodPreference,
            String smoking,
            String alcohol,
            @Size(max = 5) List<String> interests,
            @Size(max = 100) String weekendPreference
    ) {}

    public record PartnerPreferencesDto(
            @NotNull Integer minAge,
            @NotNull Integer maxAge,
            List<String> preferredLocations,
            List<String> preferredEducation,
            List<@NotBlank String> preferredMaritalStatuses,
            Boolean excludePaternalGotra,
            Boolean excludeMaternalGotra,
            List<@NotBlank String> preferredSubCommunities
    ) {}
}
