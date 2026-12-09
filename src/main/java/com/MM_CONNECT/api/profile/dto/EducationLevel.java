package com.MM_CONNECT.api.profile.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.Locale;

public record EducationLevel(
        @Size(max = 200) String institutionName,
        ScoreType scoreType,
        @Size(max = 30) String scoreValue,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Size(max = 100) String board,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Size(max = 100) String stream
) {
    public EducationLevel(String institutionName, ScoreType scoreType, String scoreValue) {
        this(institutionName, scoreType, scoreValue, null, null);
    }

    public enum ScoreType {
        PERCENTAGE, GRADE;

        @JsonCreator
        public static ScoreType fromJson(String value) {
            return valueOf(value.strip().toUpperCase(Locale.ROOT));
        }
    }

    @JsonIgnore
    @AssertTrue(message = "Percentage score must be a number from 0 to 100.")
    public boolean isPercentageScoreValid() {
        if (scoreType != ScoreType.PERCENTAGE || scoreValue == null || scoreValue.length() > 30) {
            return true;
        }
        return scoreValue.matches("[0-9]+(?:\\.[0-9]+)?")
                && new BigDecimal(scoreValue).compareTo(BigDecimal.valueOf(100)) <= 0;
    }

    boolean hasInstitutionAndScore() {
        return institutionName != null && !institutionName.isBlank() && scoreType != null
                && scoreValue != null && !scoreValue.isBlank();
    }
}
