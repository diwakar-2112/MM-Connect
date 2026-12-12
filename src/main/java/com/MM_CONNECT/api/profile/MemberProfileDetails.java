package com.MM_CONNECT.api.profile;

import com.MM_CONNECT.api.profile.dto.EducationLevel;
import com.MM_CONNECT.api.profile.dto.ProfileViewResponse.ProfileDetails;
import com.MM_CONNECT.api.profile.dto.ProfileViewResponse.QualificationDetails;
import com.MM_CONNECT.api.profile.dto.ProfileViewResponse.SchoolDetails;
import com.MM_CONNECT.api.profile.dto.ProfileViewResponse.SiblingDetails;
import com.MM_CONNECT.api.profile.dto.ProfileViewResponse.SiblingEducation;
import com.MM_CONNECT.api.profile.dto.Qualification;
import com.MM_CONNECT.api.profile.dto.SiblingDetail;
import com.MM_CONNECT.api.profile.visibility.ProfileVisibilityField;

import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.MM_CONNECT.api.profile.visibility.ProfileVisibilityField.*;

record MemberProfileDetails(Map<String, Boolean> visibility) {
    ProfileDetails from(Profile profile, boolean verified) {
        boolean showCommunity = profile.isShowCommunity() && (shown(COMMUNITY) || shown(SUB_COMMUNITY));
        return new ProfileDetails(
                profile.getUserId(),
                profile.getProfileCreatedFor(),
                profile.getFullName(),
                value(GENDER, profile.getGender()),
                shown(AGE) ? Period.between(profile.getDateOfBirth(), LocalDate.now()).getYears() : null,
                value(HEIGHT, profile.getHeightCm()),
                value(MARITAL_STATUS, profile.getMaritalStatus()),
                value(MOTHER_TONGUE, profile.getMotherTongue()),
                value(RELIGION, profile.getReligion()),
                showCommunity ? value(COMMUNITY, profile.getCommunity()) : null,
                showCommunity ? value(SUB_COMMUNITY, profile.getSubCommunity()) : null,
                showCommunity,
                value(PATERNAL_GOTRA, profile.getPaternalGotra()),
                value(MATERNAL_GOTRA, profile.getMaternalGotra()),
                value(SAMPRADAYA, profile.getSampradaya()),
                value(HIGHEST_QUALIFICATION, profile.getHighestQualification()),
                value(FIELD_OF_STUDY, profile.getFieldOfStudy()),
                school(profile.getHighSchool()),
                school(profile.getSeniorSecondary()),
                graduation(profile.getGraduation()),
                qualifications(profile.getQualifications()),
                value(PROFESSION, profile.getProfessionDomain()),
                value(PROFESSION, profile.getProfessionOther()),
                value(EMPLOYMENT_TYPE, profile.getEmploymentType()),
                value(EMPLOYMENT_TYPE, profile.getWorkTypeOther()),
                value(CURRENT_ACTIVITY, profile.getCurrentActivity()),
                value(CURRENT_COURSE, profile.getCurrentCourse()),
                value(CURRENT_CITY, profile.getCurrentCity()),
                value(CURRENT_STATE, profile.getCurrentState()),
                value(NATIVE_PLACE, profile.getNativePlace()),
                value(NATIVE_DISTRICT, profile.getNativeDistrict()),
                value(WORK_CITY, profile.getWorkCity()),
                value(RELOCATION_PREFERENCE, profile.getRelocationPreference()),
                value(FAMILY_TYPE, profile.getFamilyType()),
                value(FAMILY_MEMBER_COUNT, profile.getFamilyMemberCount()),
                value(FATHER_OCCUPATION, profile.getFatherOccupation()),
                value(MOTHER_OCCUPATION, profile.getMotherOccupation()),
                value(SIBLINGS, profile.getSiblings()),
                siblingDetails(profile.getSiblingDetails()),
                value(FOOD_PREFERENCE, profile.getFoodPreference()),
                value(SMOKING, profile.getSmoking()),
                value(ALCOHOL, profile.getAlcohol()),
                value(INTERESTS, profile.getInterests()),
                value(WEEKEND_PREFERENCE, profile.getWeekendPreference()),
                verified);
    }

    private SchoolDetails school(EducationLevel school) {
        if (school == null) return null;
        String institution = value(INSTITUTION_NAMES, school.institutionName());
        String board = value(SCHOOL_BOARD_AND_STREAM, school.board());
        String stream = value(SCHOOL_BOARD_AND_STREAM, school.stream());
        String score = value(SCHOOL_SCORES, school.scoreValue());
        if (institution == null && board == null && stream == null && score == null) return null;
        return new SchoolDetails(institution, score == null ? null : school.scoreType(), score, board, stream);
    }

    private SchoolDetails graduation(EducationLevel graduation) {
        if (graduation == null) return null;
        String institution = value(INSTITUTION_NAMES, graduation.institutionName());
        return institution == null ? null : new SchoolDetails(institution, null, null, null, null);
    }

    private List<QualificationDetails> qualifications(List<Qualification> qualifications) {
        if (qualifications == null || (!shown(QUALIFICATIONS) && !shown(INSTITUTION_NAMES))) return List.of();
        return qualifications.stream().filter(Objects::nonNull).map(this::qualification)
                .filter(Objects::nonNull).toList();
    }

    private QualificationDetails qualification(Qualification qualification) {
        String level = value(QUALIFICATIONS, qualification.level());
        String degree = value(QUALIFICATIONS, qualification.degree());
        String specialization = value(QUALIFICATIONS, qualification.specialization());
        String institution = value(INSTITUTION_NAMES, qualification.institutionName());
        if (level == null && degree == null && specialization == null && institution == null) return null;
        return new QualificationDetails(level, degree, specialization, institution);
    }

    private List<SiblingDetails> siblingDetails(List<SiblingDetail> siblings) {
        if (siblings == null || !shown(SIBLING_DETAILS)) return List.of();
        return siblings.stream().filter(Objects::nonNull).map(this::sibling).filter(Objects::nonNull).toList();
    }

    private SiblingDetails sibling(SiblingDetail sibling) {
        String occupation = nonBlank(sibling.occupation());
        String activity = nonBlank(sibling.currentActivity());
        var education = sibling.education();
        SiblingEducation visibleEducation = education == null || nonBlank(education.level()) == null ? null
                : new SiblingEducation(education.level(), nonBlank(education.stream()), nonBlank(education.courseCategory()),
                        nonBlank(education.degree()), nonBlank(education.specialization()), nonBlank(education.status()));
        if (occupation == null && activity == null && visibleEducation == null) return null;
        return new SiblingDetails(sibling.relation(), occupation, visibleEducation, activity);
    }

    private boolean shown(ProfileVisibilityField field) {
        return Boolean.TRUE.equals(visibility.get(field.key()));
    }

    private <T> T value(ProfileVisibilityField field, T value) {
        return shown(field) ? value : null;
    }

    private String value(ProfileVisibilityField field, String value) {
        return shown(field) ? nonBlank(value) : null;
    }

    private String nonBlank(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
