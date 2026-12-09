package com.MM_CONNECT.api.profile.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Locale;

public record SiblingDetail(
        @NotNull Relation relation,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Size(max = 100) String name,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Size(max = 100) String occupation,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Size(max = 50) String maritalStatus,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Valid Education education,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Size(max = 50) String currentActivity,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Size(max = 200) String preparingFor
) {
    public SiblingDetail(Relation relation, String name, String occupation) {
        this(relation, name, occupation, null, null, null, null);
    }

    public record Education(
            @NotBlank @Size(max = 100) String level,
            @Size(max = 100) String stream,
            @Size(max = 100) String courseCategory,
            @Size(max = 100) String degree,
            @Size(max = 100) String specialization,
            @Size(max = 50) String status
    ) {}

    public enum Relation {
        BROTHER, SISTER;

        @JsonCreator
        public static Relation fromJson(String value) {
            return valueOf(value.strip().toUpperCase(Locale.ROOT));
        }
    }
}
