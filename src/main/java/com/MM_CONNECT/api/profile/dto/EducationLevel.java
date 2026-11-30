package com.MM_CONNECT.api.profile.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.Locale;

public record EducationLevel(
        @NotBlank @Size(max = 200) String institutionName,
        @NotNull ScoreType scoreType,
        @NotBlank @Size(max = 30) String scoreValue
) {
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
        if (scoreType != ScoreType.PERCENTAGE || scoreValue == null || scoreValue.isBlank()
                || scoreValue.length() > 30) {
            return true;
        }
        return scoreValue.matches("[0-9]+(?:\\.[0-9]+)?")
                && new BigDecimal(scoreValue).compareTo(BigDecimal.valueOf(100)) <= 0;
    }
}
