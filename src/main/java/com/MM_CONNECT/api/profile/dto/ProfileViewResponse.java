package com.MM_CONNECT.api.profile.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.UUID;

// Explicit public view: never serialize User/Profile entities for other members.
public record ProfileViewResponse(
        ProfileDetails profileDetails,
        List<PhotoViewDto> photos
) {
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record ProfileDetails(
            UUID userId,
            String profileCreatedFor,
            String fullName,
            String gender,
            Integer age,
            Integer heightCm,
            String maritalStatus,
            String motherTongue,
            String religion,
            String community,
            String subCommunity,
            boolean showCommunity,
            String paternalGotra,
            String maternalGotra,
            String sampradaya,
            String highestQualification,
            String fieldOfStudy,
            SchoolDetails highSchool,
            SchoolDetails seniorSecondary,
            SchoolDetails graduation,
            List<QualificationDetails> qualifications,
            String professionDomain,
            String professionOther,
            String employmentType,
            String workTypeOther,
            String currentActivity,
            String currentCourse,
            String currentCity,
            String currentState,
            String nativePlace,
            String nativeDistrict,
            String workCity,
            String relocationPreference,
            String familyType,
            Integer familyMemberCount,
            String fatherOccupation,
            String motherOccupation,
            String siblings,
            List<SiblingDetails> siblingDetails,
            String foodPreference,
            String smoking,
            String alcohol,
            List<String> interests,
            String weekendPreference,
            boolean verified
    ) {}

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record SchoolDetails(String institutionName, EducationLevel.ScoreType scoreType, String scoreValue,
                                String board, String stream) {}

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record QualificationDetails(String level, String degree, String specialization, String institutionName) {}

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record SiblingDetails(SiblingDetail.Relation relation, String occupation,
                                 SiblingEducation education, String currentActivity) {}

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record SiblingEducation(String level, String stream, String courseCategory,
                                   String degree, String specialization, String status) {}

    public record PhotoViewDto(
            UUID photoId,
            String photoUrl,
            boolean isPrimary
    ) {}
}
