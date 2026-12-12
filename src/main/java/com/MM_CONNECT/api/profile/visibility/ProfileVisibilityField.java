package com.MM_CONNECT.api.profile.visibility;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public enum ProfileVisibilityField {
    AGE("age"), GENDER("gender"), HEIGHT("height"), MARITAL_STATUS("maritalStatus"),
    MOTHER_TONGUE("motherTongue"), RELIGION("religion"), COMMUNITY("community"),
    SUB_COMMUNITY("subCommunity"), PATERNAL_GOTRA("paternalGotra"), MATERNAL_GOTRA("maternalGotra"),
    SAMPRADAYA("sampradaya"), CURRENT_CITY("currentCity"), CURRENT_STATE("currentState"),
    NATIVE_PLACE("nativePlace"), NATIVE_DISTRICT("nativeDistrict"), RELOCATION_PREFERENCE("relocationPreference"),
    HIGHEST_QUALIFICATION("highestQualification"), FIELD_OF_STUDY("fieldOfStudy"),
    QUALIFICATIONS("qualifications"), INSTITUTION_NAMES("institutionNames"),
    SCHOOL_BOARD_AND_STREAM("schoolBoardAndStream"), SCHOOL_SCORES("schoolScores"),
    PROFESSION("profession"), EMPLOYMENT_TYPE("employmentType"), CURRENT_ACTIVITY("currentActivity"),
    CURRENT_COURSE("currentCourse"), WORK_CITY("workCity"),
    FAMILY_TYPE("familyType"), FAMILY_MEMBER_COUNT("familyMemberCount"), FATHER_OCCUPATION("fatherOccupation"),
    MOTHER_OCCUPATION("motherOccupation"), SIBLINGS("siblings"), SIBLING_DETAILS("siblingDetails"),
    FOOD_PREFERENCE("foodPreference"), SMOKING("smoking"), ALCOHOL("alcohol"),
    INTERESTS("interests"), WEEKEND_PREFERENCE("weekendPreference");

    private static final Map<String, Boolean> DEFAULTS;

    static {
        Map<String, Boolean> defaults = new LinkedHashMap<>();
        Arrays.stream(values()).forEach(field -> defaults.put(field.key, field != SCHOOL_SCORES));
        DEFAULTS = Collections.unmodifiableMap(defaults);
    }

    private final String key;

    ProfileVisibilityField(String key) { this.key = key; }

    public String key() { return key; }

    public static Map<String, Boolean> defaults() { return DEFAULTS; }
}
