package com.MM_CONNECT.api.profile.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Locale;

public record SiblingDetail(
        @NotNull Relation relation,
        @NotBlank @Size(max = 100) String name,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Size(max = 100) String occupation
) {
    public enum Relation {
        BROTHER, SISTER;

        @JsonCreator
        public static Relation fromJson(String value) {
            return valueOf(value.strip().toUpperCase(Locale.ROOT));
        }
    }
}
